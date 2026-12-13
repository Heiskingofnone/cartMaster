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
import javafx.scene.image.Image;
import javafx.scene.layout.VBox;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.control.Separator;
import javafx.stage.Stage;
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
import java.util.Map;

public class inventoryController {
    enum ProductSection {
        LOCATIONS("Stock by location"),
        DETAILS("Product details"),
        RECEIVE("Receive stock"),
        MOVE("Move stock");

        private final String label;

        ProductSection(String label) {
            this.label = label;
        }
    }

    private static final Logger logger = LoggerFactory.getLogger(inventoryController.class);
    private final InventoryService inventoryService = new InventoryService();
    private final storeDAO storeDAO = new storeDAO();
    private final ObservableList<product> products = FXCollections.observableArrayList();
    private final FilteredList<product> filteredProducts = new FilteredList<>(products, item -> true);

    @FXML private TextField searchField;
    @FXML private ComboBox<StoreDTO> locationSelector;
    //@FXML private Label inventoryScopeLabel;
    @FXML private TableView<product> productTable;
    @FXML private TableColumn<product, String> nameColumn;
    @FXML private TableColumn<product, String> categoryColumn;
    @FXML private TableColumn<product, String> quantityColumn;
    @FXML private TableColumn<product, String> priceColumn;
    @FXML private TableColumn<product, String> statusColumn;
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
        productTable.setItems(filteredProducts);
        productTable.setRowFactory(table -> {
            javafx.scene.control.TableRow<product> row = new javafx.scene.control.TableRow<>();
            row.getStyleClass().add("inventory-clickable-row");
            row.setOnMouseClicked(event -> {
                if (!row.isEmpty() && event.getButton() == javafx.scene.input.MouseButton.PRIMARY
                        && event.getClickCount() == 1) {
                    showProductDetails(row.getItem());
                }
            });
            row.setOnKeyPressed(event -> {
                if (!row.isEmpty() && (event.getCode() == javafx.scene.input.KeyCode.ENTER
                        || event.getCode() == javafx.scene.input.KeyCode.SPACE)) {
                    showProductDetails(row.getItem());
                    event.consume();
                }
            });
            return row;
        });
        searchField.textProperty().addListener((observable, oldValue, newValue) -> filterProducts(newValue));
        locationSelector.valueProperty().addListener((observable, oldValue, newValue) -> {
            //updateScopeLabel(newValue);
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

    private void showProductDetails(product item) {
        try {
            FXMLLoader loader = new FXMLLoader(Objects.requireNonNull(
                    getClass().getResource("/org/example/sriptor/views/inventoryProductDialog.fxml")));
            HBox layout = loader.load();
            inventoryProductDialogController viewController = loader.getController();
            viewController.setCanManageInventory(canManageInventory());
            VBox sectionContent = viewController.getSectionContent();
            Label feedback = viewController.getFeedback();
            Map<ProductSection, Button> navigationButtons = viewController.getNavigationButtons();
            navigationButtons.forEach((section, button) ->
                    button.setOnAction(event -> renderProductSection(
                            section, item, sectionContent, feedback, navigationButtons)));

            Dialog<ButtonType> dialog = new Dialog<>();
            dialog.setTitle(item.getProductName());
            if (productTable.getScene() != null) {
                dialog.initOwner(productTable.getScene().getWindow());
            }
            dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
            dialog.getDialogPane().getStylesheets().add(Objects.requireNonNull(
                    getClass().getResource("/org/example/sriptor/views/inventory.css")).toExternalForm());
            dialog.getDialogPane().setContent(layout);
            dialog.getDialogPane().setPrefSize(840, 560);
            dialog.getDialogPane().getStyleClass().addAll("inventory-root", "inventory-product-dialog");
            dialog.setOnShown(event -> {
                if (dialog.getDialogPane().getScene().getWindow() instanceof Stage stage) {
                    stage.getIcons().setAll(new Image(Objects.requireNonNull(
                            getClass().getResourceAsStream("/org/example/sriptor/assets/Cartmaster.png"))));
                }
            });

            navigationButtons.get(ProductSection.LOCATIONS).fire();
            dialog.showAndWait();
        } catch (IOException e) {
            logger.error("Failed to load inventory product dialog", e);
            showError("The product details could not be displayed.");
        }
    }

    private void renderProductSection(ProductSection section, product item,
                                      VBox content, Label feedback,
                                      Map<ProductSection, Button> navigationButtons) {
        navigationButtons.values().forEach(button -> button.getStyleClass().remove("active"));
        navigationButtons.get(section).getStyleClass().add("active");
        content.getChildren().clear();
        Label title = new Label(section.label);
        title.getStyleClass().add("inventory-dialog-title");
        Label description = new Label(switch (section) {
            case LOCATIONS -> "Review the available stock across your locations.";
            case DETAILS -> "Update the product information in your catalogue.";
            case RECEIVE -> "Record stock purchased and choose where it was received.";
            case MOVE -> "Transfer stock between a warehouse and a shop.";
        });
        description.getStyleClass().add("inventory-dialog-description");
        content.getChildren().addAll(title, description, new Separator());

        try {
            switch (section) {
                case LOCATIONS -> showLocationBalances(item, content);
                case DETAILS -> showProductEditor(item, content, feedback);
                case RECEIVE -> showReceiveStockForm(item, content, feedback, navigationButtons);
                case MOVE -> showMoveStockForm(item, content, feedback, navigationButtons);
            }
        } catch (SQLException | IOException e) {
            logger.error("Failed to load inventory section {} for product {}",
                    section, item.getProductId(), e);
            showError("This product section could not be loaded.");
        }
    }

    private void showLocationBalances(product item, VBox content) throws SQLException {
        List<ShopStockBalanceDTO> balances = storeDAO.getProductStockByLocation(item.getProductId());
        int total = balances.stream().mapToInt(ShopStockBalanceDTO::quantity).sum();
        Label totalLabel = new Label("Total stock: " + total);
        totalLabel.getStyleClass().add("inventory-dialog-total");
        content.getChildren().add(totalLabel);

        if (balances.isEmpty()) {
            content.getChildren().add(new Label("No inventory locations are available."));
            return;
        }
        for (ShopStockBalanceDTO balance : balances) {
            String locationName = balance.warehouse()
                    ? balance.storeName() + " (Warehouse)" : balance.storeName();
            HBox row = new HBox(12, new Label(locationName));
            row.getStyleClass().add("inventory-location-row");
            Label quantity = new Label(Integer.toString(balance.quantity()));
            quantity.getStyleClass().add("inventory-location-quantity");
            row.getChildren().add(quantity);
            javafx.scene.layout.HBox.setHgrow(row.getChildren().get(0), Priority.ALWAYS);
            content.getChildren().add(row);
        }
    }

    private void showProductEditor(product item, VBox content, Label feedback)
            throws SQLException, IOException {
        List<CategoryDTO> categories = inventoryService.getCategories();
        FXMLLoader loader = new FXMLLoader(Objects.requireNonNull(
                getClass().getResource("/org/example/sriptor/views/productDialog.fxml")));
        ScrollPane form = loader.load();
        productDialogController formController = loader.getController();
        formController.setData(categories, item);
        formController.setManagerMode(managerMode);
        content.getChildren().add(form.getContent());

        Button save = new Button("Save changes");
        save.getStyleClass().add("primary-button");
        save.setOnAction(event -> {
            try {
                double cost = Double.parseDouble(formController.getCost());
                double price = Double.parseDouble(formController.getPrice());
                inventoryService.updateProduct(item, formController.getName(),
                        formController.getSelectedCategories(), cost, price, formController.getSku());
                refreshProducts();
                feedback.setText("Product details saved.");
            } catch (NumberFormatException e) {
                showError("Enter valid numeric values for prices.");
            } catch (IllegalArgumentException e) {
                showError(e.getMessage());
            } catch (SQLException e) {
                logger.error("Failed to update product {}", item.getProductId(), e);
                showError("The product could not be updated.");
            }
        });
        content.getChildren().add(save);
    }

    private void showReceiveStockForm(product item, VBox content, Label feedback,
                                      Map<ProductSection, Button> navigationButtons) throws SQLException {
        List<StoreDTO> locations = storeDAO.getInventoryLocations();
        if (locations.isEmpty()) {
            content.getChildren().add(new Label("Create a warehouse or shop before receiving stock."));
            return;
        }

        ComboBox<StoreDTO> location = new ComboBox<>(FXCollections.observableArrayList(locations));
        StoreDTO selected = locationSelector.getValue();
        StoreDTO defaultLocation = selected == null || selected.id() == null
                ? locations.stream().filter(StoreDTO::warehouse).findFirst().orElse(locations.get(0))
                : locations.stream().filter(option -> option.id().equals(selected.id()))
                        .findFirst().orElse(locations.get(0));
        location.setValue(defaultLocation);
        TextField quantity = quantityField();
        content.getChildren().addAll(
                formRow("Received at", location),
                formRow("Quantity received", quantity));

        Button receive = new Button("Receive stock");
        receive.getStyleClass().add("primary-button");
        receive.setOnAction(event -> {
            try {
                int amount = Integer.parseInt(quantity.getText());
                if (location.getValue() == null || amount <= 0) {
                    throw new IllegalArgumentException("Choose a location and enter a quantity greater than zero.");
                }
                storeDAO.receiveStock(location.getValue().id(), item.getProductId(), amount);
                refreshProducts();
                renderProductSection(ProductSection.LOCATIONS, item, content, feedback, navigationButtons);
                feedback.setText(amount + " units received at " + location.getValue().name() + ".");
            } catch (NumberFormatException e) {
                showError("Enter a valid quantity greater than zero.");
            } catch (IllegalArgumentException e) {
                showError(e.getMessage());
            } catch (SQLException e) {
                logger.error("Failed to receive stock for product {}", item.getProductId(), e);
                showError("Stock could not be received.");
            }
        });
        content.getChildren().add(receive);
    }

    private void showMoveStockForm(product item, VBox content, Label feedback,
                                   Map<ProductSection, Button> navigationButtons) throws SQLException {
        List<StoreDTO> locations = storeDAO.getInventoryLocations();
        List<ShopStockBalanceDTO> balances = storeDAO.getProductStockByLocation(item.getProductId());
        List<StoreDTO> sources = locations.stream()
                .filter(location -> balances.stream().anyMatch(balance ->
                        balance.storeId().equals(location.id()) && balance.quantity() > 0))
                .toList();
        if (sources.isEmpty()) {
            content.getChildren().add(new Label("There is no stock available to move."));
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
        TextField quantity = quantityField();
        content.getChildren().addAll(
                formRow("From", source),
                formRow("To", destination),
                formRow("Quantity", quantity));

        Button move = new Button("Move stock");
        move.getStyleClass().add("primary-button");
        move.setOnAction(event -> {
            try {
                if (source.getValue() == null || destination.getValue() == null
                        || quantity.getText().isBlank()) {
                    throw new IllegalArgumentException("Choose locations and enter a quantity.");
                }
                storeDAO.transferStock(source.getValue().id(), destination.getValue().id(),
                        item.getProductId(), Integer.parseInt(quantity.getText()),
                        uniqueIdentification.uuidToBytes(authenticatedUser.getUserId()), null);
                refreshProducts();
                String destinationName = destination.getValue().name();
                renderProductSection(ProductSection.LOCATIONS, item, content, feedback, navigationButtons);
                feedback.setText("Stock moved to " + destinationName + ".");
            } catch (NumberFormatException e) {
                showError("Enter a valid quantity.");
            } catch (IllegalArgumentException e) {
                showError(e.getMessage());
            } catch (SQLException e) {
                logger.error("Failed to move product stock {}", item.getProductId(), e);
                showError("Stock could not be moved.");
            }
        });
        content.getChildren().add(move);
    }

    private TextField quantityField() {
        TextField quantity = new TextField();
        quantity.setPromptText("Enter a whole number");
        quantity.setTextFormatter(new javafx.scene.control.TextFormatter<>(change ->
                change.getControlNewText().matches("\\d*") ? change : null));
        return quantity;
    }

    private HBox formRow(String label, javafx.scene.Node control) {
        Label fieldLabel = new Label(label);
        fieldLabel.setMinWidth(130);
        HBox row = new HBox(12, fieldLabel, control);
        row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        if (control instanceof javafx.scene.layout.Region region) {
            region.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(region, Priority.ALWAYS);
        }
        return row;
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

   /* private void updateScopeLabel(StoreDTO selected) {
        inventoryScopeLabel.setText(selected == null || selected.id() == null
                ? "ALL LOCATIONS"
                : selected.name().toUpperCase(Locale.ROOT));
    }*/

    private boolean isAdmin() {
        return authenticatedUser != null
                && authenticatedUser.getRole().equals(user.Role.ADMIN.name());
    }

    private boolean canManageInventory() {
        return authenticatedUser != null
                && (authenticatedUser.getRole().equals(user.Role.ADMIN.name())
                || authenticatedUser.getRole().equals(user.Role.MANAGER.name()));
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

}
