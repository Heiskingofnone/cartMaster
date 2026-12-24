package org.example.sriptor.controllers;

import javafx.collections.FXCollections;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.event.Event;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import org.example.sriptor.api.ApiClient;
import org.example.sriptor.models.organizations;
import org.example.sriptor.models.stores;
import org.example.sriptor.models.user;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.Objects;
import java.util.regex.Pattern;


public class SignupController {
    private static final Logger logger = LoggerFactory.getLogger(SignupController.class);
    //Slides
    @FXML private VBox accountCreationSlide ;
    @FXML private VBox enterpriseDetailsSlide;
    @FXML private VBox shopCreationSlide;
    @FXML private VBox verifyPhoneNumberSlide;

    //First stack
    @FXML private TextField firstNameField;
    @FXML private TextField lastNameField;
    @FXML private TextField emailField;
    @FXML private PasswordField passwordField;
    @FXML private PasswordField confirmPasswordField;
    //@FXML private ComboBox<user.Role> roleComboBox;

    //Second Stack
    @FXML private TextField companyNameField;
    @FXML private TextField countryField;
    @FXML public ComboBox<organizations.Industry> industryCombobox;

    //Third Stack
    @FXML private TextField cityField;
    @FXML private TextField shopNameField;
    @FXML private ComboBox<stores.Currency> currencyComboBox;


    //Forth slide
    @FXML private TextField phoneNumberField;
    @FXML private ComboBox<user.CountryCodes> countryCodesComboBox;





    //Buttons
    @FXML private Button verifyPhoneNumberNextButton;
    @FXML private Button shopCreationNextButton;
    @FXML private Button accountCreateButton;
    @FXML private Button enterpriseDetailsNextButton;

    //Illustrations
    @FXML private Region signupIllustration;
    @FXML private Region signupIllustration2;
    @FXML private Region signupIllustration3;
    @FXML private Region signupIllustration4;

    //Error labels
    @FXML private Text errorlabel;
    @FXML public Label errorLabel1;
    @FXML public Label errorLabel2;
    @FXML public Label errorLabel3;
    @FXML public Label errorLabel4;

    public SignupController() {
    }


    public enum SignupStatus{//for success states for signing up
        SUCCESS (0),
        ALREADY_EXISTS (1),
        FAILURE(2);

     private final int code;
        SignupStatus(int code) {
            this.code = code;
        }
        public int getCode(){
            return code;
        }
    }




    public void initialize(){
        countryCodesComboBox.setItems(FXCollections.observableArrayList(user.CountryCodes.values()));
        countryCodesComboBox.setValue(user.CountryCodes.GHANA);
        industryCombobox.setItems(FXCollections.observableArrayList(organizations.Industry.values()));
        industryCombobox.setValue(organizations.Industry.RETAIL);
        currencyComboBox.setItems(FXCollections.observableArrayList(stores.Currency.values()));
        currencyComboBox.setValue(stores.Currency.GHS);

        errorlabel.setText("");

        //disabled buttons
        accountCreateButton.setDisable(true);
        enterpriseDetailsNextButton.setDisable(true);
        shopCreationNextButton.setDisable(true);
        verifyPhoneNumberNextButton.setDisable(true);


        //disabled slides
        enterpriseDetailsSlide.setVisible(false);
        shopCreationSlide.setVisible(false);
        verifyPhoneNumberSlide.setVisible(false);

        //disabled Illustrations
        signupIllustration2.setVisible(false);
        signupIllustration3.setVisible(false);
        signupIllustration4.setVisible(false);

        //Listeners
        firstNameField.textProperty().addListener((observable, oldValue, newValue) -> {
            ensureAllInput();
            enableAccountCreateButton();
        });
        lastNameField.textProperty().addListener((observable, oldValue, newValue) -> {
            ensureAllInput();
            enableAccountCreateButton();
        });
        emailField.textProperty().addListener((observable, oldValue, newValue) -> {
            ensureAllInput();
            validateEmail(emailField.getText());
            enableAccountCreateButton();
        });
        passwordField.textProperty().addListener((observable, oldValue, newValue) -> {
            passwordStrength(passwordField.getText());
            enableAccountCreateButton();
        });
        confirmPasswordField.textProperty().addListener((observable, oldValue, newValue) -> {
            ensureAllInput();
            enableAccountCreateButton();
        });
        companyNameField.textProperty().addListener((observable, oldValue, newValue) -> {
            enableEnterpriseDetailsButton();
        });
        countryField.textProperty().addListener((observable, oldValue, newValue) -> {
            enableEnterpriseDetailsButton();
        });
        cityField.textProperty().addListener((observable, oldValue, newValue) -> {
            enableShopCreationButton();
        });
        shopNameField.textProperty().addListener((observable, oldValue, newValue) -> {
            enableShopCreationButton();
        });
        phoneNumberField.textProperty().addListener((observable, oldValue, newValue) -> {
            enablePhoneNumberNextButton();
            if(!newValue.matches("\\d*") ){
                phoneNumberField.setText(newValue.replaceAll("[^\\d]", ""));
            }
        });

    }
    private boolean passwordValidated = false;
    private boolean allInputEnsured = false;
    private boolean passwordIsStrong = false;
    private boolean emailIsValid = false;
    public void validatePassword(){
        String password = passwordField.getText();
        String confirmPassword = confirmPasswordField.getText();

        if(confirmPassword.isEmpty() || password.isEmpty() || !password.equals(confirmPassword)){
            errorlabel.setText("");
            accountCreateButton.setDisable(true);
            passwordValidated = false;
            if(!password.equals(confirmPassword)) errorlabel.setText("Passwords Do Not Match");
        }
        else {
            errorlabel.setText("");
            passwordValidated = true;


        }


    }
    public void ensureAllInput(){
        String fname = firstNameField.getText();
        String lname = lastNameField.getText();
        String email = emailField.getText();

        if(fname.isEmpty()){
            errorlabel.setText("");
            accountCreateButton.setDisable(true);
            allInputEnsured = false;

        }
        else if(lname.isEmpty()){
            errorlabel.setText("");
            accountCreateButton.setDisable(true);
            allInputEnsured = false;

        }
        else if(email.isEmpty()){
            errorlabel.setText("");
            accountCreateButton.setDisable(true);
            allInputEnsured = false;

        }
        else{
            allInputEnsured = true;
        }
        validatePassword();

    }


    public void signUp (Event event){
        Stage stage = (Stage) ((Node) event.getSource()).getScene().getWindow();
        String localPhoneNumber = phoneNumberField.getText().replaceAll("\\D", "");
        if (localPhoneNumber.startsWith("0")) {
            localPhoneNumber = localPhoneNumber.substring(1);
        }
        String phoneNumber = countryCodesComboBox.getValue().toString() + localPhoneNumber;
        verifyPhoneNumberNextButton.setDisable(true);
        verifyPhoneNumberNextButton.setText("Creating account...");
        try {
            ApiClient.getInstance().signup(firstNameField.getText().trim(), lastNameField.getText().trim(),
                    emailField.getText().trim(), phoneNumber, passwordField.getText(),
                    companyNameField.getText().trim(), countryField.getText().trim(),
                    industryCombobox.getValue().name())
                    .whenComplete((response, failure) -> Platform.runLater(() -> {
                        verifyPhoneNumberNextButton.setDisable(false);
                        verifyPhoneNumberNextButton.setText("Next");
                        if (failure != null) {
                            logger.warn("Backend signup request failed", failure);
                            AppDialogService.showMessage(stage, "Sign-up failed", "Could not reach the server",
                                    "Check your internet connection and try again.", AppDialogService.Kind.ERROR);
                            return;
                        }
                        if (response.statusCode() >= 200 && response.statusCode() < 300) {
                            AppDialogService.showMessage(stage, "Account created", "Sign-up successful",
                                    "Your account has been created. Please sign in.",
                                    AppDialogService.Kind.CONFIRMATION);
                            try {
                                toLogInPage(stage);
                            } catch (IOException e) {
                                logger.error("Account was created, but the login screen could not be opened", e);
                            }
                            return;
                        }
                        if (response.statusCode() == 409) {
                            AppDialogService.showMessage(stage, "Sign-up failed", "Account already exists",
                                    "An account with this email already exists. Please sign in or use another email.",
                                    AppDialogService.Kind.ERROR);
                        } else if (response.statusCode() == 400 || response.statusCode() == 422) {
                            AppDialogService.showMessage(stage, "Sign-up failed", "Please check your details",
                                    "Some of the information was not accepted. Review the form and try again.",
                                    AppDialogService.Kind.ERROR);
                        } else {
                            logger.warn("Backend signup returned HTTP status {}", response.statusCode());
                            AppDialogService.showMessage(stage, "Sign-up failed", "Could not create account",
                                    "The server could not complete your request. Please try again later.",
                                    AppDialogService.Kind.ERROR);
                        }
                    }));
        }catch (Exception e){
            logger.error("Account registration failed", e);
            verifyPhoneNumberNextButton.setDisable(false);
            verifyPhoneNumberNextButton.setText("Next");
            AppDialogService.showMessage(stage, "Sign-up failed", "Could not create account",
                    "The server could not complete your request. Please try again later.",
                    AppDialogService.Kind.ERROR);
        }


    }
    @FXML public void signIn(MouseEvent event){
        Stage stage = (Stage) ((Node) event.getSource()).getScene().getWindow();

        try {
            toLogInPage(stage);
        }catch (Exception e){
            logger.error("Failed to navigate to the login screen", e);
        }
    }
    public void toLogInPage(Stage stage)throws IOException {
        Parent root = FXMLLoader.load(Objects.requireNonNull(getClass().getResource("/org/example/sriptor/views/Login.fxml")));
        //String iconPath = "/org/example/sriptor/assets/Cartmasterpng";
        String cssStyle = Objects.requireNonNull(getClass().getResource("/org/example/sriptor/views/Login.css")).toExternalForm();
        //stage.getIcons().add(new Image(Objects.requireNonNull(getClass().getResourceAsStream(iconPath))));
        root.getStylesheets().clear();
        root.getStylesheets().add(cssStyle);
        stage.setTitle("CartMaster");
        stage.getScene().setRoot(root);
        stage.setMaximized(true);//Sets the window to maximized on default
        stage.show();
    }


    public static final Pattern UPPER = Pattern.compile("[A-Z]");
    public static final Pattern LOWER = Pattern.compile("[a-z]");
    public static final Pattern  DIGIT = Pattern.compile("[0-9]");

    public static final Pattern EMAILSYMBOLS = Pattern.compile("[A-Za-z0-9]+@+[A-Za-z0-9]+\\.+[A-z]{2,}");
    public void passwordStrength(String password){
        //Eight-character limit
        if(password.length() < 8){
            errorLabel1.setStyle("-fx-text-fill: red");
        }
        else if(password.length() >= 8) {
            errorLabel1.setStyle("-fx-text-fill: green");
        }
        else {
            errorLabel1.setStyle("-fx-text-fill: #979797");

        }
        //Upper case requirement
        if(!UPPER.matcher(password).find()){
            errorLabel2.setStyle("-fx-text-fill: red");

        }
        else if (UPPER.matcher(password).find()) {
            errorLabel2.setStyle("-fx-text-fill: green");

        }
        else {
            errorLabel2.setStyle("-fx-text-fill: #979797");

        }
        //Lower case requirement
        if(!LOWER.matcher(password).find()){
            errorLabel3.setStyle("-fx-text-fill: red");

        }
        else if (LOWER.matcher(password).find()) {
            errorLabel3.setStyle("-fx-text-fill: green");

        }
        else {
            errorLabel3.setStyle("-fx-text-fill: #979797");

        }
        //Number requirement
        if(!DIGIT.matcher(password).find()){
            errorLabel4.setStyle("-fx-text-fill: red");

        }
        else if(DIGIT.matcher(password).find()){
            errorLabel4.setStyle("-fx-text-fill: green");

        }
        else {
            errorLabel4.setStyle("-fx-text-fill: #979797");

        }
        if(LOWER.matcher(password).find() && UPPER.matcher(password).find() && DIGIT.matcher(password).find() && (password.length() >= 8) && !password.isEmpty()){
            passwordIsStrong = true;
        }
        else passwordIsStrong = false;

    }
    public void validateEmail(String email){
        if(!EMAILSYMBOLS.matcher(email).find()){
            errorlabel.setText("Your email is invalid");
            errorlabel.setVisible(true);
            accountCreateButton.setDisable(true);
            emailIsValid = false;
        }
        else {
            emailIsValid = true;
        }
    }

    //Button enabling and disabling
    public void enableAccountCreateButton(){
        if(passwordIsStrong && passwordValidated && allInputEnsured && emailIsValid){
            accountCreateButton.setDisable(false);
        }
        else{
            accountCreateButton.setDisable(true);
        }
    }
    public void enableEnterpriseDetailsButton(){

        if(enterpriseDetailsSlide.isVisible()){
            String companyName = companyNameField.getText();
            String country = countryField.getText();

            if(companyName.isEmpty() || country.isEmpty()){
                enterpriseDetailsNextButton.setDisable(true);
            } else {
                enterpriseDetailsNextButton.setDisable(false);
            }
        }
    }
    public void enableShopCreationButton(){
        if(shopCreationSlide.isVisible()){
            String city = cityField.getText();
            String shopName = shopNameField.getText();
            if(city.isEmpty() || shopName.isEmpty()){
                shopCreationNextButton.setDisable(true);
            }else{
                shopCreationNextButton.setDisable(false);
            }
        }
    }
    public void enablePhoneNumberNextButton(){
        if(verifyPhoneNumberSlide.isVisible()){
            String phone = phoneNumberField.getText();

            if (phone.isEmpty()){
                verifyPhoneNumberNextButton.setDisable(true);
            }else{
                verifyPhoneNumberNextButton.setDisable(false);
            }

        }
    }

    //Slide Navigation

    @FXML private void accountCreationNext(ActionEvent event){
        accountCreationSlide.setVisible(false);
        enterpriseDetailsSlide.setVisible(true);
        shopCreationSlide.setVisible(false);
        verifyPhoneNumberSlide.setVisible(false);

        signupIllustration.setVisible(false);
        signupIllustration2.setVisible(true);
        signupIllustration3.setVisible(false);
        signupIllustration4.setVisible(false);


    }
    @FXML private void enterpriseDetailsBack(ActionEvent event){
        accountCreationSlide.setVisible(true);
        enterpriseDetailsSlide.setVisible(false);
        shopCreationSlide.setVisible(false);
        verifyPhoneNumberSlide.setVisible(false);

        signupIllustration.setVisible(true);
        signupIllustration2.setVisible(false);
        signupIllustration3.setVisible(false);
        signupIllustration4.setVisible(false);

    }
    @FXML private void enterpriseDetailsNext(ActionEvent event){
        accountCreationSlide.setVisible(false);
        enterpriseDetailsSlide.setVisible(false);
        shopCreationSlide.setVisible(true);
        verifyPhoneNumberSlide.setVisible(false);

        signupIllustration.setVisible(false);
        signupIllustration2.setVisible(false);
        signupIllustration3.setVisible(true);
        signupIllustration4.setVisible(false);

    }
    @FXML private void shopCreationBack(ActionEvent event){
        accountCreationSlide.setVisible(false);
        enterpriseDetailsSlide.setVisible(true);
        shopCreationSlide.setVisible(false);
        verifyPhoneNumberSlide.setVisible(false);

        signupIllustration.setVisible(false);
        signupIllustration2.setVisible(true);
        signupIllustration3.setVisible(false);
        signupIllustration4.setVisible(false);

    }
    @FXML private void shopCreationNext(ActionEvent event){
        accountCreationSlide.setVisible(false);
        enterpriseDetailsSlide.setVisible(false);
        shopCreationSlide.setVisible(false);
        verifyPhoneNumberSlide.setVisible(true);

        signupIllustration.setVisible(false);
        signupIllustration2.setVisible(false);
        signupIllustration3.setVisible(false);
        signupIllustration4.setVisible(true);

    }
    @FXML private void verifyPhoneNumberBack(ActionEvent event){
        accountCreationSlide.setVisible(false);
        enterpriseDetailsSlide.setVisible(false);
        shopCreationSlide.setVisible(true);
        verifyPhoneNumberSlide.setVisible(false);

        signupIllustration.setVisible(false);
        signupIllustration2.setVisible(false);
        signupIllustration3.setVisible(true);
        signupIllustration4.setVisible(false);
    }
    @FXML private void verifyPhoneNumberNext(ActionEvent event){
        signUp(event);
    }


}
