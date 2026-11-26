package org.example.sriptor.controllers;

import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.util.StringConverter;
import org.example.sriptor.dao.storeDAO;
import org.example.sriptor.dto.StoreDTO;
import org.example.sriptor.dto.StoreStockDTO;
import org.example.sriptor.dto.TransferHistoryDTO;
import org.example.sriptor.models.user;
import org.example.sriptor.services.StoreContext;
import org.example.sriptor.utils.uniqueIdentification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Objects;

public class shopController {
    private static final Logger logger = LoggerFactory.getLogger(shopController.class);
    private static final List<String> CURRENCIES = List.of("GHS", "NGN", "USD");

    @FXML private TableView<StoreDTO> storesTable;
    @FXML private TableColumn<StoreDTO, String> shopNameColumn;
    @FXML private TableColumn<StoreDTO, String> locationColumn;
    @FXML private TableColumn<StoreDTO, String> currencyColumn;
    @FXML private TableView<StoreStockDTO> stockTable;
    @FXML private TableColumn<StoreStockDTO, String> productColumn;
    @FXML private TableColumn<StoreStockDTO, String> skuColumn;
    @FXML private TableColumn<StoreStockDTO, Integer> shopStockColumn;
    @FXML private TableColumn<StoreStockDTO, Integer> combinedStockColumn;
    @FXML private TextField nameField;
    @FXML private TextField locationField;
    @FXML private ComboBox<String> currencyField;
    @FXML private Label selectedShopLabel;
    @FXML private Button saveShopButton;
    @FXML private Button transferButton;

    private final storeDAO storeDAO = new storeDAO();
    private user authenticatedUser;
    private Runnable onShopsChanged = () -> { };

    public void setAuthenticatedUser(user authenticatedUser) {
        this.authenticatedUser = authenticatedUser;
    }

    public void setOnShopsChanged(Runnable onShopsChanged) {
        this.onShopsChanged = Objects.requireNonNull(onShopsChanged);
    }

    @FXML
    private void initialize() {
        shopNameColumn.setCellValueFactory(cell ->
                new javafx.beans.property.ReadOnlyStringWrapper(cell.getValue().name()));
        locationColumn.setCellValueFactory(cell ->
                new javafx.beans.property.ReadOnlyStringWrapper(cell.getValue().location()));
        currencyColumn.setCellValueFactory(cell ->
                new javafx.beans.property.ReadOnlyStringWrapper(cell.getValue().currency()));
        productColumn.setCellValueFactory(cell ->
                new javafx.beans.property.ReadOnlyStringWrapper(cell.getValue().productName()));
        skuColumn.setCellValueFactory(cell ->
                new javafx.beans.property.ReadOnlyStringWrapper(Objects.requireNonNullElse(cell.getValue().sku(), "—")));
        shopStockColumn.setCellValueFactory(cell ->
                new javafx.beans.property.ReadOnlyObjectWrapper<>(cell.getValue().quantity()));
        combinedStockColumn.setCellValueFactory(cell ->
                new javafx.beans.property.ReadOnlyObjectWrapper<>(cell.getValue().totalQuantity()));
        currencyField.setItems(FXCollections.observableArrayList(CURRENCIES));
        currencyField.setValue("GHS");
        boolean admin = authenticatedUser != null
                && authenticatedUser.getRole().equals(user.Role.ADMIN.name());
        boolean canTransfer = admin || authenticatedUser != null
                && authenticatedUser.getRole().equals(user.Role.MANAGER.name());
        saveShopButton.setDisable(!admin);
        transferButton.setDisable(!canTransfer);
        storesTable.getSelectionModel().selectedItemProperty().addListener(
                (observable, previous, selected) -> selectShop(selected));
        refreshShops();
    }

    @FXML
    private void saveShop() {
        String name = nameField.getText() == null ? "" : nameField.getText().trim();
        String location = locationField.getText() == null ? "" : locationField.getText().trim();
        String currency = currencyField.getValue();
        if (name.isBlank() || location.isBlank() || currency == null) {
            showError("Enter a shop name, location, and currency.");
            return;
        }
        StoreDTO selected = storesTable.getSelectionModel().getSelectedItem();
        try {
            StoreDTO saved = storeDAO.saveStore(new StoreDTO(
                    selected == null ? null : selected.id(), name, location, currency));
            logger.info("{} shop '{}'", selected == null ? "Created" : "Updated", name);
            refreshShops();
            storesTable.getSelectionModel().select(saved);
        } catch (Exception e) {
            logger.error("Failed to save shop", e);
            showError("The shop could not be saved.");
        }
    }

    @FXML
    private void newShop() {
        storesTable.getSelectionModel().clearSelection();
        nameField.clear();
        locationField.clear();
        currencyField.setValue("GHS");
        nameField.requestFocus();
    }

    @FXML
    private void transferStock() {
        StoreDTO source = storesTable.getSelectionModel().getSelectedItem();
        if (source == null) {
            showError("Select the source shop first.");
            return;
        }
        try {
            List<StoreDTO> shops = storeDAO.getStores();
            List<StoreDTO> destinations = shops.stream()
                    .filter(shop -> !shop.id().equals(source.id())).toList();
            if (destinations.isEmpty()) {
                showError("Create another shop before transferring stock.");
                return;
            }
            List<StoreStockDTO> availableStock = storeDAO.getStock(source.id()).stream()
                    .filter(stock -> stock.quantity() > 0).toList();
            if (availableStock.isEmpty()) {
                showError("There is no stock available to transfer from this shop.");
                return;
            }

            ComboBox<StoreStockDTO> products = new ComboBox<>(FXCollections.observableArrayList(availableStock));
            products.setConverter(new StringConverter<>() {
                @Override
                public String toString(StoreStockDTO stock) {
                    return stock == null ? "" : stock.productName() + " (available: " + stock.quantity() + ")";
                }

                @Override
                public StoreStockDTO fromString(String value) {
                    return null;
                }
            });
            products.getSelectionModel().selectFirst();
            ComboBox<StoreDTO> destination = new ComboBox<>(FXCollections.observableArrayList(destinations));
            destination.getSelectionModel().selectFirst();
            TextField quantity = new TextField();
            quantity.setPromptText("Quantity");
            quantity.setTextFormatter(new javafx.scene.control.TextFormatter<>(change ->
                    change.getControlNewText().matches("\\d*") ? change : null));
            TextField note = new TextField();
            note.setPromptText("Optional note");

            javafx.scene.layout.GridPane content = new javafx.scene.layout.GridPane();
            content.setHgap(10);
            content.setVgap(10);
            content.addRow(0, new Label("Product"), products);
            content.addRow(1, new Label("To shop"), destination);
            content.addRow(2, new Label("Quantity"), quantity);
            content.addRow(3, new Label("Note"), note);

            Dialog<ButtonType> dialog = new Dialog<>();
            dialog.setTitle("Transfer Stock");
            dialog.setHeaderText("From " + source.name());
            ButtonType transfer = new ButtonType("Transfer", ButtonBar.ButtonData.OK_DONE);
            dialog.getDialogPane().getButtonTypes().addAll(transfer, ButtonType.CANCEL);
            dialog.getDialogPane().setContent(content);
            dialog.getDialogPane().lookupButton(transfer).addEventFilter(
                    javafx.event.ActionEvent.ACTION, event -> {
                        try {
                            StoreStockDTO stock = products.getValue();
                            if (stock == null || destination.getValue() == null || quantity.getText().isBlank()) {
                                throw new IllegalArgumentException("Select a product, destination, and quantity.");
                            }
                            int amount = Integer.parseInt(quantity.getText());
                            storeDAO.transferStock(source.id(), destination.getValue().id(), stock.productId(),
                                    amount, authenticatedUser == null ? null
                                            : uniqueIdentification.uuidToBytes(authenticatedUser.getUserId()),
                                    note.getText());
                        } catch (IllegalArgumentException e) {
                            event.consume();
                            showError(e.getMessage());
                        } catch (Exception e) {
                            event.consume();
                            logger.error("Failed to transfer stock", e);
                            showError("Stock could not be transferred.");
                        }
                    });
            if (dialog.showAndWait().filter(transfer::equals).isPresent()) {
                refreshStock(source);
            }
        } catch (Exception e) {
            logger.error("Unable to load stock transfer options", e);
            showError("Transfer options could not be loaded.");
        }
    }

    @FXML
    private void showTransferHistory() {
        try {
            TableView<TransferHistoryDTO> table = new TableView<>(
                    FXCollections.observableArrayList(storeDAO.getTransferHistory()));
            table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
            addHistoryColumn(table, "Date", TransferHistoryDTO::transferDate);
            addHistoryColumn(table, "Product", TransferHistoryDTO::productName);
            addHistoryColumn(table, "From", TransferHistoryDTO::fromShop);
            addHistoryColumn(table, "To", TransferHistoryDTO::toShop);
            javafx.scene.control.TableColumn<TransferHistoryDTO, Integer> quantity =
                    new javafx.scene.control.TableColumn<>("Qty");
            quantity.setCellValueFactory(cell ->
                    new javafx.beans.property.ReadOnlyObjectWrapper<>(cell.getValue().quantity()));
            table.getColumns().add(quantity);
            addHistoryColumn(table, "By", entry -> Objects.requireNonNullElse(entry.createdBy(), "—"));
            addHistoryColumn(table, "Note", entry -> Objects.requireNonNullElse(entry.note(), "—"));
            table.setPrefSize(760, 360);

            Dialog<ButtonType> dialog = new Dialog<>();
            dialog.setTitle("Transfer History");
            dialog.setHeaderText("Recorded stock movements between shops");
            dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
            dialog.getDialogPane().setContent(table);
            dialog.showAndWait();
        } catch (Exception e) {
            logger.error("Failed to show stock transfer history", e);
            showError("Transfer history could not be loaded.");
        }
    }

    private void addHistoryColumn(TableView<TransferHistoryDTO> table, String title,
                                  java.util.function.Function<TransferHistoryDTO, String> value) {
        javafx.scene.control.TableColumn<TransferHistoryDTO, String> column =
                new javafx.scene.control.TableColumn<>(title);
        column.setCellValueFactory(cell ->
                new javafx.beans.property.ReadOnlyStringWrapper(value.apply(cell.getValue())));
        table.getColumns().add(column);
    }

    private void selectShop(StoreDTO selected) {
        if (selected == null) {
            selectedShopLabel.setText("Select a shop to view its stock");
            stockTable.getItems().clear();
            return;
        }
        StoreContext.setSelectedStore(selected);
        onShopsChanged.run();
        nameField.setText(selected.name());
        locationField.setText(selected.location());
        currencyField.setValue(selected.currency());
        selectedShopLabel.setText(selected.name() + " stock");
        refreshStock(selected);
    }

    private void refreshShops() {
        try {
            storesTable.setItems(FXCollections.observableArrayList(storeDAO.getStores()));
        } catch (Exception e) {
            logger.error("Failed to load shops", e);
            showError("Shops could not be loaded.");
        }
    }

    private void refreshStock(StoreDTO shop) {
        try {
            stockTable.setItems(FXCollections.observableArrayList(storeDAO.getStock(shop.id())));
        } catch (Exception e) {
            logger.error("Failed to load shop stock", e);
            showError("Shop stock could not be loaded.");
        }
    }

    private void showError(String message) {
        javafx.stage.Window owner = storesTable.getScene() == null
                ? null : storesTable.getScene().getWindow();
        AppDialogService.showMessage(owner, "Shop management",
                "Unable to complete this action", message, AppDialogService.Kind.ERROR);
    }
}
