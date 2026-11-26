package org.example.sriptor.controllers;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import org.example.sriptor.models.user;
import org.example.sriptor.services.UserManagementService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public class usersController {
    private static final Logger logger = LoggerFactory.getLogger(usersController.class);
    private static final String ALL_ROLES = "All roles";
    private static final String ANY_STATUS = "Any status";

    private final UserManagementService userManagementService = new UserManagementService();
    private final ObservableList<user> users = FXCollections.observableArrayList();
    private user authenticatedUser;

    @FXML private TextField searchField;
    @FXML private ComboBox<String> roleFilter;
    @FXML private ComboBox<String> statusFilter;
    @FXML private FlowPane userCards;
    @FXML private VBox emptyState;
    @FXML private Label emptyTitle;
    @FXML private Label emptyMessage;
    @FXML private Label totalUsersValue;
    @FXML private Label activeUsersValue;
    @FXML private Label adminUsersValue;
    @FXML private Label managerUsersValue;
    @FXML private Label cashierUsersValue;
    @FXML private javafx.scene.control.ScrollPane cardsScroll;

    public void setAuthenticatedUser(user authenticatedUser) {
        this.authenticatedUser = authenticatedUser;
    }

    @FXML
    public void initialize() {
        if (authenticatedUser == null
                || !authenticatedUser.getRole().equals(user.Role.ADMIN.name())) {
            showError("Only an Admin can manage users.");
            return;
        }

        roleFilter.setItems(FXCollections.observableArrayList(
                ALL_ROLES, user.Role.ADMIN.toString(), user.Role.MANAGER.toString(),
                user.Role.CASHIER.toString()));
        roleFilter.setValue(ALL_ROLES);
        statusFilter.setItems(FXCollections.observableArrayList(ANY_STATUS, "Active", "Inactive"));
        statusFilter.setValue(ANY_STATUS);
        searchField.textProperty().addListener((observable, oldValue, newValue) -> renderUsers());
        roleFilter.valueProperty().addListener((observable, oldValue, newValue) -> renderUsers());
        statusFilter.valueProperty().addListener((observable, oldValue, newValue) -> renderUsers());
        cardsScroll.viewportBoundsProperty().addListener((observable, oldValue, bounds) ->
                userCards.setPrefWidth(bounds.getWidth()));
        refreshUsers();
    }

    @FXML
    private void showInviteNotice() {
        AppDialogService.showMessage(userCards.getScene().getWindow(), "Invite user",
                "Email invitations are not connected yet",
                "This first pass supports editing existing users. Invitation delivery will be added with the email integration.",
                AppDialogService.Kind.INFO);
    }

    private void refreshUsers() {
        try {
            users.setAll(userManagementService.getUsers());
            updateSummary();
            renderUsers();
        } catch (SQLException e) {
            logger.error("Failed to load users", e);
            showError("Users could not be loaded. Check the database connection and try again.");
        }
    }

    private void updateSummary() {
        totalUsersValue.setText(Integer.toString(users.size()));
        activeUsersValue.setText(Long.toString(users.stream()
                .filter(account -> Boolean.TRUE.equals(account.getIsActive())).count()));
        adminUsersValue.setText(Long.toString(users.stream()
                .filter(account -> account.getRole().equals(user.Role.ADMIN.name())).count()));
        managerUsersValue.setText(Long.toString(users.stream()
                .filter(account -> account.getRole().equals(user.Role.MANAGER.name())).count()));
        cashierUsersValue.setText(Long.toString(users.stream()
                .filter(account -> account.getRole().equals(user.Role.CASHIER.name())).count()));
    }

    private void renderUsers() {
        if (userCards == null) {
            return;
        }
        String query = searchField.getText() == null
                ? "" : searchField.getText().trim().toLowerCase(Locale.ROOT);
        String selectedRole = roleFilter.getValue();
        String selectedStatus = statusFilter.getValue();
        List<user> filteredUsers = users.stream()
                .filter(account -> query.isEmpty()
                        || fullName(account).toLowerCase(Locale.ROOT).contains(query)
                        || account.getEmail().toLowerCase(Locale.ROOT).contains(query)
                        || roleLabel(account).toLowerCase(Locale.ROOT).contains(query))
                .filter(account -> ALL_ROLES.equals(selectedRole)
                        || roleLabel(account).equals(selectedRole))
                .filter(account -> ANY_STATUS.equals(selectedStatus)
                        || ("Active".equals(selectedStatus) && Boolean.TRUE.equals(account.getIsActive()))
                        || ("Inactive".equals(selectedStatus) && !Boolean.TRUE.equals(account.getIsActive())))
                .toList();

        List<Node> cards = new java.util.ArrayList<>();
        try {
            for (user account : filteredUsers) {
                cards.add(createUserCard(account));
            }
        } catch (java.io.IOException e) {
            logger.error("Failed to load the user card view", e);
            showError("The user cards could not be displayed.");
            return;
        }
        userCards.getChildren().setAll(cards);
        boolean noUsers = users.isEmpty();
        boolean noMatches = !noUsers && filteredUsers.isEmpty();
        emptyState.setVisible(noUsers || noMatches);
        emptyState.setManaged(noUsers || noMatches);
        emptyTitle.setText(noUsers ? "No team members yet" : "No users found");
        emptyMessage.setText(noUsers
                ? "Team accounts will appear here after they are added."
                : "Try changing your search or filters.");
    }

    private VBox createUserCard(user account) throws java.io.IOException {
        FXMLLoader loader = new FXMLLoader(Objects.requireNonNull(
                getClass().getResource("/org/example/sriptor/views/userCard.fxml")));
        VBox card = loader.load();
        userCardController controller = loader.getController();
        controller.setUser(account, formatLastSignedIn(account.getLastSignedIn()),
                () -> showUserSettings(account));
        return card;
    }

    private void showUserSettings(user account) {
        FXMLLoader loader = new FXMLLoader(Objects.requireNonNull(
                getClass().getResource("/org/example/sriptor/views/userSettings.fxml")));
        HBox settings;
        try {
            settings = loader.load();
        } catch (java.io.IOException e) {
            logger.error("Failed to load user settings", e);
            showError("User settings could not be displayed.");
            return;
        }

        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("User settings");
        dialog.setHeaderText(fullName(account));
        dialog.initOwner(userCards.getScene().getWindow());
        dialog.initModality(Modality.WINDOW_MODAL);
        dialog.getDialogPane().getStyleClass().add("user-settings-dialog");
        String stylesheet = Objects.requireNonNull(
                getClass().getResource("/org/example/sriptor/views/users.css")).toExternalForm();
        dialog.getDialogPane().getStylesheets().add(stylesheet);
        ButtonType saveButton = new ButtonType("Save changes", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(saveButton, ButtonType.CANCEL);
        dialog.getDialogPane().setContent(settings);
        dialog.getDialogPane().setPrefSize(760, 500);
        userSettingsController controller = loader.getController();
        controller.setUser(account, userCards.getScene().getWindow(), this::refreshUsers);
        dialog.getDialogPane().lookupButton(saveButton).addEventFilter(
                javafx.event.ActionEvent.ACTION, event -> {
                    try {
                        controller.saveChanges();
                    } catch (IllegalArgumentException e) {
                        event.consume();
                        showError(e.getMessage());
                    } catch (SQLException e) {
                        event.consume();
                        logger.error("Failed to update user {}", account.getUserId(), e);
                        showError("User details could not be saved. Check the database connection and try again.");
                    }
                });
        dialog.showAndWait();
        refreshUsers();
    }

    private String formatLastSignedIn(String value) {
        if (value == null || value.isBlank()) {
            return "Never signed in";
        }
        try {
            LocalDateTime dateTime = LocalDateTime.parse(value,
                            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                    .atOffset(ZoneOffset.UTC)
                    .atZoneSameInstant(java.time.ZoneId.systemDefault())
                    .toLocalDateTime();
            LocalDate today = LocalDate.now();
            String time = dateTime.format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()));
            if (dateTime.toLocalDate().equals(today)) {
                return "Today, " + time;
            }
            if (dateTime.toLocalDate().equals(today.minusDays(1))) {
                return "Yesterday, " + time;
            }
            return dateTime.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault()));
        } catch (DateTimeParseException e) {
            logger.warn("Unrecognized last sign-in timestamp: {}", value);
            return value;
        }
    }

    private String fullName(user account) {
        return account.getFirstName() + " " + account.getLastName();
    }

    private String roleLabel(user account) {
        return user.Role.valueOf(account.getRole()).toString();
    }

    private void showError(String message) {
        javafx.stage.Window owner = userCards != null && userCards.getScene() != null
                ? userCards.getScene().getWindow() : null;
        AppDialogService.showMessage(owner, "Users",
                "Unable to complete this action", message, AppDialogService.Kind.ERROR);
    }
}
