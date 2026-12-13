package org.example.sriptor.controllers;

import javafx.fxml.FXML;
import javafx.scene.control.Button;

public class categoryTagController {
    @FXML private Button tagButton;

    public void setCategory(String name, Runnable onRemove) {
        tagButton.setText(name + "  ×");
        tagButton.setOnAction(event -> onRemove.run());
    }
}
