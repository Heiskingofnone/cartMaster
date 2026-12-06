package org.example.sriptor.services;

import org.example.sriptor.config.connectDB;
import org.example.sriptor.dao.userDAO;
import org.example.sriptor.models.user;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

public class UserManagementService {
    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    public List<user> getUsers() throws SQLException {
        try (Connection connection = new connectDB().getConnection()) {
            return new userDAO().findAll(connection);
        }
    }

    public void updateProfile(UUID userId, String firstName, String lastName, String email,
                              String phoneNumber, user.Role role) throws SQLException {
        String normalizedFirstName = firstName == null ? "" : firstName.trim();
        String normalizedLastName = lastName == null ? "" : lastName.trim();
        String normalizedEmail = email == null ? "" : email.trim();
        String normalizedPhone = phoneNumber == null ? "" : phoneNumber.trim();
        if (normalizedFirstName.isEmpty() || normalizedLastName.isEmpty()) {
            throw new IllegalArgumentException("First and last name are required.");
        }
        if (!EMAIL_PATTERN.matcher(normalizedEmail).matches()) {
            throw new IllegalArgumentException("Enter a valid email address.");
        }
        if (role == null) {
            throw new IllegalArgumentException("Choose a role.");
        }

        try (Connection connection = new connectDB().getConnection()) {
            connection.setAutoCommit(false);
            try {
                userDAO dao = new userDAO();
                user existingUser = findUser(dao.findAll(connection), userId);
                if (dao.emailExists(normalizedEmail, userId, connection)) {
                    throw new IllegalArgumentException("Another user already uses this email address.");
                }
                // Keep at least one active Admin so the system remains manageable.
                if (existingUser.getIsActive() && existingUser.getRole().equals(user.Role.ADMIN.name())
                        && role != user.Role.ADMIN && dao.countActiveAdmins(connection) <= 1) {
                    throw new IllegalArgumentException("The last active Admin cannot be changed to another role.");
                }
                dao.updateProfile(userId, normalizedFirstName, normalizedLastName,
                        normalizedEmail, normalizedPhone, role, connection);
                connection.commit();
            } catch (SQLException | RuntimeException e) {
                rollback(connection, e);
                throw e;
            }
        }
    }

    public void setActive(UUID userId, boolean active) throws SQLException {
        try (Connection connection = new connectDB().getConnection()) {
            connection.setAutoCommit(false);
            try {
                userDAO dao = new userDAO();
                user target = findUser(dao.findAll(connection), userId);
                // Deactivation must not remove the last active Admin.
                if (!active && target.getIsActive() && target.getRole().equals(user.Role.ADMIN.name())
                        && dao.countActiveAdmins(connection) <= 1) {
                    throw new IllegalArgumentException("The last active Admin cannot be deactivated.");
                }
                dao.setActive(userId, active, connection);
                connection.commit();
            } catch (SQLException | RuntimeException e) {
                rollback(connection, e);
                throw e;
            }
        }
    }

    private void rollback(Connection connection, Exception originalError) {
        try {
            connection.rollback();
        } catch (SQLException rollbackError) {
            originalError.addSuppressed(rollbackError);
        }
    }

    private user findUser(List<user> users, UUID userId) {
        return users.stream()
                .filter(candidate -> candidate.getUserId().equals(userId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("This user no longer exists."));
    }
}
