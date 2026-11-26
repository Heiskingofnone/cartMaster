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

    @FXML private TableView<StoreDTO> storesTable;
    @FXML private TableColumn<StoreDTO, String> shopNameColumn;
    @FXML private TableColumn<StoreDTO, String> locationColumn;
    @FXML private TableColumn<StoreDTO, String> currencyColumn;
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

    private final storeDAO storeDAO = new storeDAO();
    private user authenticatedUser;

    public void setAuthenticatedUser(user authenticatedUser) {
        this.authenticatedUser = authenticatedUser;
    }

    @FXML
    private void initialize() {
        shopNameColumn.setCellValueFactory(cell ->
                new javafx.beans.property.ReadOnlyStringWrapper(cell.getValue().name()));
        locationColumn.setCellValueFactory(cell ->
                new javafx.beans.property.ReadOnlyStringWrapper(cell.getValue().location()));
        currencyColumn.setCellValueFactory(cell ->
                new javafx.beans.property.ReadOnlyStringWrapper(cell.getValue().currency()));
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
        boolean admin = authenticatedUser != null
                && authenticatedUser.getRole().equals(user.Role.ADMIN.name());
        saveShopButton.setDisable(!admin);
        assignStaffButton.setDisable(!admin);
        removeStaffButton.setDisable(!admin);
        // The controller factory supplies the signed-in user before FXML calls initialize().
        storesTable.getSelectionModel().selectedItemProperty().addListener(
                (observable, previous, selected) -> selectShop(selected));
        staffTable.getSelectionModel().selectedItemProperty().addListener(
                (observable, previous, selected) -> removeStaffButton.setDisable(!admin || selected == null));
        refreshShops();
        refreshAssignableStaff();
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
            refreshAssignableStaff();
        } catch (Exception e) {
            logger.error("Failed to remove staff from shop {}", selectedShop.id(), e);
            showError("Staff could not be removed from this shop.");
        }
    }

    private void selectShop(StoreDTO selected) {
        if (selected == null) {
            selectedShopLabel.setText("Select a shop to manage its staff");
            staffTable.getItems().clear();
            return;
        }
        nameField.setText(selected.name());
        locationField.setText(selected.location());
        currencyField.setValue(selected.currency());
        selectedShopLabel.setText(selected.name() + " staff");
        refreshStaff(selected);
    }

    private void refreshShops() {
        try {
            storesTable.setItems(FXCollections.observableArrayList(storeDAO.getStores()));
        } catch (Exception e) {
            logger.error("Failed to load shops", e);
            showError("Shops could not be loaded.");
        }
    }

    private void refreshStaff(StoreDTO shop) {
        try {
            staffTable.setItems(FXCollections.observableArrayList(storeDAO.getStaffForStore(shop.id())));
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

    private void showError(String message) {
        javafx.stage.Window owner = storesTable.getScene() == null
                ? null : storesTable.getScene().getWindow();
        AppDialogService.showMessage(owner, "Shop management",
                "Unable to complete this action", message, AppDialogService.Kind.ERROR);
    }
}
