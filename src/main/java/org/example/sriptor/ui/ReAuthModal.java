package org.example.sriptor.ui;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Window;
import org.example.sriptor.api.ApiClient;
import org.example.sriptor.services.AuthSession;

import java.util.Objects;

public final class ReAuthModal {
    private static volatile boolean open;

    private ReAuthModal() {}

    public static void show(Window owner) {
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> show(owner));
            return;
        }
        if (open) return;
        open = true;

        AuthSession session = AuthSession.getInstance();
        AuthSession.UserInfo user = session.getCurrentUser();
        String email = session.getLastSignedInEmail();
        if (email.isBlank() && user != null) email = user.email() == null ? "" : user.email();

        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Session expired");
        dialog.initOwner(owner);
        dialog.initModality(Modality.WINDOW_MODAL);
        dialog.setResizable(false);

        Label heading = new Label("Sign in again");
        heading.getStyleClass().add("dialog-heading");
        Label message = new Label("Your 24-hour session expired. Your current screen and cart will stay open.");
        message.getStyleClass().add("dialog-message");
        message.setWrapText(true);

        TextField emailField = new TextField(email);
        emailField.setEditable(false);
        emailField.setPromptText("Email");
        PasswordField password = new PasswordField();
        password.setPromptText("Password");
        Label error = new Label();
        error.setStyle("-fx-text-fill: #C3453D; -fx-font-size: 12px;");

        VBox content = new VBox(10, heading, message, emailField, password, error);
        content.setPadding(new Insets(8, 4, 8, 4));
        content.setPrefWidth(390);

        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().getStylesheets().add(Objects.requireNonNull(
                ReAuthModal.class.getResource("/org/example/sriptor/views/dialogs.css")).toExternalForm());
        dialog.getDialogPane().getStyleClass().add("app-dialog-pane");

        ButtonType signIn = new ButtonType("Continue", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(signIn, ButtonType.CANCEL);
        Button signInButton = (Button) dialog.getDialogPane().lookupButton(signIn);
        signInButton.getStyleClass().add("app-dialog-primary");

        signInButton.addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            if (password.getText().isBlank()) {
                error.setText("Enter your password.");
                event.consume();
                return;
            }
            signInButton.setDisable(true);
            signInButton.setText("Signing in...");
            error.setText("");
            ApiClient.getInstance().reauthenticate(emailField.getText().trim(), password.getText())
                    .thenAccept(response -> Platform.runLater(() -> handleResult(dialog, response.statusCode(),
                            response.body(), signInButton, password, error, signIn)))
                    .exceptionally(failure -> {
                        Platform.runLater(() -> {
                            signInButton.setDisable(false);
                            signInButton.setText("Continue");
                            error.setText("No internet connection. The current screen will stay open.");
                        });
                        return null;
                    });
            event.consume();
        });

        dialog.setOnHidden(event -> open = false);
        password.requestFocus();
        dialog.show();
    }

    private static void handleResult(Dialog<ButtonType> dialog, int status, String body,
                                     Button signInButton, PasswordField password, Label error,
                                     ButtonType signIn) {
        if (status >= 200 && status < 300) {
            ApiClient.storeLoginResult(body);
            dialog.setResult(signIn);
            dialog.close();
            password.clear();
            return;
        }
        signInButton.setDisable(false);
        signInButton.setText("Continue");
        password.clear();
        if (status == 401) {
            error.setText("The password was not accepted. Try again.");
        } else {
            error.setText("Sign-in could not be completed. Try again.");
        }
    }
}
