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


}
