package org.example.sriptor.controllers;

import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseEvent;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import org.example.sriptor.api.ApiClient;
import org.example.sriptor.services.AuthService;
import org.example.sriptor.services.AuthSession;
import org.example.sriptor.models.user;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.sql.SQLException;
import java.util.Objects;

//Controls verification at the front end level. Takes input from form the form and stores it in variables for later use for confirmation
public class loginController {
    private static final Logger logger = LoggerFactory.getLogger(loginController.class);

    @FXML private TextField loginUsername;// an instance of a textfield is acknowledged
    @FXML private PasswordField loginPassword;//an instance of a textfield is acknowledged
    @FXML private Button loginSubmit;

    @FXML private Text errorlabel;

    public loginController() throws SQLException {
    }


    public enum LoginStatus{
        AUTHENTIC(0),
        INAUTHENTIC(1),
        ACCOUNT_DOESNT_EXIST(2),
        FAILURE(3),
        NETWORK_ERROR(4),
        OFFLINE_AUTHENTIC(5);


        private final int code;
        LoginStatus(int code){
            this.code = code;
        }

        public int getCode() {
            return code;
        }
    }



    public void initialize(){
        errorlabel.setText("");
        loginUsername.setText(AuthSession.getInstance().getLastSignedInEmail());
        if (loginUsername.getText().isBlank()) loginUsername.requestFocus();
        else loginPassword.requestFocus();
        ApiClient.getInstance().isServiceHealthy().thenAccept(healthy -> {
            if (!healthy) {
                logger.warn("Gateway health check did not report sikazilla-core as UP");
                return;
            }
            Platform.runLater(() -> {
                if (loginUsername.getScene() == null) return;
                Stage stage = (Stage) loginUsername.getScene().getWindow();
                AppDialogService.showMessage(stage, "Database Status", "Database is up and running",
                        "The sikazilla-core service is healthy and ready to use.",
                        AppDialogService.Kind.CONFIRMATION);
            });
        });
    }

    public void onSubmit(ActionEvent event) {
        String username = loginUsername.getText() == null ? "" : loginUsername.getText().trim();
        String password = loginPassword.getText() == null ? "" : loginPassword.getText();
        errorlabel.setText("");
        if (username.isBlank() || password.isBlank()) {
            errorlabel.setText("Enter your email and password.");
            return;
        }
        AuthSession.getInstance().setLastSignedInEmail(username);
        loginSubmit.setDisable(true);
        loginSubmit.setText("Signing in...");

        try {
            AuthService authService = new AuthService();
            authService.login(username, password).thenAccept(status -> Platform.runLater(() -> {
                loginSubmit.setDisable(false);
                loginSubmit.setText("Sign In");
                switch (status) {
                    case AUTHENTIC -> {
                        loginPassword.clear();
                        Stage stage = (Stage) ((Node) event.getSource()).getScene().getWindow();
                        AppDialogService.showMessage(stage, "Connection Status", "Internet connected",
                                "CartMaster is online and you have been signed in.", AppDialogService.Kind.CONFIRMATION);
                        try {
                            mainWindowSetpage(stage, authService.getAuthenticatedUser() != null
                                    ? authService.getAuthenticatedUser() : runtimeAuthenticatedUser(username));
                        } catch (Exception e) {
                            logger.error("Failed to open the main application window", e);
                            errorlabel.setText("Signed in, but the main window could not open.");
                        }
                    }
                    case OFFLINE_AUTHENTIC -> {
                        loginPassword.clear();
                        Stage stage = (Stage) ((Node) event.getSource()).getScene().getWindow();
                        try {
                            mainWindowSetpage(stage, authService.getAuthenticatedUser());
                        } catch (Exception e) {
                            logger.error("Failed to open the offline main application window", e);
                            errorlabel.setText("Offline mode could not open the main window.");
                        }
                    }
                    case INAUTHENTIC, ACCOUNT_DOESNT_EXIST -> {
                        loginPassword.clear();
                        errorlabel.setText("Invalid email or password. Try again.");
                    }
                    case NETWORK_ERROR ->
                        errorlabel.setText("No internet connection and no saved local account. Try again later.");
                    case FAILURE ->
                        errorlabel.setText("Sign-in could not be completed. Try again later.");
                }
            }));
        } catch (SQLException e) {
            loginSubmit.setDisable(false);
            loginSubmit.setText("Sign In");
            errorlabel.setText("Local login is unavailable. Try again later.");
        }
    }

    private user runtimeAuthenticatedUser(String email) {
        AuthSession.UserInfo info = AuthSession.getInstance().getCurrentUser();
        if (info == null) info = new AuthSession.UserInfo(null, null, email);
        java.util.UUID id = null;
        if (info.id() != null) {
            try { id = java.util.UUID.fromString(info.id()); } catch (IllegalArgumentException ignored) {}
        }
        String first = "";
        String last = "";
        if (info.fullName() != null && !info.fullName().isBlank()) {
            String[] names = info.fullName().trim().split("\\s+", 2);
            first = names[0];
            if (names.length > 1) last = names[1];
        }
        user runtime = new user(id, first, last, info.email() == null ? email : info.email(), null,
                user.Role.CASHIER, null);
        runtime.setIsActive(true);
        return runtime;
    }


    //Event that takes us to signup page
    @FXML public void toSignUpPage(MouseEvent event) {
        Stage stage = (Stage) ((Node) event.getSource()).getScene().getWindow();
        try{
            signupSetpage(stage);
        } catch (Exception e){
            logger.error("Failed to navigate to the signup screen", e);
        }
    }

    public void signupSetpage(Stage stage) throws IOException{
            Parent root = FXMLLoader.load(Objects.requireNonNull(getClass().getResource("/org/example/sriptor/views/signup.fxml")));
            String iconPath = "/org/example/sriptor/assets/Cartmasterpng";
            String cssStyle = Objects.requireNonNull(getClass().getResource("/org/example/sriptor/views/signup.css")).toExternalForm();
            //stage.getIcons().add(new Image(Objects.requireNonNull(getClass().getResourceAsStream(iconPath))));
            root.getStylesheets().clear();
            root.getStylesheets().add(cssStyle);
            stage.setTitle("CartMaster");
            stage.getScene().setRoot(root);
            stage.setMaximized(true);//Sets the window to maximized on default
            stage.show();
            root.requestFocus();
            stage.setOnCloseRequest( event -> {event.consume(); logout(stage);});

    }
    public void mainWindowSetpage(Stage stage, user authenticatedUser) throws IOException{
        FXMLLoader loader = new FXMLLoader(Objects.requireNonNull(
                getClass().getResource("/org/example/sriptor/views/mainWindow.fxml")));
        loader.setControllerFactory(type -> {
            try {
                Object controller = type.getDeclaredConstructor().newInstance();
                if (controller instanceof mainWindowController mainController) {
                    mainController.setAuthenticatedUser(authenticatedUser);
                }
                return controller;
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Unable to create the main window controller", e);
            }
        });
        Parent root = loader.load();
        Scene previousScene = stage.getScene();
        double sceneWidth = previousScene != null && previousScene.getWidth() > 0
                ? previousScene.getWidth() : 1366;
        double sceneHeight = previousScene != null && previousScene.getHeight() > 0
                ? previousScene.getHeight() : 768;
        Scene mainScene = new Scene(root, sceneWidth, sceneHeight);
        stage.setScene(mainScene);
        stage.setMaximized(true);//Sets the window to maximized on default
        stage.show();
        Platform.runLater(() -> layoutSceneAfterTransition(stage, mainScene));
        stage.setOnCloseRequest( event -> {event.consume(); logout(stage);});
    }

    private void layoutSceneAfterTransition(Stage stage, Scene scene) {
        if (!stage.isShowing() || stage.getScene() != scene) {
            return;
        }
        scene.getRoot().applyCss();
        scene.getRoot().requestLayout();
        scene.getRoot().layout();
    }

    //Closes our application
    public void logout(Stage stage){
        logger.debug("Displaying application close confirmation");
        if (AppDialogService.confirm(stage, "Closing Cart Master",
                "You are about to log out", "Do you want to save?",
                "Log out", AppDialogService.Kind.CONFIRMATION)) {
            try {
                new AuthService().logout().exceptionally(failure -> null);
            } catch (SQLException ignored) {
                AuthSession.getInstance().clearSession();
            }
            stage.setOnCloseRequest(null);
            stage.close();
        } else {
            Scene scene = stage.getScene();
            if (scene != null) {
                Platform.runLater(() -> layoutSceneAfterTransition(stage, scene));
            }
        }
    }


}