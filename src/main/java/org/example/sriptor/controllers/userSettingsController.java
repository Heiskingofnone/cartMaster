package org.example.sriptor.controllers;

import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import org.example.sriptor.models.user;
import org.example.sriptor.services.UserManagementService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.SQLException;
import java.util.Objects;

public class userSettingsController {
    private static final Logger logger = LoggerFactory.getLogger(userSettingsController.class);
    private final UserManagementService userManagementService = new UserManagementService();

    @FXML private VBox sidebar;
    @FXML private StackPane contentPanel;
    @FXML private VBox profilePanel;
    @FXML private VBox rolePanel;
    @FXML private VBox actionsPanel;
    @FXML private Button profileNav;
    @FXML private Button roleNav;
    @FXML private Button actionsNav;
    @FXML private TextField firstNameField;
    @FXML private TextField lastNameField;
    @FXML private TextField emailField;
    @FXML private TextField phoneField;
    @FXML private ComboBox<user.Role> roleComboBox;
    @FXML private Label accountStatusLabel;
    @FXML private Button accountStatusButton;

    private user account;
    private Runnable onAccountStatusChanged;
    private Window owner;

    @FXML
    private void initialize() {
        roleComboBox.setItems(FXCollections.observableArrayList(user.Role.values()));
        roleComboBox.setCellFactory(list -> new javafx.scene.control.ListCell<>() {
            @Override
            protected void updateItem(user.Role role, boolean empty) {
                super.updateItem(role, empty);
                setText(empty || role == null ? null : role.toString());
            }
        });
        roleComboBox.setButtonCell(new javafx.scene.control.ListCell<>() {
            @Override
            protected void updateItem(user.Role role, boolean empty) {
                super.updateItem(role, empty);
                setText(empty || role == null ? null : role.toString());
            }
        });
    }

    public void setUser(user account, Window owner, Runnable onAccountStatusChanged) {
        this.account = account;
        this.owner = owner;
        this.onAccountStatusChanged = onAccountStatusChanged;
        firstNameField.setText(account.getFirstName());
        lastNameField.setText(account.getLastName());
        emailField.setText(account.getEmail());
        phoneField.setText(Objects.requireNonNullElse(account.getPhoneNumber(), ""));
        roleComboBox.setValue(user.Role.valueOf(account.getRole()));
        updateAccountStatus();
        showSection(profilePanel, profileNav);
    }

    public void saveChanges() throws SQLException {
        userManagementService.updateProfile(account.getUserId(),
                firstNameField.getText(), lastNameField.getText(), emailField.getText(),
                phoneField.getText(), roleComboBox.getValue());
    }

    @FXML
    private void showProfile() {
        showSection(profilePanel, profileNav);
    }

    @FXML
    private void showRole() {
        showSection(rolePanel, roleNav);
    }

    @FXML
    private void showActions() {
        showSection(actionsPanel, actionsNav);
    }

    @FXML
    private void toggleAccountStatus() {
        boolean activate = !Boolean.TRUE.equals(account.getIsActive());
        boolean confirmed = AppDialogService.confirm(owner,
                activate ? "Activate account" : "Deactivate account",
                activate ? "Restore this user's access?" : "Remove this user's access?",
                activate
                        ? "The user will be able to sign in again."
                        : "The user will no longer be able to sign in. Their activity history will be kept.",
                activate ? "Activate" : "Deactivate", AppDialogService.Kind.CONFIRMATION);
        if (!confirmed) {
            return;
        }
        try {
            userManagementService.setActive(account.getUserId(), activate);
            account.setIsActive(activate);
            updateAccountStatus();
            if (onAccountStatusChanged != null) {
                onAccountStatusChanged.run();
            }
        } catch (IllegalArgumentException e) {
            showError(e.getMessage());
        } catch (SQLException e) {
            logger.error("Failed to change active status for user {}", account.getUserId(), e);
            showError("Account status could not be changed. Check the database connection and try again.");
        }
    }

    private void updateAccountStatus() {
        boolean active = Boolean.TRUE.equals(account.getIsActive());
        accountStatusLabel.setText(active
                ? "This account is currently active." : "This account is currently inactive.");
        accountStatusButton.setText(active ? "Deactivate account" : "Activate account");
        accountStatusButton.getStyleClass().removeAll("settings-danger-button", "users-primary-button");
        accountStatusButton.getStyleClass().add(active ? "settings-danger-button" : "users-primary-button");
    }

    private void showSection(Node selectedPanel, Button selectedNavigation) {
        for (Node panel : contentPanel.getChildren()) {
            panel.setVisible(panel == selectedPanel);
            panel.setManaged(panel == selectedPanel);
        }
        for (Node navigation : sidebar.getChildren()) {
            navigation.getStyleClass().remove("selected");
        }
        selectedNavigation.getStyleClass().add("selected");
    }

    private void showError(String message) {
        AppDialogService.showMessage(owner, "Users",
                "Unable to complete this action", message, AppDialogService.Kind.ERROR);
    }
}
