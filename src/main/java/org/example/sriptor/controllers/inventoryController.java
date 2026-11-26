package org.example.sriptor.controllers;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TableCell;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.scene.layout.HBox;
import org.example.sriptor.dto.CategoryDTO;
import org.example.sriptor.dto.ShopStockBalanceDTO;
import org.example.sriptor.dto.StoreDTO;
import org.example.sriptor.models.product;
import org.example.sriptor.models.user;
import org.example.sriptor.services.InventoryService;
import org.example.sriptor.dao.storeDAO;
import org.example.sriptor.utils.uniqueIdentification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.SQLException;
import java.io.IOException;
import java.util.Objects;
import java.util.List;
import java.util.Locale;

public class inventoryController {
    private static final Logger logger = LoggerFactory.getLogger(inventoryController.class);
    private final InventoryService inventoryService = new InventoryService();
    private final storeDAO storeDAO = new storeDAO();
    private final ObservableList<product> products = FXCollections.observableArrayList();
    private final FilteredList<product> filteredProducts = new FilteredList<>(products, item -> true);

    @FXML private TextField searchField;
    @FXML private ComboBox<StoreDTO> locationSelector;
    @FXML private Label inventoryScopeLabel;
    @FXML private TableView<product> productTable;
    @FXML private TableColumn<product, String> nameColumn;
    @FXML private TableColumn<product, String> categoryColumn;
    @FXML private TableColumn<product, String> quantityColumn;
    @FXML private TableColumn<product, String> priceColumn;
    @FXML private TableColumn<product, String> statusColumn;
    @FXML private TableColumn<product, Void> actionsColumn;
    @FXML private Button addProductButton;
    @FXML private Button manageWarehousesButton;
    private user authenticatedUser;
    private boolean managerMode;

    public void setAuthenticatedUser(user authenticatedUser) {
        this.authenticatedUser = authenticatedUser;
    }

    @FXML
    public void initialize() {
        // Managers can inspect inventory but cannot create products or change their prices.
        managerMode = authenticatedUser != null
                && authenticatedUser.getRole().equals(user.Role.MANAGER.name());
        addProductButton.setDisable(!isAdmin());
        if (!isAdmin()) {
            addProductButton.setTooltip(new javafx.scene.control.Tooltip(
                    "Only an Admin can add products and set their prices."));
        }
        manageWarehousesButton.setDisable(!isAdmin());
        nameColumn.setCellValueFactory(cell ->
                new javafx.beans.property.ReadOnlyStringWrapper(cell.getValue().getProductName()));
        categoryColumn.setCellValueFactory(cell ->
                new javafx.beans.property.ReadOnlyStringWrapper(
                        Objects.requireNonNullElse(cell.getValue().getCategoryName(), "Uncategorized")));
        quantityColumn.setCellValueFactory(cell ->
                new javafx.beans.property.ReadOnlyStringWrapper(
                        Integer.toString(cell.getValue().getProductQuantity())));
        priceColumn.setCellValueFactory(cell ->
                new javafx.beans.property.ReadOnlyStringWrapper(
                        String.format(Locale.US, "GHS %.2f", cell.getValue().getProductPrice())));
        statusColumn.setCellValueFactory(cell ->
                new javafx.beans.property.ReadOnlyStringWrapper(
                        cell.getValue().getProductQuantity() == 0 ? "Out of stock" : "In stock"));
        statusColumn.setCellFactory(column -> new StatusCell());
        actionsColumn.setCellFactory(column -> new ActionsCell());
        productTable.setItems(filteredProducts);
        searchField.textProperty().addListener((observable, oldValue, newValue) -> filterProducts(newValue));
        locationSelector.valueProperty().addListener((observable, oldValue, newValue) -> {
            updateScopeLabel(newValue);
            refreshProducts();
        });
        refreshLocations();
        refreshProducts();
    }

    @FXML
    private void addProduct() {
        if (!isAdmin()) {
            showError("Only an Admin can add products and set their prices.");
            return;
        }
        showProductDialog(null);
    }

    private void editProduct(product item) {
        showProductDialog(item);
    }

    private void showProductDialog(product existingProduct) {
        try {
            List<CategoryDTO> categories = inventoryService.getCategories();

            FXMLLoader loader = new FXMLLoader(Objects.requireNonNull(
                    getClass().getResource("/org/example/sriptor/views/productDialog.fxml")));
            ScrollPane form = loader.load();
            productDialogController formController = loader.getController();
            formController.setData(categories, existingProduct);
            formController.setManagerMode(managerMode);
            StoreDTO startingLocation = null;
            if (existingProduct == null) {
                startingLocation = locationSelector.getValue();
                if (startingLocation == null || startingLocation.id() == null) {
                    startingLocation = new StoreDTO(storeDAO.getDefaultWarehouseId(),
                            "Warehouse", "Unassigned stock", "GHS", true);
                }
                formController.setStockLocation(startingLocation.name());
            }
            StoreDTO productLocation = startingLocation;

            Dialog<ButtonType> dialog = new Dialog<>();
            boolean editing = existingProduct != null;
            dialog.setTitle(editing ? "Edit Product" : "Add Product");
            dialog.setHeaderText(editing ? "Update product details" : "Enter the product details");
            dialog.getDialogPane().getStylesheets().add(Objects.requireNonNull(
                    getClass().getResource("/org/example/sriptor/views/inventory.css")).toExternalForm());
            ButtonType saveButton = new ButtonType(editing ? "Save Changes" : "Add Product",
                    ButtonBar.ButtonData.OK_DONE);
            dialog.getDialogPane().getButtonTypes().addAll(saveButton, ButtonType.CANCEL);
            dialog.getDialogPane().setContent(form);

            dialog.getDialogPane().lookupButton(saveButton).addEventFilter(
                    javafx.event.ActionEvent.ACTION, event -> {
                        try {
                            List<String> selectedCategories = formController.getSelectedCategories();
                            double cost = Double.parseDouble(formController.getCost());
                            double price = Double.parseDouble(formController.getPrice());
                            if (editing) {
                                inventoryService.updateProduct(existingProduct, formController.getName(),
                                        selectedCategories, cost, price, formController.getSku());
                            } else {
                                inventoryService.addProduct(formController.getName(), selectedCategories,
                                        cost, price, formController.getSku(),
                                        formController.getQuantity().isBlank()
                                                ? 0 : Integer.parseInt(formController.getQuantity()),
                                        productLocation.id());
                            }
                        } catch (NumberFormatException e) {
                            event.consume();
                            showError("Enter valid numeric values for prices and starting stock.");
                        } catch (IllegalArgumentException e) {
                            event.consume();
                            showError(e.getMessage());
                        } catch (SQLException e) {
                            event.consume();
                            logger.error("Failed to {} product",
                                    editing ? "update" : "add", e);
                            showError(editing ? "The product could not be updated." : "The product could not be saved.");
                        }
                    });

            if (dialog.showAndWait().filter(saveButton::equals).isPresent()) {
                refreshProducts();
            }
        } catch (SQLException e) {
            logger.error("Failed to load product categories", e);
            showError("Product categories could not be loaded.");
        } catch (IOException e) {
            logger.error("Failed to load product editor", e);
            showError("The product editor could not be displayed.");
        }
    }

    @FXML
    private void manageCategories() {
        FXMLLoader loader = new FXMLLoader(Objects.requireNonNull(
                getClass().getResource("/org/example/sriptor/views/categoryManagement.fxml")));
        VBox content;
        categoryManagementController controller;
        try {
            content = loader.load();
            controller = loader.getController();
            controller.setData(inventoryService, this::refreshProducts);
        } catch (IOException | SQLException e) {
            logger.error("Failed to load product category manager", e);
            showError("Product categories could not be loaded.");
            return;
        }

        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle("Manage Categories");
        dialog.setHeaderText("Add or rename product categories");
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dialog.getDialogPane().getStylesheets().add(Objects.requireNonNull(
                getClass().getResource("/org/example/sriptor/views/inventory.css")).toExternalForm());
        dialog.getDialogPane().setContent(content);
        dialog.showAndWait();
    }

    private void refreshProducts() {
        try {
            StoreDTO selectedLocation = locationSelector.getValue();
            products.setAll(selectedLocation == null || selectedLocation.id() == null
                    ? inventoryService.getActiveProducts()
                    : inventoryService.getProductsForLocation(selectedLocation.id()));
        } catch (SQLException e) {
            logger.error("Failed to load inventory products", e);
            showError("Inventory could not be loaded.");
        }
    }

    private void filterProducts(String searchText) {
        String query = searchText == null ? "" : searchText.trim().toLowerCase(Locale.ROOT);
        filteredProducts.setPredicate(item -> query.isEmpty()
                || item.getProductName().toLowerCase(Locale.ROOT).contains(query)
                || Objects.requireNonNullElse(item.getCategoryName(), "").toLowerCase(Locale.ROOT).contains(query)
                || Objects.requireNonNullElse(item.getSku(), "").toLowerCase(Locale.ROOT).contains(query));
    }

    private void showError(String message) {
        javafx.stage.Window owner = productTable.getScene() == null
                ? null : productTable.getScene().getWindow();
        AppDialogService.showMessage(owner, "Inventory",
                "Unable to complete this action", message, AppDialogService.Kind.ERROR);
    }

    private void showProductStock(product item) {
        try {
            List<ShopStockBalanceDTO> balances = storeDAO.getProductStockByLocation(item.getProductId());
            VBox content = new VBox(10);
            content.setPadding(new javafx.geometry.Insets(8));
            content.getChildren().add(new Label("Combined stock: " + item.getProductQuantity()));
            for (ShopStockBalanceDTO balance : balances) {
                String label = balance.warehouse() ? balance.storeName() + " (Warehouse)" : balance.storeName();
                content.getChildren().add(new Label(label + ": " + balance.quantity()));
            }
            Dialog<ButtonType> dialog = new Dialog<>();
            dialog.setTitle("Stock by Location");
            dialog.setHeaderText(item.getProductName());
            dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
            dialog.getDialogPane().getStylesheets().add(Objects.requireNonNull(
                    getClass().getResource("/org/example/sriptor/views/inventory.css")).toExternalForm());
            dialog.getDialogPane().setContent(content);
            dialog.showAndWait();
        } catch (SQLException e) {
            logger.error("Failed to load location stock for product {}", item.getProductId(), e);
            showError("Stock by location could not be loaded.");
        }
    }

    private void refreshLocations() {
        try {
            List<StoreDTO> locations = new java.util.ArrayList<>();
            locations.add(new StoreDTO(null, "All locations", "", "", false));
            locations.addAll(storeDAO.getInventoryLocations());
            StoreDTO previous = locationSelector.getValue();
            locationSelector.setItems(FXCollections.observableArrayList(locations));
            StoreDTO selected = previous == null ? null : locations.stream()
                    .filter(location -> Objects.equals(location.id(), previous.id()))
                    .findFirst().orElse(null);
            locationSelector.getSelectionModel().select(selected == null ? locations.get(0) : selected);
        } catch (SQLException e) {
            logger.error("Failed to load inventory locations", e);
            showError("Inventory locations could not be loaded.");
        }
    }

    private void updateScopeLabel(StoreDTO selected) {
        inventoryScopeLabel.setText(selected == null || selected.id() == null
                ? "ALL LOCATIONS"
                : selected.name().toUpperCase(Locale.ROOT));
    }

    private boolean isAdmin() {
        return authenticatedUser != null
                && authenticatedUser.getRole().equals(user.Role.ADMIN.name());
    }

    @FXML
    private void manageWarehouses() {
        if (!isAdmin()) {
            return;
        }
        TableView<StoreDTO> warehouses = new TableView<>();
        TableColumn<StoreDTO, String> nameColumn = new TableColumn<>("Warehouse");
        nameColumn.setCellValueFactory(cell ->
                new javafx.beans.property.ReadOnlyStringWrapper(cell.getValue().name()));
        TableColumn<StoreDTO, String> locationColumn = new TableColumn<>("Location");
        locationColumn.setCellValueFactory(cell ->
                new javafx.beans.property.ReadOnlyStringWrapper(cell.getValue().location()));
        warehouses.getColumns().addAll(nameColumn, locationColumn);
        warehouses.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        warehouses.setPrefHeight(280);

        TextField name = new TextField();
        name.setPromptText("Warehouse name");
        TextField location = new TextField();
        location.setPromptText("Location");
        Button newWarehouse = new Button("New Warehouse");
        newWarehouse.setOnAction(event -> {
            warehouses.getSelectionModel().clearSelection();
            name.clear();
            location.clear();
        });
        warehouses.getSelectionModel().selectedItemProperty().addListener((observable, previous, selected) -> {
            if (selected != null) {
                name.setText(selected.name());
                location.setText(selected.location());
            }
        });
        HBox fields = new HBox(8, name, location, newWarehouse);
        VBox content = new VBox(10, warehouses, fields);
        content.setPadding(new javafx.geometry.Insets(8));
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Manage Warehouses");
        dialog.setHeaderText("Warehouses hold inventory not currently assigned to a shop.");
        ButtonType save = new ButtonType("Save Warehouse", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(save, ButtonType.CLOSE);
        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().setPrefSize(620, 420);
        refreshWarehouseRows(warehouses);
        dialog.getDialogPane().lookupButton(save).addEventFilter(
                javafx.event.ActionEvent.ACTION, event -> {
                    String warehouseName = name.getText() == null ? "" : name.getText().trim();
                    String warehouseLocation = location.getText() == null ? "" : location.getText().trim();
                    if (warehouseName.isBlank() || warehouseLocation.isBlank()) {
                        event.consume();
                        showError("Enter a warehouse name and location.");
                        return;
                    }
                    try {
                        StoreDTO selected = warehouses.getSelectionModel().getSelectedItem();
                        StoreDTO saved = storeDAO.saveWarehouse(
                                selected == null ? null : selected.id(), warehouseName, warehouseLocation);
                        refreshWarehouseRows(warehouses);
                        warehouses.getSelectionModel().select(saved);
                        refreshLocations();
                    } catch (SQLException e) {
                        event.consume();
                        logger.error("Failed to save warehouse", e);
                        showError("The warehouse could not be saved.");
                    }
                });
        dialog.showAndWait();
    }

    private void refreshWarehouseRows(TableView<StoreDTO> warehouses) {
        try {
            warehouses.setItems(FXCollections.observableArrayList(storeDAO.getWarehouses()));
        } catch (SQLException e) {
            logger.error("Failed to load warehouses", e);
            showError("Warehouses could not be loaded.");
        }
    }

    private void moveProductStock(product item) {
        if (authenticatedUser == null
                || authenticatedUser.getRole().equals(user.Role.CASHIER.name())) {
            showError("Only Admins and Managers can move stock between locations.");
            return;
        }
        try {
            List<StoreDTO> locations = storeDAO.getInventoryLocations();
            List<ShopStockBalanceDTO> balances = storeDAO.getProductStockByLocation(item.getProductId());
            List<StoreDTO> sources = locations.stream()
                    .filter(location -> balances.stream().anyMatch(balance ->
                            balance.storeId().equals(location.id()) && balance.quantity() > 0))
                    .toList();
            if (sources.isEmpty()) {
                showError("This product has no stock to move.");
                return;
            }
            ComboBox<StoreDTO> source = new ComboBox<>(FXCollections.observableArrayList(sources));
            ComboBox<StoreDTO> destination = new ComboBox<>();
            source.valueProperty().addListener((observable, previous, selected) -> {
                List<StoreDTO> targets = locations.stream()
                        .filter(location -> selected == null || !location.id().equals(selected.id()))
                        .toList();
                destination.setItems(FXCollections.observableArrayList(targets));
                destination.getSelectionModel().selectFirst();
            });
            source.getSelectionModel().selectFirst();
            TextField quantity = new TextField();
            quantity.setPromptText("Quantity");
            quantity.setTextFormatter(new javafx.scene.control.TextFormatter<>(change ->
                    change.getControlNewText().matches("\\d*") ? change : null));
            javafx.scene.layout.GridPane form = new javafx.scene.layout.GridPane();
            form.setHgap(10);
            form.setVgap(10);
            form.addRow(0, new Label("From"), source);
            form.addRow(1, new Label("To"), destination);
            form.addRow(2, new Label("Quantity"), quantity);
            Dialog<ButtonType> dialog = new Dialog<>();
            dialog.setTitle("Move Inventory");
            dialog.setHeaderText(item.getProductName());
            ButtonType move = new ButtonType("Move Stock", ButtonBar.ButtonData.OK_DONE);
            dialog.getDialogPane().getButtonTypes().addAll(move, ButtonType.CANCEL);
            dialog.getDialogPane().setContent(form);
            dialog.getDialogPane().lookupButton(move).addEventFilter(
                    javafx.event.ActionEvent.ACTION, event -> {
                        try {
                            if (source.getValue() == null || destination.getValue() == null
                                    || quantity.getText().isBlank()) {
                                throw new IllegalArgumentException("Choose locations and enter a quantity.");
                            }
                            storeDAO.transferStock(source.getValue().id(), destination.getValue().id(),
                                    item.getProductId(), Integer.parseInt(quantity.getText()),
                                    uniqueIdentification.uuidToBytes(authenticatedUser.getUserId()), null);
                        } catch (IllegalArgumentException e) {
                            event.consume();
                            showError(e.getMessage());
                        } catch (Exception e) {
                            event.consume();
                            logger.error("Failed to move product stock {}", item.getProductId(), e);
                            showError("Stock could not be moved.");
                        }
                    });
            if (dialog.showAndWait().filter(move::equals).isPresent()) {
                refreshProducts();
            }
        } catch (SQLException e) {
            logger.error("Failed to prepare stock movement for product {}", item.getProductId(), e);
            showError("Stock movement options could not be loaded.");
        }
    }

    private final class StatusCell extends TableCell<product, String> {
        private final Label status;

        private StatusCell() {
            try {
                FXMLLoader loader = new FXMLLoader(Objects.requireNonNull(
                        getClass().getResource("/org/example/sriptor/views/inventoryStatusCell.fxml")));
                status = loader.load();
            } catch (IOException e) {
                throw new IllegalStateException("Inventory status cell could not be loaded", e);
            }
        }

        @Override
        protected void updateItem(String value, boolean empty) {
            super.updateItem(value, empty);
            if (empty || value == null) {
                setGraphic(null);
                return;
            }
            status.setText(value);
            status.getStyleClass().setAll("stock-status",
                    value.equals("Out of stock") ? "out-of-stock" : "in-stock");
            setGraphic(status);
        }
    }

    private final class ActionsCell extends TableCell<product, Void> {
        private final HBox buttons = new HBox(6);
        private final Button editButton = new Button("Edit");
        private final Button stockButton = new Button("By location");
        private final Button moveStockButton = new Button("Move stock");

        private ActionsCell() {
            editButton.getStyleClass().add("secondary-button");
            stockButton.getStyleClass().add("secondary-button");
            moveStockButton.getStyleClass().add("secondary-button");
            editButton.setDisable(authenticatedUser == null
                    || authenticatedUser.getRole().equals(user.Role.CASHIER.name()));
            moveStockButton.setDisable(authenticatedUser == null
                    || authenticatedUser.getRole().equals(user.Role.CASHIER.name()));
            buttons.getChildren().addAll(editButton, stockButton, moveStockButton);
            editButton.setOnAction(event -> {
                if (getIndex() >= 0 && getIndex() < getTableView().getItems().size()) {
                    editProduct(getTableView().getItems().get(getIndex()));
                }
            });
            stockButton.setOnAction(event -> {
                if (getIndex() >= 0 && getIndex() < getTableView().getItems().size()) {
                    showProductStock(getTableView().getItems().get(getIndex()));
                }
            });
            moveStockButton.setOnAction(event -> {
                if (getIndex() >= 0 && getIndex() < getTableView().getItems().size()) {
                    moveProductStock(getTableView().getItems().get(getIndex()));
                }
            });
        }

        @Override
        protected void updateItem(Void item, boolean empty) {
            super.updateItem(item, empty);
            setGraphic(empty ? null : buttons);
        }
    }
}
