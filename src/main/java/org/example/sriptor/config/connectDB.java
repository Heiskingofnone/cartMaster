package org.example.sriptor.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;

public class connectDB {


private final Connection connection;

private static final Logger logger = LoggerFactory.getLogger(connectDB.class);


    public connectDB() throws SQLException{
        String url = "jdbc:sqlite:pos_store.db";//database url
        logger.debug("Attempting to connect to SQLite database at {}", url);
        try {
            connection = DriverManager.getConnection(url);
            try (Statement statement = connection.createStatement()) {
                statement.execute("PRAGMA foreign_keys = ON");
            }
            logger.debug("Connected to SQLite database");
        } catch (SQLException e) {
            logger.error("Failed to connect to SQLite database", e);
            throw e;
        }

    }
    public Connection getConnection(){
        return connection;
    }
    public void closeConnection(){
        try{
            if(connection != null){
                connection.close();
                logger.debug("Database connection closed");

            }
        } catch (SQLException e) {
            logger.error("Failed to close database connection", e);
            throw new RuntimeException(e);
        }
    }

    public boolean tableExists(Connection getConnection) throws SQLException{
        DatabaseMetaData meta = getConnection.getMetaData();
        logger.debug("Checking whether the users table exists");
        try(ResultSet rs = meta.getTables(null, null, "USERS", new String[]{"TABLE"})){
            return rs.next();
        }
    }

    public void createTableInstance(Connection getConnection) throws SQLException {
        logger.debug("Ensuring database tables exist");
        String sql = "CREATE TABLE IF NOT EXISTS USERS ("
                    +"user_id BLOB NOT NULL PRIMARY KEY,"
                    +"first_name TEXT NOT NULL,"
                    +"last_name TEXT NOT NULL,"
                    +"email TEXT NOT NULL,"
                    +"password TEXT NOT NULL,"
                    +"role TEXT NOT NULL CHECK(role IN ('ADMIN', 'MANAGER', 'CASHIER')),"
                    +"phone_number TEXT," +
                    "is_active INTEGER NOT NULL CHECK(is_active IN(0,1)) DEFAULT 1,"
                    +"created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,"
                    +"updated_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,"
                    +"last_signed_in TEXT); " +
                "CREATE TABLE IF NOT EXISTS SALE(" +
                "sale_id TEXT PRIMARY KEY DEFAULT (hex(randomblob(4)))," +
                "    user_id BLOB REFERENCES USERS(user_id)," +
                "sale_date TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP," +
                "total_amount DECIMAL(10,2) NOT NULL ); " +
                "CREATE TABLE IF NOT EXISTS CATEGORY(" +
                "category_id TEXT PRIMARY KEY DEFAULT (hex(randomblob(4)))," +
                "category_name TEXT NOT NULL ); " +
                "CREATE TABLE IF NOT EXISTS PRODUCT(" +
                "product_id TEXT PRIMARY KEY DEFAULT (hex(randomblob(6)))," +
                "product_name TEXT NOT NULL," +
                "category_id TEXT REFERENCES CATEGORY(category_id)," +
                "price DECIMAL(10,2) NOT NULL," +
                "cost_price DECIMAL(10,2) NOT NULL DEFAULT 0," +
                "quantity INTEGER NOT NULL," +
                "image_path TEXT," +
                "sku TEXT," +
                "is_archived INTEGER NOT NULL DEFAULT 0 CHECK(is_archived IN (0,1))); " +
                "CREATE TABLE IF NOT EXISTS SALE_ITEMS(" +
                "sale_item_id TEXT PRIMARY KEY DEFAULT (hex(randomblob(4)))," +
                "sale_id TEXT REFERENCES SALE(sale_id)," +
                "product_id TEXT REFERENCES PRODUCT(product_id)," +
                "quantity INTEGER NOT NULL," +
                "unit_price DECIMAL(10,2) NOT NULL," +
                "cost_price_at_sale DECIMAL(10,2)); " +
                "create table IF NOT EXISTS ORGANIZATIONS \n" +
                "(\n" +
                "    org_name            TEXT not null,\n" +
                "    org_id              TEXT\n" +
                "        constraint ORGANIZATIONS_pk\n" +
                "            primary key,\n" +
                "    owner_user_id       TEXT not null,\n" +
                "    industry            TEXT    default 'RETAIL',\n" +
                "    country             TEXT not null," +
                "    subscription_plan   TEXT    default 'FREE',\n" +
                "    subscription_status TEXT    default 'ACTIVE',\n" +
                "    max_stores_allowed  integer default 1,\n" +
                "    is_active           integer default 1,\n" +
                "    created_at          TEXT    default CURRENT_TIMESTAMP NOT NULL ,\n" +
                "    updated_at          TEXT    default CURRENT_TIMESTAMP NOT NULL \n" +
                "        \n" +
                ");\n" +
                " create table IF NOT EXISTS STORES\n" +
                "                (\n" +
                "                   store_name      TEXT                           not null,\n" +
                "                   store_id        TEXT                        not null\n" +
                "                       constraint STORES_pk\n" +
                "                           primary key ,\n" +
                "                   location        TEXT                           not null,\n" +
                "                   inventory_id TEXT                           ,\n" +
                "                   date_opened     TEXT default CURRENT_TIMESTAMP not null,\n" +
                "                currency        TEXT                           not null CHECK ( currency IN('GHS', 'NGN', 'USD')  )," +
                "                org_id          TEXT REFERENCES ORGANIZATIONS(org_id)" +
                ");";
        try(Statement stmt = getConnection.createStatement()){
            stmt.executeUpdate(sql);
            // Additive checks keep existing database files compatible with newer application versions.
            ensureColumn(getConnection, "USERS", "last_signed_in",
                    "ALTER TABLE USERS ADD COLUMN last_signed_in TEXT");
            migrateManagerRole(getConnection);
            ensureColumn(getConnection, "PRODUCT", "cost_price",
                    "ALTER TABLE PRODUCT ADD COLUMN cost_price DECIMAL(10,2) NOT NULL DEFAULT 0");
            ensureColumn(getConnection, "PRODUCT", "sku",
                    "ALTER TABLE PRODUCT ADD COLUMN sku TEXT");
            ensureColumn(getConnection, "PRODUCT", "is_archived",
                    "ALTER TABLE PRODUCT ADD COLUMN is_archived INTEGER NOT NULL DEFAULT 0");
            ensureColumn(getConnection, "SALE_ITEMS", "cost_price_at_sale",
                    "ALTER TABLE SALE_ITEMS ADD COLUMN cost_price_at_sale DECIMAL(10,2)");
            ensureShopInventorySchema(getConnection);
            try (Statement statement = getConnection.createStatement()) {
                int updated = statement.executeUpdate(
                        "UPDATE SALE_ITEMS SET cost_price_at_sale = " +
                                "(SELECT cost_price FROM PRODUCT WHERE PRODUCT.product_id = SALE_ITEMS.product_id) " +
                                "WHERE cost_price_at_sale IS NULL");
                if (updated > 0) {
                    logger.info("Backfilled cost snapshots for {} existing sale items", updated);
                }

            }
            try (Statement migration = getConnection.createStatement()) {
                migration.executeUpdate("CREATE TABLE IF NOT EXISTS PRODUCT_CATEGORIES (" +
                        "product_id TEXT NOT NULL REFERENCES PRODUCT(product_id) ON DELETE CASCADE," +
                        "category_id TEXT NOT NULL REFERENCES CATEGORY(category_id) ON DELETE CASCADE," +
                        "PRIMARY KEY(product_id, category_id))");
                migration.executeUpdate("INSERT OR IGNORE INTO PRODUCT_CATEGORIES(product_id, category_id) " +
                        "SELECT product_id, category_id FROM PRODUCT WHERE category_id IS NOT NULL");
            }
            logger.info("Database tables ensured");
        } catch (SQLException e) {
            logger.error("Failed to ensure database tables exist", e);
            throw e;
        }
    }

    private void ensureShopInventorySchema(Connection connection) throws SQLException {
        ensureColumn(connection, "STORES", "org_id",
                "ALTER TABLE STORES ADD COLUMN org_id TEXT REFERENCES ORGANIZATIONS(org_id)");
        repairStoresOrganizationForeignKey(connection);
        ensureColumn(connection, "SALE", "store_id",
                "ALTER TABLE SALE ADD COLUMN store_id TEXT REFERENCES STORES(store_id)");
        repairSaleUserForeignKey(connection);

        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS STORE_INVENTORY (" +
                    "store_id TEXT NOT NULL REFERENCES STORES(store_id) ON DELETE CASCADE," +
                    "product_id TEXT NOT NULL REFERENCES PRODUCT(product_id) ON DELETE CASCADE," +
                    "quantity INTEGER NOT NULL DEFAULT 0 CHECK(quantity >= 0)," +
                    "updated_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP," +
                    "PRIMARY KEY(store_id, product_id))");
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS INVENTORY_TRANSFERS (" +
                    "transfer_id TEXT NOT NULL PRIMARY KEY DEFAULT (hex(randomblob(16)))," +
                    "from_store_id TEXT NOT NULL REFERENCES STORES(store_id)," +
                    "to_store_id TEXT NOT NULL REFERENCES STORES(store_id)," +
                    "product_id TEXT NOT NULL REFERENCES PRODUCT(product_id)," +
                    "quantity INTEGER NOT NULL CHECK(quantity > 0)," +
                    "created_by BLOB REFERENCES USERS(user_id)," +
                    "transfer_date TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP," +
                    "note TEXT," +
                    "CHECK(from_store_id <> to_store_id))");
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS SALE_store_date_idx " +
                    "ON SALE(store_id, sale_date)");
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS STORE_INVENTORY_product_idx " +
                    "ON STORE_INVENTORY(product_id)");

            // Keep the legacy PRODUCT.quantity field as the combined all-shop stock total.
            statement.executeUpdate("CREATE TRIGGER IF NOT EXISTS STORE_INVENTORY_after_insert " +
                    "AFTER INSERT ON STORE_INVENTORY BEGIN " +
                    "UPDATE PRODUCT SET quantity = (SELECT COALESCE(SUM(quantity), 0) " +
                    "FROM STORE_INVENTORY WHERE product_id = NEW.product_id) " +
                    "WHERE product_id = NEW.product_id; END");
            statement.executeUpdate("CREATE TRIGGER IF NOT EXISTS STORE_INVENTORY_after_update " +
                    "AFTER UPDATE OF quantity ON STORE_INVENTORY BEGIN " +
                    "UPDATE PRODUCT SET quantity = (SELECT COALESCE(SUM(quantity), 0) " +
                    "FROM STORE_INVENTORY WHERE product_id = NEW.product_id) " +
                    "WHERE product_id = NEW.product_id; END");
            statement.executeUpdate("CREATE TRIGGER IF NOT EXISTS STORE_INVENTORY_after_delete " +
                    "AFTER DELETE ON STORE_INVENTORY BEGIN " +
                    "UPDATE PRODUCT SET quantity = (SELECT COALESCE(SUM(quantity), 0) " +
                    "FROM STORE_INVENTORY WHERE product_id = OLD.product_id) " +
                    "WHERE product_id = OLD.product_id; END");
        }

        try (Statement statement = connection.createStatement()) {
            int storesCreated = statement.executeUpdate(
                    "INSERT INTO STORES (store_id, store_name, location, currency) " +
                            "SELECT 'DEFAULT-STORE', 'Shop 1', 'Unspecified', 'GHS' " +
                            "WHERE NOT EXISTS (SELECT 1 FROM STORES) " +
                            "AND (EXISTS (SELECT 1 FROM PRODUCT) OR EXISTS (SELECT 1 FROM SALE))");
            if (storesCreated > 0) {
                logger.info("Created a default shop for existing inventory");
            }

            // Assign legacy stock and sales to one shop without changing their existing totals.
            statement.executeUpdate("INSERT OR IGNORE INTO STORE_INVENTORY (store_id, product_id, quantity) " +
                    "SELECT (SELECT store_id FROM STORES ORDER BY date_opened, store_id LIMIT 1), " +
                    "p.product_id, p.quantity FROM PRODUCT p " +
                    "WHERE EXISTS (SELECT 1 FROM STORES) " +
                    "AND NOT EXISTS (SELECT 1 FROM STORE_INVENTORY si WHERE si.product_id = p.product_id)");
            statement.executeUpdate("UPDATE SALE SET store_id = " +
                    "(SELECT store_id FROM STORES ORDER BY date_opened, store_id LIMIT 1) " +
                    "WHERE store_id IS NULL AND EXISTS (SELECT 1 FROM STORES)");
        }
    }

    private void repairStoresOrganizationForeignKey(Connection connection) throws SQLException {
        boolean hasOrganizationForeignKey = false;
        try (Statement statement = connection.createStatement();
             ResultSet foreignKeys = statement.executeQuery("PRAGMA foreign_key_list(STORES)")) {
            while (foreignKeys.next()) {
                if ("ORGANIZATIONS".equalsIgnoreCase(foreignKeys.getString("table"))
                        && "org_id".equalsIgnoreCase(foreignKeys.getString("from"))
                        && "org_id".equalsIgnoreCase(foreignKeys.getString("to"))) {
                    hasOrganizationForeignKey = true;
                    break;
                }
            }
        }
        if (hasOrganizationForeignKey) {
            return;
        }

        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys = OFF");
        }
        try {
            connection.setAutoCommit(false);
            try (Statement statement = connection.createStatement()) {
                statement.executeUpdate("DROP TABLE IF EXISTS STORES_NEW");
                statement.executeUpdate("CREATE TABLE STORES_NEW (" +
                        "store_name TEXT NOT NULL," +
                        "store_id TEXT NOT NULL PRIMARY KEY," +
                        "location TEXT NOT NULL," +
                        "inventory_id TEXT," +
                        "date_opened TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP," +
                        "currency TEXT NOT NULL CHECK(currency IN ('GHS', 'NGN', 'USD'))," +
                        "org_id TEXT REFERENCES ORGANIZATIONS(org_id))");
                statement.executeUpdate("INSERT INTO STORES_NEW " +
                        "(store_name, store_id, location, inventory_id, date_opened, currency, org_id) " +
                        "SELECT store_name, store_id, location, inventory_id, date_opened, currency, org_id " +
                        "FROM STORES");
                statement.executeUpdate("DROP TABLE STORES");
                statement.executeUpdate("ALTER TABLE STORES_NEW RENAME TO STORES");
            }
            connection.commit();
            logger.info("Repaired the STORES organization foreign key");
        } catch (SQLException e) {
            connection.rollback();
            throw e;
        } finally {
            connection.setAutoCommit(true);
            try (Statement statement = connection.createStatement()) {
                statement.execute("PRAGMA foreign_keys = ON");
            }
        }
    }

    private void repairSaleUserForeignKey(Connection connection) throws SQLException {
        boolean hasInvalidUserForeignKey = false;
        try (Statement statement = connection.createStatement();
             ResultSet foreignKeys = statement.executeQuery("PRAGMA foreign_key_list(SALE)")) {
            while (foreignKeys.next()) {
                if ("USERS".equalsIgnoreCase(foreignKeys.getString("table"))
                        && "user_id".equalsIgnoreCase(foreignKeys.getString("from"))
                        && !"user_id".equalsIgnoreCase(foreignKeys.getString("to"))) {
                    hasInvalidUserForeignKey = true;
                    break;
                }
            }
        }
        if (!hasInvalidUserForeignKey) {
            return;
        }

        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys = OFF");
        }
        try {
            connection.setAutoCommit(false);
            try (Statement statement = connection.createStatement()) {
                statement.executeUpdate("DROP TABLE IF EXISTS SALE_NEW");
                statement.executeUpdate("CREATE TABLE SALE_NEW (" +
                        "sale_id TEXT NOT NULL PRIMARY KEY DEFAULT (hex(randomblob(4)))," +
                        "user_id BLOB REFERENCES USERS(user_id)," +
                        "sale_date TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP," +
                        "total_amount DECIMAL(10,2) NOT NULL," +
                        "store_id TEXT REFERENCES STORES(store_id))");
                statement.executeUpdate("INSERT INTO SALE_NEW " +
                        "(sale_id, user_id, sale_date, total_amount, store_id) " +
                        "SELECT sale_id, user_id, sale_date, total_amount, store_id FROM SALE");
                statement.executeUpdate("DROP TABLE SALE");
                statement.executeUpdate("ALTER TABLE SALE_NEW RENAME TO SALE");
            }
            connection.commit();
            logger.info("Repaired the SALE user foreign key");
        } catch (SQLException e) {
            connection.rollback();
            throw e;
        } finally {
            connection.setAutoCommit(true);
            try (Statement statement = connection.createStatement()) {
                statement.execute("PRAGMA foreign_keys = ON");
            }
        }
    }

    /**
     * Migrates the user roles in the USERS table to include the MANAGER role.
     * This method checks if the USERS table exists and if it contains the CASHIER role but not the MANAGER role.
     * If so, it creates a new USERS_NEW table with the updated schema, copies the data from the old USERS table,
     * drops the old table, and renames the new table to USERS.
     *
     * @param connection The database connection to use for migration.
     * @throws SQLException If an SQL error occurs during migration.
     */
    private void migrateManagerRole(Connection connection) throws SQLException {
        String tableSql;
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT sql FROM sqlite_master WHERE type = 'table' AND name = 'USERS'");
             ResultSet resultSet = statement.executeQuery()) {
            if (!resultSet.next()) {
                return;
            }
            tableSql = resultSet.getString(1);
        }
        if (tableSql == null || !tableSql.toUpperCase().contains("CASHIER")
                || tableSql.toUpperCase().contains("MANAGER")) {
            return;
        }

        // SQLite cannot change a CHECK constraint in place, so rebuild USERS to allow MANAGER.
        // Foreign-key enforcement must be disabled before starting the table-rebuild transaction.
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys = OFF");
        }
        try {
            connection.setAutoCommit(false);
            try (Statement statement = connection.createStatement()) {
                statement.executeUpdate("DROP TABLE IF EXISTS USERS_NEW");
                statement.executeUpdate("CREATE TABLE USERS_NEW (" +
                        "user_id BLOB NOT NULL PRIMARY KEY," +
                        "first_name TEXT NOT NULL," +
                        "last_name TEXT NOT NULL," +
                        "email TEXT NOT NULL," +
                        "password TEXT NOT NULL," +
                        "role TEXT NOT NULL CHECK(role IN ('ADMIN', 'MANAGER', 'CASHIER'))," +
                        "phone_number TEXT," +
                        "is_active INTEGER NOT NULL DEFAULT 1 CHECK(is_active IN (0, 1))," +
                        "created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP," +
                        "updated_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP," +
                        "last_signed_in TEXT)");
                statement.executeUpdate("INSERT INTO USERS_NEW " +
                        "(user_id, first_name, last_name, email, password, role, phone_number, " +
                        "is_active, created_at, updated_at, last_signed_in) " +
                        "SELECT user_id, first_name, last_name, email, password, role, phone_number, " +
                        "is_active, created_at, updated_at, last_signed_in FROM USERS");
                statement.executeUpdate("DROP TABLE USERS");
                statement.executeUpdate("ALTER TABLE USERS_NEW RENAME TO USERS");
            }
            connection.commit();
            logger.info("Migrated user roles to include Manager");
        } catch (SQLException e) {
            connection.rollback();
            throw e;
        } finally {
            connection.setAutoCommit(true);
            try (Statement statement = connection.createStatement()) {
                statement.execute("PRAGMA foreign_keys = ON");
            }
        }
    }


/**
     * Ensures that a specific column exists in a given table. If the column does not exist, it executes the provided
     * SQL statement to add the column.
     *
     * @param connection The database connection to use for checking and altering the table.
     * @param table      The name of the table to check.
     * @param column     The name of the column to ensure exists.
     * @param alterSql   The SQL statement to execute if the column does not exist.
     * @throws SQLException If an SQL error occurs during the operation.
     */
    private void ensureColumn(Connection connection, String table, String column, String alterSql)
            throws SQLException {
        // SQLite has no ADD COLUMN IF NOT EXISTS; inspect the schema before applying the ALTER.
        try (Statement statement = connection.createStatement();
             ResultSet columns = statement.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (columns.next()) {
                if (column.equalsIgnoreCase(columns.getString("name"))) {
                    return;
                }
            }
        }
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate(alterSql);
            logger.info("Added missing {}.{} column", table, column);
        }
    }
}
