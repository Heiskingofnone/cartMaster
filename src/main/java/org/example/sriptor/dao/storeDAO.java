package org.example.sriptor.dao;

import org.example.sriptor.config.connectDB;
import org.example.sriptor.dto.StoreDTO;
import org.example.sriptor.dto.ShopStockBalanceDTO;
import org.example.sriptor.dto.TransferHistoryDTO;
import org.example.sriptor.dto.StoreStockDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class storeDAO {
    private static final Logger logger = LoggerFactory.getLogger(storeDAO.class);

    public List<StoreDTO> getStores() throws SQLException {
        String sql = "SELECT store_id, store_name, location, currency " +
                "FROM STORES ORDER BY date_opened, store_name COLLATE NOCASE";
        try (Connection connection = new connectDB().getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet results = statement.executeQuery()) {
            List<StoreDTO> stores = new ArrayList<>();
            while (results.next()) {
                stores.add(new StoreDTO(results.getString("store_id"), results.getString("store_name"),
                        results.getString("location"), results.getString("currency")));
            }
            return stores;
        } catch (SQLException e) {
            logger.error("Failed to load shops", e);
            throw e;
        }
    }

    public StoreDTO saveStore(StoreDTO store) throws SQLException {
        String id = store.id() == null ? UUID.randomUUID().toString() : store.id();
        String sql = store.id() == null
                ? "INSERT INTO STORES (store_id, store_name, location, currency) VALUES (?, ?, ?, ?)"
                : "UPDATE STORES SET store_name = ?, location = ?, currency = ? WHERE store_id = ?";
        try (Connection connection = new connectDB().getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            if (store.id() == null) {
                statement.setString(1, id);
                statement.setString(2, store.name());
                statement.setString(3, store.location());
                statement.setString(4, store.currency());
            } else {
                statement.setString(1, store.name());
                statement.setString(2, store.location());
                statement.setString(3, store.currency());
                statement.setString(4, store.id());
            }
            if (statement.executeUpdate() != 1) {
                throw new SQLException("Shop could not be saved");
            }
            logger.info("{} shop details", store.id() == null ? "Created" : "Updated");
            return new StoreDTO(id, store.name(), store.location(), store.currency());
        } catch (SQLException e) {
            logger.error("Failed to save shop details", e);
            throw e;
        }
    }

    public List<StoreStockDTO> getStock(String storeId) throws SQLException {
        String sql = "SELECT p.product_id, p.product_name, p.sku, p.quantity AS total_quantity, " +
                "COALESCE(si.quantity, 0) AS store_quantity " +
                "FROM PRODUCT p LEFT JOIN STORE_INVENTORY si " +
                "ON si.product_id = p.product_id AND si.store_id = ? " +
                "WHERE p.is_archived = 0 ORDER BY p.product_name COLLATE NOCASE";
        try (Connection connection = new connectDB().getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, storeId);
            try (ResultSet results = statement.executeQuery()) {
                List<StoreStockDTO> stock = new ArrayList<>();
                while (results.next()) {
                    stock.add(new StoreStockDTO(results.getString("product_id"),
                            results.getString("product_name"), results.getString("sku"),
                            results.getInt("store_quantity"), results.getInt("total_quantity")));
                }
                return stock;
            }
        } catch (SQLException e) {
            logger.error("Failed to load shop stock", e);
            throw e;
        }
    }

    public List<ShopStockBalanceDTO> getProductStockByShop(String productId) throws SQLException {
        String sql = "SELECT s.store_id, s.store_name, COALESCE(si.quantity, 0) AS quantity " +
                "FROM STORES s LEFT JOIN STORE_INVENTORY si " +
                "ON si.store_id = s.store_id AND si.product_id = ? " +
                "ORDER BY s.date_opened, s.store_name COLLATE NOCASE";
        try (Connection connection = new connectDB().getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, productId);
            try (ResultSet results = statement.executeQuery()) {
                List<ShopStockBalanceDTO> balances = new ArrayList<>();
                while (results.next()) {
                    balances.add(new ShopStockBalanceDTO(results.getString("store_id"),
                            results.getString("store_name"), results.getInt("quantity")));
                }
                return balances;
            }
        } catch (SQLException e) {
            logger.error("Failed to load per-shop product stock", e);
            throw e;
        }
    }

    public List<TransferHistoryDTO> getTransferHistory() throws SQLException {
        String sql = "SELECT t.transfer_date, p.product_name, source.store_name AS from_shop, " +
                "target.store_name AS to_shop, t.quantity, " +
                "trim(COALESCE(u.first_name, '') || ' ' || COALESCE(u.last_name, '')) AS created_by, t.note " +
                "FROM INVENTORY_TRANSFERS t " +
                "JOIN PRODUCT p ON p.product_id = t.product_id " +
                "JOIN STORES source ON source.store_id = t.from_store_id " +
                "JOIN STORES target ON target.store_id = t.to_store_id " +
                "LEFT JOIN USERS u ON u.user_id = t.created_by " +
                "ORDER BY t.transfer_date DESC, t.transfer_id DESC";
        try (Connection connection = new connectDB().getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet results = statement.executeQuery()) {
            List<TransferHistoryDTO> history = new ArrayList<>();
            while (results.next()) {
                history.add(new TransferHistoryDTO(results.getString("transfer_date"),
                        results.getString("product_name"), results.getString("from_shop"),
                        results.getString("to_shop"), results.getInt("quantity"),
                        results.getString("created_by"), results.getString("note")));
            }
            return history;
        } catch (SQLException e) {
            logger.error("Failed to load stock transfer history", e);
            throw e;
        }
    }

    public void transferStock(String fromStoreId, String toStoreId, String productId,
                              int quantity, byte[] createdBy, String note) throws SQLException {
        if (fromStoreId.equals(toStoreId)) {
            throw new IllegalArgumentException("Choose two different shops");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("Transfer quantity must be greater than zero");
        }

        try (Connection connection = new connectDB().getConnection()) {
            connection.setAutoCommit(false);
            try {
                try (PreparedStatement debit = connection.prepareStatement(
                        "UPDATE STORE_INVENTORY SET quantity = quantity - ?, updated_at = CURRENT_TIMESTAMP " +
                                "WHERE store_id = ? AND product_id = ? AND quantity >= ?")) {
                    debit.setInt(1, quantity);
                    debit.setString(2, fromStoreId);
                    debit.setString(3, productId);
                    debit.setInt(4, quantity);
                    if (debit.executeUpdate() != 1) {
                        throw new IllegalArgumentException("The source shop does not have enough stock");
                    }
                }
                try (PreparedStatement credit = connection.prepareStatement(
                        "INSERT INTO STORE_INVENTORY (store_id, product_id, quantity) VALUES (?, ?, ?) " +
                                "ON CONFLICT(store_id, product_id) DO UPDATE SET " +
                                "quantity = STORE_INVENTORY.quantity + excluded.quantity, " +
                                "updated_at = CURRENT_TIMESTAMP")) {
                    credit.setString(1, toStoreId);
                    credit.setString(2, productId);
                    credit.setInt(3, quantity);
                    credit.executeUpdate();
                }
                try (PreparedStatement record = connection.prepareStatement(
                        "INSERT INTO INVENTORY_TRANSFERS " +
                                "(from_store_id, to_store_id, product_id, quantity, created_by, note) " +
                                "VALUES (?, ?, ?, ?, ?, ?)")) {
                    record.setString(1, fromStoreId);
                    record.setString(2, toStoreId);
                    record.setString(3, productId);
                    record.setInt(4, quantity);
                    if (createdBy == null) {
                        record.setNull(5, java.sql.Types.BLOB);
                    } else {
                        record.setBytes(5, createdBy);
                    }
                    record.setString(6, note == null || note.isBlank() ? null : note.trim());
                    record.executeUpdate();
                }
                connection.commit();
                logger.info("Transferred {} units between shops", quantity);
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        } catch (SQLException e) {
            logger.error("Failed to transfer stock between shops", e);
            throw e;
        }
    }
}
