package org.example.sriptor.controllers;

import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

public class messageDialogController {
    @FXML private VBox content;
    @FXML private Label iconLabel;
    @FXML private Label headingLabel;
    @FXML private Label messageLabel;
    @FXML private TextField inputField;

    public void setMessage(String heading, String message, AppDialogService.Kind kind, String initialValue) {
        headingLabel.setText(heading);
        messageLabel.setText(message);
        content.getStyleClass().setAll("app-message-content", "tone-" + kind.name().toLowerCase());
        iconLabel.setText(switch (kind) {
            case INFO -> "i";
            case ERROR -> "!";
            case CONFIRMATION -> "?";
        });
        if (initialValue != null) {
            inputField.setText(initialValue);
            inputField.setManaged(true);
            inputField.setVisible(true);
        }
    }

    public void setPrompt(String prompt) {
        if (prompt != null) {
            inputField.setPromptText(prompt);
            inputField.setManaged(true);
            inputField.setVisible(true);
        }
    }

    public String getInputValue() {
        return inputField.getText();
    }
}
