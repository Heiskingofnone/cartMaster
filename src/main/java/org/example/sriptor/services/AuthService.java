package org.example.sriptor.services;

import org.example.sriptor.config.connectDB;
import org.example.sriptor.controllers.SignupController;
import org.example.sriptor.controllers.loginController;
import org.example.sriptor.dao.userDAO;
import org.example.sriptor.models.user;
import org.example.sriptor.utils.hashArgon;
import org.example.sriptor.utils.uniqueIdentification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.UUID;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import org.example.sriptor.api.ApiClient;
import org.example.sriptor.services.AuthSession;
import java.net.http.HttpResponse;
import java.util.concurrent.CompletableFuture;

import static org.example.sriptor.models.user.Role.ADMIN;




public class AuthService {
    private final connectDB dbConnect = new connectDB();
    private final Logger logger = LoggerFactory.getLogger(AuthService.class);
    private user authenticatedUser;

    public AuthService() throws SQLException {
    }

    //Returns a SignupStatus enum instead, makes code more readable and understandable
    public SignupController.SignupStatus signupNewUser(String fname, String lname, String email, String password,
                                                       String phoneNumber, String companyName, String country,
                                                       String industry, String shopName, String shopLocation,
                                                       String currency) throws Exception {
        if(dbConnect.getConnection() != null){
            try(Connection connection = dbConnect.getConnection()) {
                userDAO userDao = new userDAO();
                if(userDao.checkByEmail(email, connection)){
                    logger.debug("Account registration rejected because the account already exists");
                    return SignupController.SignupStatus.ALREADY_EXISTS;
                }
                String hash = hashArgon.registerPasswordPHC(password);
                UUID newUuid = uniqueIdentification.generateUID();
                String organizationId = UUID.randomUUID().toString();
                String storeId = UUID.randomUUID().toString();
                user newuser = new user(newUuid, fname, lname, email, hash, ADMIN, phoneNumber);
                connection.setAutoCommit(false);
                try {
                    // A new account is usable only when its organization and first shop exist too.
                    userDao.save(newuser, connection);
                    try (java.sql.PreparedStatement organization = connection.prepareStatement(
                            "INSERT INTO ORGANIZATIONS " +
                                    "(org_id, org_name, owner_user_id, industry, country) VALUES (?, ?, ?, ?, ?)")) {
                        organization.setString(1, organizationId);
                        organization.setString(2, companyName);
                        organization.setString(3, newUuid.toString());
                        organization.setString(4, industry);
                        organization.setString(5, country);
                        organization.executeUpdate();
                    }
                    try (java.sql.PreparedStatement store = connection.prepareStatement(
                            "INSERT INTO STORES (store_id, org_id, store_name, location, currency) " +
                                    "VALUES (?, ?, ?, ?, ?)")) {
                        store.setString(1, storeId);
                        store.setString(2, organizationId);
                        store.setString(3, shopName);
                        store.setString(4, shopLocation);
                        store.setString(5, currency);
                        store.executeUpdate();
                    }
                    connection.commit();
                    logger.info("Registered account, organization, and initial shop");
                    return SignupController.SignupStatus.SUCCESS;
                } catch (Exception e) {
                    connection.rollback();
                    throw e;
                } finally {
                    connection.setAutoCommit(true);
                }
            } catch (Exception e) {
                logger.error("Account, organization, and shop registration failed", e);
                throw new RuntimeException(e);
            }
        }
        return SignupController.SignupStatus.FAILURE;

    }

    public loginController.LoginStatus loginValidation(String email, String password){
        authenticatedUser = null;
        if(dbConnect.getConnection() != null){
            try(Connection connection = dbConnect.getConnection()) {
                userDAO userDao = new userDAO();
                user account = userDao.findByEmail(email, connection);
                if(account != null){
                    String storedPassword = account.getPassword();
                    if(Boolean.TRUE.equals(account.getIsActive())
                            && hashArgon.verifyLogin(password, storedPassword)){
                        userDao.updateLastSignedIn(account.getUserId(), connection);
                        account.setPassword(null);
                        account.setLastSignedIn(LocalDateTime.now()
                                .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
                        authenticatedUser = account;
                        logger.debug("Account authentication succeeded");
                        return loginController.LoginStatus.AUTHENTIC;
                    }else{
                        logger.debug("Account authentication failed");
                        return loginController.LoginStatus.INAUTHENTIC;
                    }
                }
                else{
                    logger.debug("Account authentication failed");
                    return loginController.LoginStatus.ACCOUNT_DOESNT_EXIST;
                }
            } catch(Exception e){
                logger.error("An error occurred while authenticating an account", e);
                throw new RuntimeException(e);

            }
        }
        return loginController.LoginStatus.FAILURE;

    }

    public user getAuthenticatedUser() {
        return authenticatedUser;
    }

    public CompletableFuture<loginController.LoginStatus> login(String email, String password) {
        return ApiClient.getInstance().login(email, password)
                .handle((response, failure) -> {
                    if (failure != null) {
                        loginController.LoginStatus localStatus = loginValidation(email, password);
                        if (localStatus == loginController.LoginStatus.AUTHENTIC) {
                            return loginController.LoginStatus.OFFLINE_AUTHENTIC;
                        }
                        return loginController.LoginStatus.NETWORK_ERROR;
                    }
                    if (response.statusCode() >= 200 && response.statusCode() < 300) {
                        ApiClient.storeLoginResult(response.body());
                        AuthSession.UserInfo info = AuthSession.getInstance().getCurrentUser();
                        if (info == null) {
                            AuthSession.getInstance().saveSession(
                                    AuthSession.getInstance().getAccessToken(),
                                    AuthSession.getInstance().getRefreshToken(),
                                    AuthSession.getInstance().getExpiresAt(),
                                    new AuthSession.UserInfo(null, null, email));
                        }
                        authenticatedUser = createRuntimeUser(email, info);
                        return loginController.LoginStatus.AUTHENTIC;
                    }
                    if (response.statusCode() == 401 || response.statusCode() == 403
                            || response.statusCode() == 400 || response.statusCode() == 422
                            || response.statusCode() == 404) {
                        return loginController.LoginStatus.INAUTHENTIC;
                    }
                    return loginController.LoginStatus.FAILURE;
                });
    }

    public void reauthenticate(String email, String password,
                               java.util.function.Consumer<loginController.LoginStatus> callback) {
        ApiClient.getInstance().reauthenticate(email, password).thenAccept(response -> {
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                ApiClient.storeLoginResult(response.body());
                callback.accept(loginController.LoginStatus.AUTHENTIC);
            } else if (response.statusCode() == 401 || response.statusCode() == 403) {
                callback.accept(loginController.LoginStatus.INAUTHENTIC);
            } else {
                callback.accept(loginController.LoginStatus.FAILURE);
            }
        }).exceptionally(failure -> {
            callback.accept(loginController.LoginStatus.NETWORK_ERROR);
            return null;
        });
    }

    public java.util.concurrent.CompletableFuture<java.net.http.HttpResponse<String>> refresh() {
        return ApiClient.getInstance().refresh();
    }

    public java.util.concurrent.CompletableFuture<java.net.http.HttpResponse<String>> logout() {
        return ApiClient.getInstance().logout();
    }

    private user createRuntimeUser(String email, AuthSession.UserInfo info) {
        java.util.UUID id = null;
        if (info != null && info.id() != null) {
            try { id = java.util.UUID.fromString(info.id()); } catch (IllegalArgumentException ignored) {}
        }
        String first = "";
        String last = "";
        if (info != null && info.fullName() != null && !info.fullName().isBlank()) {
            String[] names = info.fullName().trim().split("\\s+", 2);
            first = names[0];
            if (names.length > 1) last = names[1];
        }
        user runtime = new user(id, first, last,
                info == null || info.email() == null ? email : info.email(), null, user.Role.CASHIER, null);
        runtime.setIsActive(true);
        return runtime;
    }
}