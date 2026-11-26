package org.example.sriptor.controllers;

import javafx.fxml.FXML;
import javafx.scene.control.MenuItem;

public class categorySuggestionController {
    @FXML private MenuItem suggestion;

    public void setData(String text, Runnable action) {
        suggestion.setText(text);
        suggestion.setOnAction(event -> action.run());
    }
}
