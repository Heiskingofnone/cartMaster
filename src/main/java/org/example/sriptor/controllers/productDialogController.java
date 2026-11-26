package org.example.sriptor.controllers;

import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.control.TextFormatter;
import org.example.sriptor.dto.CategoryDTO;
import org.example.sriptor.models.product;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

public class productDialogController {
    @FXML private TextField nameField;
    @FXML private TextField costField;
    @FXML private TextField priceField;
    @FXML private TextField skuField;
    @FXML private TextField quantityField;
    @FXML private Label quantityLabel;
    @FXML private Label stockLocationLabel;
    @FXML private HBox costRow;
    @FXML private categoryPickerController categoryPickerController;

    @FXML
    private void initialize() {
        costField.setTextFormatter(decimalFormatter());
        priceField.setTextFormatter(decimalFormatter());
        quantityField.setTextFormatter(new TextFormatter<>(change ->
                change.getControlNewText().matches("\\d*") ? change : null));
    }

    public void setData(List<CategoryDTO> categories, product existingProduct) {
        categoryPickerController.setData(categories,
                existingProduct == null ? List.of() : existingProduct.getCategoryNames());
        if (existingProduct == null) {
            return;
        }
        nameField.setText(existingProduct.getProductName());
        costField.setText(String.format(Locale.ROOT, "%.2f", existingProduct.getProductCostPrice()));
        priceField.setText(String.format(Locale.ROOT, "%.2f", existingProduct.getProductPrice()));
        skuField.setText(Objects.requireNonNullElse(existingProduct.getSku(), ""));
        // Existing products edit catalog details only; stock changes use the inventory workflow.
        quantityField.setManaged(false);
        quantityField.setVisible(false);
        quantityLabel.setManaged(false);
        quantityLabel.setVisible(false);
        stockLocationLabel.setManaged(false);
        stockLocationLabel.setVisible(false);
    }

    public void setManagerMode(boolean managerMode) {
        if (managerMode) {
            costRow.setManaged(false);
            costRow.setVisible(false);
            priceField.setDisable(true);
        }
    }

    public void setStockLocation(String storeName) {
        stockLocationLabel.setText("Initial quantity for " + storeName);
    }

    public String getName() {
        return nameField.getText();
    }

    public String getCost() {
        return costField.getText();
    }

    public String getPrice() {
        return priceField.getText();
    }

    public String getSku() {
        return skuField.getText();
    }

    public String getQuantity() {
        return quantityField.getText();
    }

    public List<String> getSelectedCategories() {
        categoryPickerController.addTypedCategory();
        return categoryPickerController.getSelectedNames();
    }

    private TextFormatter<String> decimalFormatter() {
        return new TextFormatter<>(change ->
                change.getControlNewText().matches("\\d*(\\.\\d{0,2})?") ? change : null);
    }
}
