package org.example.sriptor.controllers;

import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseEvent;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import org.example.sriptor.services.AuthService;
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


    @FXML private Text errorlabel;

    public loginController() throws SQLException {
    }


    public enum LoginStatus{
        AUTHENTIC(0),
        INAUTHENTIC(1),
        ACCOUNT_DOESNT_EXIST(2),
        FAILURE(3);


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
    }

    public void onSubmit(ActionEvent event) throws SQLException {
        String username = loginUsername.getText();
        String password = loginPassword.getText();
        AuthService authService = new AuthService();
        LoginStatus status = authService.loginValidation(username, password);
        switch (status){
            case AUTHENTIC -> {
                logger.info("Authenticated user; opening the main application window");
                Stage stage = (Stage) ((Node) event.getSource()).getScene().getWindow();
                try {
                    mainWindowSetpage(stage, authService.getAuthenticatedUser());
                } catch (Exception e){
                    logger.error("Failed to open the main application window", e);
                }
            }
            case ACCOUNT_DOESNT_EXIST, INAUTHENTIC -> {
                logger.warn("User authentication failed");
                errorlabel.setText("Invalid username or password, try again.");
                loginPassword.clear();
                loginUsername.clear();
            }
            case FAILURE -> {
                logger.error("Authentication service reported a failure");
                errorlabel.setText("An Error occurred, try again later.");
            }


        }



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
