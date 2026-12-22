package org.example.sriptor.controllers;

import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.AnchorPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import org.example.sriptor.api.ApiClient;
import org.example.sriptor.models.user;
import org.example.sriptor.ui.ReAuthModal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;

public class mainWindowController {
    private static final Logger logger = LoggerFactory.getLogger(mainWindowController.class);

    @FXML private AnchorPane centerPanel;
    @FXML private VBox navbar;
    @FXML private HBox dashboardNavItem;
    @FXML private HBox inventoryNavItem;
    @FXML private HBox usersNavItem;
    @FXML private HBox shopNavItem;
    @FXML private Label offlineIndicator;

    private AnchorPane dashboardView;
    private AnchorPane inventoryView;
    private AnchorPane usersView;
    private AnchorPane shopView;
    private user authenticatedUser;

    public void setAuthenticatedUser(user authenticatedUser) {
        this.authenticatedUser = authenticatedUser;
    }

    public void initialize(){
        offlineIndicator.setVisible(false);
        offlineIndicator.setManaged(false);
        ApiClient api = ApiClient.getInstance();
        api.setOnSessionExpired(() -> {
            if (centerPanel != null && centerPanel.getScene() != null) {
                ReAuthModal.show(centerPanel.getScene().getWindow());
            }
        });
        api.setOnNetworkError(message -> {
            offlineIndicator.setText(message == null ? "Online — sync ready" : "Offline — work continues locally");
            boolean offline = message != null;
            offlineIndicator.setVisible(offline);
            offlineIndicator.setManaged(offline);
        });
        try {
            configureNavigationSelection();
            usersNavItem.setManaged(isAdmin());
            usersNavItem.setVisible(isAdmin());
            logger.debug("Loading dashboard into the main window");
            FXMLLoader loader = new FXMLLoader(Objects.requireNonNull(
                    getClass().getResource("/org/example/sriptor/views/dashboard.fxml")));
            loader.setControllerFactory(type -> {
                try {
                    Object controller = type.getDeclaredConstructor().newInstance();
                    if (controller instanceof dashboardController dashboardPageController) {
                        dashboardPageController.setManagerMode(isManager());
                    }
                    return controller;
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException("Unable to create the dashboard controller", e);
                }
            });
            dashboardView = loader.load();
            displayDashboard();
            logger.info("Main window initialized");

        } catch (Exception e) {
            logger.error("Failed to initialize the main window", e);
            throw new RuntimeException(e);
        }
    }

    private void configureNavigationSelection() {
        dashboardNavItem.getStyleClass().add("active");
        for (Node item : navbar.getChildren()) {
            if (!item.getStyleClass().contains("navbar-item")) {
                continue;
            }
            item.setOnMouseClicked(event -> navigate(item));
        }
    }

    private void navigate(Node selectedItem) {
        for (Node navItem : navbar.getChildren()) {
            if (navItem.getStyleClass().contains("navbar-item")) {
                navItem.getStyleClass().remove("active");
            }
        }
        selectedItem.getStyleClass().add("active");

        if (selectedItem == dashboardNavItem) {
            displayDashboard();
        } else if (selectedItem == inventoryNavItem) {
            try {
                displayInventory();
            } catch (Exception e) {
                logger.error("Failed to load inventory view", e);
                throw new RuntimeException(e);
            }
        } else if (selectedItem == usersNavItem && isAdmin()) {
            try {
                displayUsers();
            } catch (Exception e) {
                logger.error("Failed to load users view", e);
                throw new RuntimeException(e);
            }
        } else if (selectedItem == shopNavItem) {
            try {
                displayShops();
            } catch (Exception e) {
                logger.error("Failed to load shops view", e);
                throw new RuntimeException(e);
            }
        } else {
            centerPanel.getChildren().clear();
        }
    }

    private void displayShops() throws java.io.IOException {
        if (shopView == null) {
            FXMLLoader loader = new FXMLLoader(Objects.requireNonNull(
                    getClass().getResource("/org/example/sriptor/views/shop.fxml")));
            loader.setControllerFactory(type -> {
                try {
                    Object controller = type.getDeclaredConstructor().newInstance();
                    if (controller instanceof shopController shopPageController) {
                        // Supply session state before FXMLLoader invokes the controller's initialize method.
                        shopPageController.setAuthenticatedUser(authenticatedUser);
                    }
                    return controller;
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException("Unable to create the shop controller", e);
                }
            });
            shopView = loader.load();
        }
        AnchorPane.setTopAnchor(shopView, 0.0);
        AnchorPane.setRightAnchor(shopView, 0.0);
        AnchorPane.setBottomAnchor(shopView, 0.0);
        AnchorPane.setLeftAnchor(shopView, 0.0);
        centerPanel.getChildren().setAll(shopView);
    }

    private void displayDashboard() {
        AnchorPane.setTopAnchor(dashboardView, 0.0);
        AnchorPane.setRightAnchor(dashboardView, 0.0);
        AnchorPane.setBottomAnchor(dashboardView, 0.0);
        AnchorPane.setLeftAnchor(dashboardView, 0.0);
        centerPanel.getChildren().setAll(dashboardView);
    }

    private void displayInventory() throws java.io.IOException {
        if (inventoryView == null) {
            FXMLLoader loader = new FXMLLoader(Objects.requireNonNull(
                    getClass().getResource("/org/example/sriptor/views/inventory.fxml")));
            loader.setControllerFactory(type -> {
                try {
                    Object controller = type.getDeclaredConstructor().newInstance();
                    if (controller instanceof inventoryController inventoryPageController) {
                        inventoryPageController.setAuthenticatedUser(authenticatedUser);
                    }
                    return controller;
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException("Unable to create the inventory controller", e);
                }
            });
            inventoryView = loader.load();
        }
        AnchorPane.setTopAnchor(inventoryView, 0.0);
        AnchorPane.setRightAnchor(inventoryView, 0.0);
        AnchorPane.setBottomAnchor(inventoryView, 0.0);
        AnchorPane.setLeftAnchor(inventoryView, 0.0);
        centerPanel.getChildren().setAll(inventoryView);
    }

    private void displayUsers() throws java.io.IOException {
        if (usersView == null) {
            FXMLLoader loader = new FXMLLoader(Objects.requireNonNull(
                    getClass().getResource("/org/example/sriptor/views/users.fxml")));
            loader.setControllerFactory(type -> {
                try {
                    Object controller = type.getDeclaredConstructor().newInstance();
                    if (controller instanceof usersController usersPageController) {
                        usersPageController.setAuthenticatedUser(authenticatedUser);
                    }
                    return controller;
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException("Unable to create the users page controller", e);
                }
            });
            usersView = loader.load();
        }
        AnchorPane.setTopAnchor(usersView, 0.0);
        AnchorPane.setRightAnchor(usersView, 0.0);
        AnchorPane.setBottomAnchor(usersView, 0.0);
        AnchorPane.setLeftAnchor(usersView, 0.0);
        centerPanel.getChildren().setAll(usersView);
    }

    private boolean isAdmin() {
        return authenticatedUser != null
                && authenticatedUser.getRole().equals(user.Role.ADMIN.name());
    }

    private boolean isManager() {
        return authenticatedUser != null
                && authenticatedUser.getRole().equals(user.Role.MANAGER.name());
    }
}
