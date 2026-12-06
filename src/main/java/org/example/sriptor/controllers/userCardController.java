package org.example.sriptor.controllers;

import javafx.fxml.FXML;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.example.sriptor.models.user;

import java.util.Locale;

public class userCardController {
    @FXML private VBox card;
    @FXML private Label roleLabel;
    @FXML private StackPane avatar;
    @FXML private Label initialsLabel;
    @FXML private Label nameLabel;
    @FXML private Label emailLabel;
    @FXML private Label statusLabel;
    @FXML private Label lastSignInLabel;

    private Runnable openSettings;

    public void setUser(user account, String lastSignedIn, Runnable openSettings) {
        String roleClass = switch (account.getRole()) {
            case "MANAGER" -> "role-manager";
            case "CASHIER" -> "role-cashier";
            default -> "role-admin";
        };
        roleLabel.setText(user.Role.valueOf(account.getRole()).toString());
        roleLabel.getStyleClass().add(roleClass);
        avatar.getStyleClass().add(roleClass);
        String firstName = account.getFirstName() == null ? "" : account.getFirstName().trim();
        String lastName = account.getLastName() == null ? "" : account.getLastName().trim();
        String initials = initialOf(firstName) + initialOf(lastName);
        initialsLabel.setText(initials.isEmpty() ? "?" : initials.toUpperCase(Locale.ROOT));
        nameLabel.setText((firstName + " " + lastName).trim());
        emailLabel.setText(account.getEmail());
        statusLabel.setText(Boolean.TRUE.equals(account.getIsActive()) ? "●  Active" : "Inactive");
        statusLabel.getStyleClass().add(Boolean.TRUE.equals(account.getIsActive()) ? "active" : "inactive");
        lastSignInLabel.setText(lastSignedIn);
        card.setAccessibleRole(AccessibleRole.BUTTON);
        card.setAccessibleText("Edit " + nameLabel.getText() + ", " + roleLabel.getText());
        this.openSettings = openSettings;
    }

    private String initialOf(String name) {
        return name.isEmpty() ? "" : name.substring(0, 1);
    }

    @FXML
    private void openSettings(MouseEvent event) {
        if (openSettings != null) {
            openSettings.run();
        }
    }

    @FXML
    private void handleKeyPress(KeyEvent event) {
        if ((event.getCode() == KeyCode.ENTER || event.getCode() == KeyCode.SPACE)
                && openSettings != null) {
            openSettings.run();
            event.consume();
        }
    }
}
