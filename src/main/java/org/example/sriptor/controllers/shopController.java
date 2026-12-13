package org.example.sriptor.controllers;

import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import org.example.sriptor.dao.storeDAO;
import org.example.sriptor.dto.ShopStaffDTO;
import org.example.sriptor.dto.StoreDTO;
import org.example.sriptor.models.user;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Objects;

public class shopController {
    private static final Logger logger = LoggerFactory.getLogger(shopController.class);
    private static final List<String> CURRENCIES = List.of("GHS", "NGN", "USD");

    @FXML private ListView<StoreDTO> storesTable;
    @FXML private TableView<ShopStaffDTO> staffTable;
    @FXML private TableColumn<ShopStaffDTO, String> staffNameColumn;
    @FXML private TableColumn<ShopStaffDTO, String> staffEmailColumn;
    @FXML private TableColumn<ShopStaffDTO, String> staffRoleColumn;
    @FXML private TableColumn<ShopStaffDTO, String> staffStatusColumn;
    @FXML private TextField nameField;
    @FXML private TextField locationField;
    @FXML private ComboBox<String> currencyField;
    @FXML private Label selectedShopLabel;
    @FXML private Button saveShopButton;
    @FXML private ComboBox<ShopStaffDTO> staffSelector;
    @FXML private Button assignStaffButton;
    @FXML private Button removeStaffButton;
    @FXML private VBox shopUnselectedState;
    @FXML private VBox shopEditorContent;
    @FXML private Button emptyNewShopButton;

    private final storeDAO storeDAO = new storeDAO();
    private user authenticatedUser;
    private boolean creatingShop;

    public void setAuthenticatedUser(user authenticatedUser) {
        this.authenticatedUser = authenticatedUser;
    }

    @FXML
    private void initialize() {
        staffNameColumn.setCellValueFactory(cell ->
                new javafx.beans.property.ReadOnlyStringWrapper(cell.getValue().name()));
        staffEmailColumn.setCellValueFactory(cell ->
                new javafx.beans.property.ReadOnlyStringWrapper(cell.getValue().email()));
        staffRoleColumn.setCellValueFactory(cell ->
                new javafx.beans.property.ReadOnlyStringWrapper(cell.getValue().role()));
        staffStatusColumn.setCellValueFactory(cell ->
                new javafx.beans.property.ReadOnlyStringWrapper(
                        cell.getValue().active() ? "Active" : "Inactive"));
        currencyField.setItems(FXCollections.observableArrayList(CURRENCIES));
        currencyField.setValue("GHS");
        storesTable.setCellFactory(list -> new ShopLocationCell());
        staffSelector.setCellFactory(list -> staffCell());
        staffSelector.setButtonCell(staffCell());
        staffSelector.setMinWidth(300);
        staffSelector.setPrefWidth(360);
        boolean admin = authenticatedUser != null
                && authenticatedUser.getRole().equals(user.Role.ADMIN.name());
        saveShopButton.setDisable(true);
        assignStaffButton.setDisable(!admin);
        removeStaffButton.setDisable(true);
        emptyNewShopButton.setDisable(!admin);
        nameField.setDisable(!admin);
        locationField.setDisable(!admin);
        currencyField.setDisable(!admin);
        nameField.textProperty().addListener((observable, previous, current) -> updateSaveButtonState());
        locationField.textProperty().addListener((observable, previous, current) -> updateSaveButtonState());
        currencyField.valueProperty().addListener((observable, previous, current) -> updateSaveButtonState());
        // The controller factory supplies the signed-in user before FXML calls initialize().
        storesTable.getSelectionModel().selectedItemProperty().addListener(
                (observable, previous, selected) -> selectShop(selected));
        staffTable.getSelectionModel().selectedItemProperty().addListener(
                (observable, previous, selected) -> updateRemoveButtonState());
        refreshShops();
        refreshAssignableStaff();
        showUnselectedState();
        updateSaveButtonState();
        updateRemoveButtonState();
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
            creatingShop = false;
            showEditorState();
            updateSaveButtonState();
        } catch (Exception e) {
            logger.error("Failed to save shop", e);
            showError("The shop could not be saved.");
        }
    }

    @FXML
    private void newShop() {
        creatingShop = true;
        storesTable.getSelectionModel().clearSelection();
        nameField.clear();
        locationField.clear();
        currencyField.setValue("GHS");
        showEditorState();
        selectedShopLabel.setText("Team");
        staffTable.getItems().clear();
        staffSelector.setValue(null);
        assignStaffButton.setDisable(true);
        removeStaffButton.setDisable(true);
        nameField.requestFocus();
    }

    @FXML
    private void assignStaff() {
        StoreDTO selectedShop = storesTable.getSelectionModel().getSelectedItem();
        ShopStaffDTO selectedStaff = staffSelector.getValue();
        if (selectedShop == null || selectedStaff == null) {
            showError("Select a shop and a staff member.");
            return;
        }
        try {
            storeDAO.assignStaffToStore(selectedStaff.userId(), selectedShop.id());
            refreshStaff(selectedShop);
            refreshAssignableStaff();
        } catch (IllegalArgumentException e) {
            showError(e.getMessage());
        } catch (Exception e) {
            logger.error("Failed to assign staff to shop {}", selectedShop.id(), e);
            showError("Staff could not be assigned to this shop.");
        }
    }

    @FXML
    private void removeStaff() {
        StoreDTO selectedShop = storesTable.getSelectionModel().getSelectedItem();
        ShopStaffDTO selectedStaff = staffTable.getSelectionModel().getSelectedItem();
        if (selectedShop == null || selectedStaff == null) {
            showError("Select a staff member to remove from this shop.");
            return;
        }
        try {
            storeDAO.removeStaffFromStore(selectedStaff.userId(), selectedShop.id());
            refreshStaff(selectedShop);
            staffTable.getSelectionModel().clearSelection();
            updateRemoveButtonState();
            refreshAssignableStaff();
        } catch (Exception e) {
            logger.error("Failed to remove staff from shop {}", selectedShop.id(), e);
            showError("Staff could not be removed from this shop.");
        }
    }

    private void selectShop(StoreDTO selected) {
        if (selected == null) {
            if (!creatingShop) {
                showUnselectedState();
                staffTable.getItems().clear();
            }
            return;
        }
        creatingShop = false;
        showEditorState();
        nameField.setText(selected.name());
        locationField.setText(selected.location());
        currencyField.setValue(selected.currency());
        selectedShopLabel.setText(selected.name() + " team");
        boolean admin = authenticatedUser != null
                && authenticatedUser.getRole().equals(user.Role.ADMIN.name());
        assignStaffButton.setDisable(!admin);
        refreshStaff(selected);
        updateSaveButtonState();
        updateRemoveButtonState();
    }

    private ListCell<ShopStaffDTO> staffCell() {
        return new ListCell<>() {
            @Override
            protected void updateItem(ShopStaffDTO staff, boolean empty) {
                super.updateItem(staff, empty);
                setText(empty || staff == null ? null : staff.name() + " (" + staff.role() + ")");
                setTooltip(empty || staff == null
                        ? null : new Tooltip(staff.name() + " • " + staff.email() + " • " + staff.role()));
            }
        };
    }

    private final class ShopLocationCell extends ListCell<StoreDTO> {
        private final VBox content = new VBox(3);
        private final HBox details = new HBox();
        private final Label shopName = new Label();
        private final Label shopLocation = new Label();
        private final Label shopCurrency = new Label();

        private ShopLocationCell() {
            content.getStyleClass().add("shop-location-item");
            details.getStyleClass().add("shop-location-details");
            shopName.getStyleClass().add("shop-location-name");
            shopLocation.getStyleClass().add("shop-location-address");
            shopCurrency.getStyleClass().add("shop-location-currency");
            HBox.setHgrow(shopLocation, javafx.scene.layout.Priority.ALWAYS);
            details.getChildren().addAll(shopLocation, shopCurrency);
            content.getChildren().addAll(shopName, details);
            setContentDisplay(javafx.scene.control.ContentDisplay.GRAPHIC_ONLY);
        }

        @Override
        protected void updateItem(StoreDTO shop, boolean empty) {
            super.updateItem(shop, empty);
            if (empty || shop == null) {
                setGraphic(null);
                return;
            }
            shopName.setText(shop.name());
            shopLocation.setText(shop.location());
            shopCurrency.setText(shop.currency());
            setGraphic(content);
        }
    }

    private void refreshShops() {
        try {
            List<StoreDTO> shops = storeDAO.getStores();
            storesTable.setItems(FXCollections.observableArrayList(shops));
        } catch (Exception e) {
            logger.error("Failed to load shops", e);
            showError("Shops could not be loaded.");
        }
    }

    private void refreshStaff(StoreDTO shop) {
        try {
            staffTable.setItems(FXCollections.observableArrayList(storeDAO.getStaffForStore(shop.id())));
            staffTable.getSelectionModel().clearSelection();
            updateRemoveButtonState();
        } catch (Exception e) {
            logger.error("Failed to load staff for shop {}", shop.id(), e);
            showError("Shop staff could not be loaded.");
        }
    }

    private void refreshAssignableStaff() {
        try {
            staffSelector.setItems(FXCollections.observableArrayList(storeDAO.getAssignableStaff()));
        } catch (Exception e) {
            logger.error("Failed to load staff assignment options", e);
            showError("Staff assignment options could not be loaded.");
        }
    }

    private void showUnselectedState() {
        shopUnselectedState.setVisible(true);
        shopUnselectedState.setManaged(true);
        shopEditorContent.setVisible(false);
        shopEditorContent.setManaged(false);
    }

    private void showEditorState() {
        shopUnselectedState.setVisible(false);
        shopUnselectedState.setManaged(false);
        shopEditorContent.setVisible(true);
        shopEditorContent.setManaged(true);
    }

    private void updateSaveButtonState() {
        if (saveShopButton == null || nameField == null || locationField == null || currencyField == null) {
            return;
        }
        boolean admin = authenticatedUser != null
                && authenticatedUser.getRole().equals(user.Role.ADMIN.name());
        StoreDTO selected = storesTable == null ? null : storesTable.getSelectionModel().getSelectedItem();
        boolean changed;
        if (creatingShop) {
            changed = !nameField.getText().isBlank()
                    || !locationField.getText().isBlank()
                    || !"GHS".equals(currencyField.getValue());
        } else if (selected != null) {
            changed = !nameField.getText().trim().equals(selected.name())
                    || !locationField.getText().trim().equals(selected.location())
                    || !Objects.equals(currencyField.getValue(), selected.currency());
        } else {
            changed = false;
        }
        boolean disabled = !admin || !changed;
        saveShopButton.setDisable(disabled);
        saveShopButton.setStyle(
                "-fx-background-color: " + (disabled ? "#AABBDD" : "#3478F6") + ";" +
                "-fx-text-fill: white;" +
                "-fx-background-radius: 9px;" +
                "-fx-border-color: transparent;" +
                "-fx-padding: 9px 14px;" +
                "-fx-opacity: 1;");
    }

    private void updateRemoveButtonState() {
        if (removeStaffButton == null || staffTable == null || storesTable == null) {
            return;
        }
        boolean admin = authenticatedUser != null
                && authenticatedUser.getRole().equals(user.Role.ADMIN.name());
        removeStaffButton.setDisable(!admin
                || storesTable.getSelectionModel().getSelectedItem() == null
                || staffTable.getSelectionModel().getSelectedItem() == null);
    }

    private void showError(String message) {
        javafx.stage.Window owner = storesTable.getScene() == null
                ? null : storesTable.getScene().getWindow();
        AppDialogService.showMessage(owner, "Shop management",
                "Unable to complete this action", message, AppDialogService.Kind.ERROR);
    }
}
