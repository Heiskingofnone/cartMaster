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
import org.example.sriptor.models.product;
import org.example.sriptor.models.user;
import org.example.sriptor.services.InventoryService;
import org.example.sriptor.services.StoreContext;
import org.example.sriptor.dao.storeDAO;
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
    @FXML private TableView<product> productTable;
    @FXML private TableColumn<product, String> nameColumn;
    @FXML private TableColumn<product, String> categoryColumn;
    @FXML private TableColumn<product, String> quantityColumn;
    @FXML private TableColumn<product, String> priceColumn;
    @FXML private TableColumn<product, String> statusColumn;
    @FXML private TableColumn<product, Void> actionsColumn;
    @FXML private Button addProductButton;
    private user authenticatedUser;
    private boolean managerMode;

    public void setAuthenticatedUser(user authenticatedUser) {
        this.authenticatedUser = authenticatedUser;
    }

    @FXML
    public void initialize() {
        // Managers cannot create or reprice items; shop selection remains unavailable until multi-shop support.
        managerMode = authenticatedUser != null
                && authenticatedUser.getRole().equals(user.Role.MANAGER.name());
        if (managerMode) {
            addProductButton.setDisable(true);
            addProductButton.setTooltip(new javafx.scene.control.Tooltip(
                    "Only an Admin can add products and set their prices."));
        }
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
        refreshProducts();
    }

    @FXML
    private void addProduct() {
        if (managerMode) {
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
            if (existingProduct == null) {
                var activeShop = StoreContext.getSelectedStore();
                if (activeShop == null) {
                    showError("Select an active shop before adding a product.");
                    return;
                }
                formController.setStockLocation(activeShop.name());
            }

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
                                        StoreContext.getSelectedStore().id());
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
            products.setAll(inventoryService.getActiveProducts());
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
            List<ShopStockBalanceDTO> balances = storeDAO.getProductStockByShop(item.getProductId());
            VBox content = new VBox(10);
            content.setPadding(new javafx.geometry.Insets(8));
            content.getChildren().add(new Label("Combined stock: " + item.getProductQuantity()));
            for (ShopStockBalanceDTO balance : balances) {
                content.getChildren().add(new Label(balance.storeName() + ": " + balance.quantity()));
            }
            Dialog<ButtonType> dialog = new Dialog<>();
            dialog.setTitle("Stock by Shop");
            dialog.setHeaderText(item.getProductName());
            dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
            dialog.getDialogPane().getStylesheets().add(Objects.requireNonNull(
                    getClass().getResource("/org/example/sriptor/views/inventory.css")).toExternalForm());
            dialog.getDialogPane().setContent(content);
            dialog.showAndWait();
        } catch (SQLException e) {
            logger.error("Failed to load per-shop stock for product {}", item.getProductId(), e);
            showError("Per-shop stock could not be loaded.");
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
        private final Button stockButton = new Button("By shop");

        private ActionsCell() {
            editButton.getStyleClass().add("secondary-button");
            stockButton.getStyleClass().add("secondary-button");
            buttons.getChildren().addAll(editButton, stockButton);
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
        }

        @Override
        protected void updateItem(Void item, boolean empty) {
            super.updateItem(item, empty);
            setGraphic(empty ? null : buttons);
        }
    }
}
