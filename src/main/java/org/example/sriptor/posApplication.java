package org.example.sriptor;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;
import org.example.sriptor.controllers.mainWindowController;
import org.example.sriptor.models.user;
import org.example.sriptor.services.AuthSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.Objects;
import java.util.UUID;

public class posApplication extends Application {
    private static final Logger logger = LoggerFactory.getLogger(posApplication.class);

    @Override
    public void start(Stage stage) throws IOException {
        AuthSession session = AuthSession.getInstance();
        if (session.isAuthenticated()) {
            showMainWindow(stage);
        } else {
            showLogin(stage);
        }
    }

    private void showLogin(Stage stage) throws IOException {
        logger.debug("Loading the login screen");
        FXMLLoader loader = new FXMLLoader(posApplication.class.getResource("/org/example/sriptor/views/Login.fxml"));
        Parent root = loader.load();
        Scene scene = new Scene(root);
        configureStage(stage, scene, "/org/example/sriptor/views/Login.css");
        stage.show();
    }

    private void showMainWindow(Stage stage) throws IOException {
        FXMLLoader loader = new FXMLLoader(posApplication.class.getResource("/org/example/sriptor/views/mainWindow.fxml"));
        loader.setControllerFactory(type -> {
            try {
                Object controller = type.getDeclaredConstructor().newInstance();
                if (controller instanceof mainWindowController mainController) {
                    mainController.setAuthenticatedUser(createRuntimeUser());
                }
                return controller;
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Unable to create the main window controller", e);
            }
        });
        Parent root = loader.load();
        Scene scene = new Scene(root);
        configureStage(stage, scene, "/org/example/sriptor/views/mainWindow.css");
        stage.show();
    }

    private user createRuntimeUser() {
        AuthSession.UserInfo info = AuthSession.getInstance().getCurrentUser();
        UUID id = null;
        if (info != null && info.id() != null) {
            try { id = UUID.fromString(info.id()); } catch (IllegalArgumentException ignored) {}
        }
        String[] names = info == null || info.fullName() == null
                ? new String[]{"", ""}
                : info.fullName().trim().split("\\s+", 2);
        user runtime = new user(id, names[0], names.length > 1 ? names[1] : "",
                info == null ? null : info.email(), null, user.Role.CASHIER, null);
        runtime.setIsActive(true);
        return runtime;
    }

    private void configureStage(Stage stage, Scene scene, String cssPath) {
        String iconPath = "/org/example/sriptor/assets/Cartmaster.png";
        scene.getStylesheets().clear();
        scene.getStylesheets().add(Objects.requireNonNull(getClass().getResource(cssPath)).toExternalForm());
        stage.getIcons().add(new Image(Objects.requireNonNull(getClass().getResourceAsStream(iconPath))));
        stage.setTitle("CartMaster");
        stage.setScene(scene);
        stage.setMinWidth(800);
        stage.setMinHeight(600);
        stage.setMaximized(true);
    }
}