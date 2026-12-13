package org.example.sriptor.controllers;

import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

import java.util.EnumMap;
import java.util.Map;

public class inventoryProductDialogController {
    @FXML private Button locationsButton;
    @FXML private Button detailsButton;
    @FXML private Button receiveButton;
    @FXML private Button moveButton;
    @FXML private VBox sectionContent;
    @FXML private Label feedback;

    public Map<inventoryController.ProductSection, Button> getNavigationButtons() {
        Map<inventoryController.ProductSection, Button> buttons =
                new EnumMap<>(inventoryController.ProductSection.class);
        buttons.put(inventoryController.ProductSection.LOCATIONS, locationsButton);
        buttons.put(inventoryController.ProductSection.DETAILS, detailsButton);
        buttons.put(inventoryController.ProductSection.RECEIVE, receiveButton);
        buttons.put(inventoryController.ProductSection.MOVE, moveButton);
        return buttons;
    }

    public VBox getSectionContent() {
        return sectionContent;
    }

    public Label getFeedback() {
        return feedback;
    }

    public void setCanManageInventory(boolean canManageInventory) {
        setVisible(detailsButton, canManageInventory);
        setVisible(receiveButton, canManageInventory);
        setVisible(moveButton, canManageInventory);
    }

    private void setVisible(Button button, boolean visible) {
        button.setVisible(visible);
        button.setManaged(visible);
    }
}
