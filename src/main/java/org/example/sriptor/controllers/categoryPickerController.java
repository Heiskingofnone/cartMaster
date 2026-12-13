package org.example.sriptor.controllers;

import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Side;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import org.example.sriptor.dto.CategoryDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public class categoryPickerController {
    private static final Logger logger = LoggerFactory.getLogger(categoryPickerController.class);
    @FXML private TextField categoryField;
    @FXML private Label hint;
    @FXML private FlowPane selectedTags;
    @FXML private ContextMenu suggestions;

    private final List<CategoryDTO> availableCategories = new ArrayList<>();
    private final List<String> selectedNames = new ArrayList<>();

    @FXML
    private void initialize() {
        categoryField.textProperty().addListener((observable, oldValue, newValue) -> updateSuggestions());
    }

    public void setData(List<CategoryDTO> categories, List<String> initialNames) {
        availableCategories.clear();
        availableCategories.addAll(categories);
        selectedNames.clear();
        selectedNames.addAll(initialNames);
        renderTags();
    }

    public List<String> getSelectedNames() {
        return List.copyOf(selectedNames);
    }

    @FXML
    public void addTypedCategory() {
        String value = categoryField.getText() == null ? "" : categoryField.getText().trim();
        if (!value.isEmpty()) {
            addCategoryName(value);
        }
    }

    @FXML
    private void showSuggestions() {
        if (suggestions.getItems().isEmpty()) {
            updateSuggestions();
        }
        if (!suggestions.getItems().isEmpty() && categoryField.getScene() != null) {
            suggestions.show(categoryField, Side.BOTTOM, 0, 0);
        }
    }

    private void addCategoryName(String name) {
        if (selectedNames.stream().noneMatch(existing -> existing.equalsIgnoreCase(name))) {
            selectedNames.add(name);
            renderTags();
        }
        categoryField.clear();
        suggestions.hide();
        hint.setText("");
    }

    private void renderTags() {
        List<javafx.scene.Node> tags = new ArrayList<>();
        for (String name : selectedNames) {
            try {
                FXMLLoader loader = new FXMLLoader(Objects.requireNonNull(
                        getClass().getResource("/org/example/sriptor/views/categoryTag.fxml")));
                tags.add(loader.load());
                categoryTagController controller = loader.getController();
                controller.setCategory(name, () -> {
                    selectedNames.remove(name);
                    renderTags();
                });
            } catch (IOException e) {
                logger.error("Failed to load category tag view", e);
                throw new IllegalStateException("Category tags could not be displayed", e);
            }
        }
        selectedTags.getChildren().setAll(tags);
    }

    private void updateSuggestions() {
        String query = categoryField.getText() == null ? "" : categoryField.getText().trim();
        suggestions.getItems().clear();
        if (query.isEmpty()) {
            hint.setText("");
            return;
        }

        availableCategories.stream()
                .filter(category -> category.getName().toLowerCase(Locale.ROOT)
                        .contains(query.toLowerCase(Locale.ROOT)))
                .filter(category -> selectedNames.stream()
                        .noneMatch(selected -> selected.equalsIgnoreCase(category.getName())))
                .forEach(category -> addSuggestion(category.getName(),
                        () -> addCategoryName(category.getName())));

        boolean categoryExists = availableCategories.stream()
                .anyMatch(category -> category.getName().equalsIgnoreCase(query));
        if (!categoryExists) {
            addSuggestion("Create category \"" + query + "\"", () -> addCategoryName(query));
            hint.setText("\"" + query + "\" doesn't exist yet; it will be created when you save.");
        } else {
            hint.setText("Choose the existing category or press Enter to add it.");
        }
        if (categoryField.isFocused() && categoryField.getScene() != null) {
            showSuggestions();
        }
    }

    private void addSuggestion(String text, Runnable action) {
        try {
            FXMLLoader loader = new FXMLLoader(Objects.requireNonNull(
                    getClass().getResource("/org/example/sriptor/views/categorySuggestion.fxml")));
            MenuItem suggestion = loader.load();
            loader.<categorySuggestionController>getController().setData(text, action);
            suggestions.getItems().add(suggestion);
        } catch (IOException e) {
            logger.error("Failed to load category suggestion view", e);
            throw new IllegalStateException("Category suggestions could not be displayed", e);
        }
    }
}
