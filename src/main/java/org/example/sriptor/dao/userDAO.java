package org.example.sriptor.dao;

import org.example.sriptor.models.user;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.example.sriptor.utils.uniqueIdentification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


public class userDAO {

    private static final Logger logger = LoggerFactory.getLogger(userDAO.class);
    private static final String USER_FIELDS =
            "user_id, first_name, last_name, email, role, phone_number, is_active, " +
                    "created_at, updated_at, last_signed_in";

    public void save(user user, Connection connection) throws SQLException {
        logger.debug("Attempting to save a user account");
        String sql = "INSERT INTO USERS (user_id, first_name, last_name, email, password, role, phone_number)" +
                "VALUES(?, ?, ?, ?, ?, ?, ?);";
        try(PreparedStatement stmt = connection.prepareStatement(sql)){

            stmt.setBytes(1, uniqueIdentification.uuidToBytes(user.getUserId()));
            stmt.setString(2, user.getFirstName());
            stmt.setString(3, user.getLastName());
            stmt.setString(4, user.getEmail());
            stmt.setString(5, user.getPassword());
            stmt.setString(6, user.getRole());
            stmt.setString(7, user.getPhoneNumber());

            stmt.executeUpdate();

            logger.debug("Successfully saved a user account");

        }
    }
    public boolean checkByEmail(String email, Connection connection) throws SQLException{
        String sql = "SELECT 1 FROM USERS WHERE LOWER(email) = LOWER(?);";
        try(PreparedStatement stmt = connection.prepareStatement(sql)){
            logger.debug("Checking whether a user account exists");
            stmt.setString(1, email);
            try (ResultSet rs = stmt.executeQuery()){
                return rs.next();
            }

        }
    }

    public String getStoredPHC(String email, Connection connection) throws SQLException{
        String sql = "SELECT password FROM USERS WHERE LOWER(email) = LOWER(?)";
        try(PreparedStatement stmt = connection.prepareStatement(sql)) {
            logger.debug("Retrieving stored authentication credential");
            stmt.setString(1, email);
            try (ResultSet rs = stmt.executeQuery()){
                if(rs.next()) return rs.getString(1);
            }
        }
        logger.debug("No stored authentication credential was found");
        return null;
    }

    public user findByEmail(String email, Connection connection) throws SQLException {
        String sql = "SELECT " + USER_FIELDS + ", password FROM USERS WHERE LOWER(email) = LOWER(?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, email);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? mapUser(resultSet, true) : null;
            }
        }
    }

    public List<user> findAll(Connection connection) throws SQLException {
        List<user> users = new ArrayList<>();
        String sql = "SELECT " + USER_FIELDS + " FROM USERS ORDER BY LOWER(first_name), LOWER(last_name)";
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                users.add(mapUser(resultSet, false));
            }
        }
        return users;
    }

    public boolean emailExists(String email, UUID excludedUserId, Connection connection) throws SQLException {
        String sql = "SELECT 1 FROM USERS WHERE LOWER(email) = LOWER(?) AND user_id != ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, email);
            statement.setBytes(2, uniqueIdentification.uuidToBytes(excludedUserId));
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next();
            }
        }
    }

    public int countActiveAdmins(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT COUNT(*) FROM USERS WHERE role = 'ADMIN' AND is_active = 1");
             ResultSet resultSet = statement.executeQuery()) {
            return resultSet.next() ? resultSet.getInt(1) : 0;
        }
    }

    public void updateProfile(UUID userId, String firstName, String lastName, String email,
                              String phoneNumber, user.Role role, Connection connection) throws SQLException {
        String sql = "UPDATE USERS SET first_name = ?, last_name = ?, email = ?, phone_number = ?, " +
                "role = ?, updated_at = CURRENT_TIMESTAMP WHERE user_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, firstName);
            statement.setString(2, lastName);
            statement.setString(3, email);
            statement.setString(4, phoneNumber);
            statement.setString(5, role.name());
            statement.setBytes(6, uniqueIdentification.uuidToBytes(userId));
            statement.executeUpdate();
        }
    }

    public void setActive(UUID userId, boolean isActive, Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE USERS SET is_active = ?, updated_at = CURRENT_TIMESTAMP WHERE user_id = ?")) {
            statement.setInt(1, isActive ? 1 : 0);
            statement.setBytes(2, uniqueIdentification.uuidToBytes(userId));
            statement.executeUpdate();
        }
    }

    public void updateLastSignedIn(UUID userId, Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE USERS SET last_signed_in = CURRENT_TIMESTAMP WHERE user_id = ?")) {
            statement.setBytes(1, uniqueIdentification.uuidToBytes(userId));
            statement.executeUpdate();
        }
    }

    private user mapUser(ResultSet resultSet, boolean includePassword) throws SQLException {
        Object rawId = resultSet.getObject("user_id");
        UUID userId = rawId instanceof byte[] bytes
                ? uniqueIdentification.bytesToUuid(bytes)
                : UUID.fromString(rawId.toString());
        user mappedUser = new user(
                userId,
                resultSet.getString("first_name"),
                resultSet.getString("last_name"),
                resultSet.getString("email"),
                includePassword ? resultSet.getString("password") : null,
                user.Role.valueOf(resultSet.getString("role")),
                resultSet.getString("phone_number"));
        mappedUser.setIsActive(resultSet.getInt("is_active") == 1);
        mappedUser.setCreatedDate(resultSet.getString("created_at"));
        mappedUser.setUpdatedDate(resultSet.getString("updated_at"));
        mappedUser.setLastSignedIn(resultSet.getString("last_signed_in"));
        return mappedUser;
    }
}
