package org.example.sriptor.controllers;

import javafx.fxml.FXMLLoader;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.stage.Modality;
import javafx.stage.Window;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.Objects;
import java.util.Optional;

final class AppDialogService {
    private static final Logger logger = LoggerFactory.getLogger(AppDialogService.class);

    private AppDialogService() {
    }

    static void showMessage(Window owner, String title, String heading, String message, Kind kind) {
        show(owner, title, heading, message, kind, "Got it", false, null, null)
                .dialog().showAndWait();
    }

    static boolean confirm(Window owner, String title, String heading, String message,
                           String confirmText, Kind kind) {
        DialogView view = show(owner, title, heading, message, kind,
                confirmText, true, null, null);
        ButtonType confirmButton = view.dialog().getDialogPane().getButtonTypes().get(0);
        return view.dialog().showAndWait().filter(confirmButton::equals).isPresent();
    }

    static Optional<String> prompt(Window owner, String title, String heading, String message,
                                   String prompt, String initialValue, String confirmText) {
        DialogView view = show(owner, title, heading, message, Kind.INFO,
                confirmText, true, prompt, initialValue);
        ButtonType confirmButton = view.dialog().getDialogPane().getButtonTypes().get(0);
        return view.dialog().showAndWait()
                .filter(confirmButton::equals)
                .map(button -> view.controller().getInputValue());
    }

    private static DialogView show(Window owner, String title, String heading, String message,
                                   Kind kind, String confirmText, boolean includeCancel,
                                   String inputPrompt, String initialValue) {
        FXMLLoader loader = new FXMLLoader(Objects.requireNonNull(
                AppDialogService.class.getResource("/org/example/sriptor/views/messageDialog.fxml")));
        try {
            loader.load();
        } catch (IOException e) {
            logger.error("Failed to load the application dialog view", e);
            throw new IllegalStateException("The dialog could not be displayed", e);
        }

        messageDialogController controller = loader.getController();
        controller.setMessage(heading, message, kind, initialValue);

        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle(title);
        if (owner != null) {
            dialog.initOwner(owner);
            dialog.initModality(Modality.WINDOW_MODAL);
        }
        dialog.getDialogPane().getStyleClass().add("app-dialog-pane");
        dialog.getDialogPane().getStylesheets().add(Objects.requireNonNull(
                AppDialogService.class.getResource("/org/example/sriptor/views/dialogs.css")).toExternalForm());
        ButtonType confirmButton = new ButtonType(confirmText, ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().add(confirmButton);
        if (includeCancel) {
            dialog.getDialogPane().getButtonTypes().add(ButtonType.CANCEL);
        }
        dialog.getDialogPane().setContent(loader.getRoot());
        dialog.getDialogPane().setPrefWidth(440);
        dialog.getDialogPane().lookupButton(confirmButton).getStyleClass().add("app-dialog-primary");
        if (includeCancel) {
            dialog.getDialogPane().lookupButton(ButtonType.CANCEL)
                    .getStyleClass().add("app-dialog-secondary");
        }
        controller.setPrompt(inputPrompt);
        return new DialogView(dialog, controller);
    }

    private record DialogView(Dialog<ButtonType> dialog, messageDialogController controller) {
    }

    enum Kind {
        INFO,
        ERROR,
        CONFIRMATION
    }
}
