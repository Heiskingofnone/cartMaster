package org.example.sriptor.controllers;

import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.example.sriptor.dto.TopSellerDTO;

public class topSellerRowController {
    @FXML private StackPane bar;
    @FXML private Region fill;
    @FXML private Label nameLabel;
    @FXML private Label unitsLabel;

    public void setData(TopSellerDTO seller, int maximumUnits) {
        double relativeWidth = maximumUnits == 0 ? 0
                : (double) seller.getUnitsSold() / maximumUnits;
        fill.maxWidthProperty().bind(bar.widthProperty().multiply(relativeWidth));
        fill.prefWidthProperty().bind(fill.maxWidthProperty());
        StackPane.setAlignment(fill, javafx.geometry.Pos.CENTER_LEFT);
        StackPane.setAlignment(nameLabel, javafx.geometry.Pos.CENTER_LEFT);
        nameLabel.setText(seller.getProductName());
        nameLabel.setTextOverrun(OverrunStyle.ELLIPSIS);
        unitsLabel.setText(seller.getUnitsSold() + " sold");
    }
}
