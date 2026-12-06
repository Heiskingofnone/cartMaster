package org.example.sriptor.controllers;

import javafx.fxml.FXML;
import javafx.scene.control.ListView;
import org.example.sriptor.dto.CategoryDTO;
import org.example.sriptor.services.InventoryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.SQLException;

public class categoryManagementController {
    private static final Logger logger = LoggerFactory.getLogger(categoryManagementController.class);
    @FXML private ListView<CategoryDTO> categoryList;

    private InventoryService inventoryService;
    private Runnable onCategoriesChanged;

    public void setData(InventoryService inventoryService, Runnable onCategoriesChanged)
            throws SQLException {
        this.inventoryService = inventoryService;
        this.onCategoriesChanged = onCategoriesChanged;
        refreshCategories();
    }

    @FXML
    private void addCategory() {
        AppDialogService.prompt(categoryList.getScene().getWindow(), "Add Category",
                "Create a product category", "Enter a name for the new category.",
                "Category name", null, "Add")
                .ifPresent(name -> {
            try {
                inventoryService.addCategory(name);
                refreshCategories();
                onCategoriesChanged.run();
            } catch (IllegalArgumentException e) {
                showError(e.getMessage());
            } catch (SQLException e) {
                logger.error("Failed to add product category", e);
                showError("The category could not be saved.");
            }
        });
    }

    @FXML
    private void renameCategory() {
        CategoryDTO selected = categoryList.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showError("Select a category to rename.");
            return;
        }
        AppDialogService.prompt(categoryList.getScene().getWindow(), "Rename Category",
                "Rename " + selected.getName(), "Enter the new category name.",
                "Category name", selected.getName(), "Save")
                .ifPresent(name -> {
            try {
                inventoryService.renameCategory(selected, name);
                refreshCategories();
                onCategoriesChanged.run();
            } catch (IllegalArgumentException e) {
                showError(e.getMessage());
            } catch (SQLException e) {
                logger.error("Failed to rename product category", e);
                showError("The category could not be renamed.");
            }
        });
    }

    private void refreshCategories() throws SQLException {
        categoryList.getItems().setAll(inventoryService.getCategories());
    }

    private void showError(String message) {
        AppDialogService.showMessage(categoryList.getScene().getWindow(),
                "Inventory", "Unable to complete this action", message, AppDialogService.Kind.ERROR);
    }
}
