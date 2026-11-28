package com.fruitvending.repository;

import com.fruitvending.config.AppConstants;
import com.fruitvending.config.AppConstants.ConfigKeys;
import com.fruitvending.config.PasswordUtil;
import com.fruitvending.model.FanMode;
import com.fruitvending.model.PayOsMode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Quan ly ket noi SQLite cuc bo, khoi tao schema 6 bang va seed du lieu mac dinh.
 */
public class DatabaseManager implements AutoCloseable {
    private final String jdbcUrl;
    private Connection sharedConnection;

    public DatabaseManager(String dbPath) {
        if (":memory:".equals(dbPath)) {
            this.jdbcUrl = "jdbc:sqlite::memory:";
        } else {
            Path path = Path.of(dbPath).toAbsolutePath();
            if (path.getParent() != null) {
                try {
                    Files.createDirectories(path.getParent());
                } catch (IOException e) {
                    throw new IllegalStateException("Khong the tao thu muc du lieu SQLite: " + path.getParent(), e);
                }
            }
            this.jdbcUrl = "jdbc:sqlite:" + path;
        }
        initialize();
    }

    public synchronized Connection getConnection() throws SQLException {
        if (sharedConnection == null || sharedConnection.isClosed()) {
            sharedConnection = DriverManager.getConnection(jdbcUrl);
            try (Statement st = sharedConnection.createStatement()) {
                st.execute("PRAGMA journal_mode=WAL");
                st.execute("PRAGMA busy_timeout=5000");
                st.execute("PRAGMA foreign_keys=ON");
            }
        }
        return sharedConnection;
    }

    public synchronized <T> T withConnection(SqlFunction<Connection, T> action) {
        try {
            return action.apply(getConnection());
        } catch (SQLException e) {
            throw new IllegalStateException("Loi thao tac co so du lieu SQLite: " + e.getMessage(), e);
        }
    }

    public synchronized void withConnectionVoid(SqlConsumer<Connection> action) {
        withConnection(conn -> {
            action.accept(conn);
            return null;
        });
    }

    private void initialize() {
        withConnectionVoid(conn -> {
            createTables(conn);
            seedDefaultAdmin(conn);
            seedDefaultConfigs(conn);
        });
    }

    private void createTables(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute("""
                CREATE TABLE IF NOT EXISTS users (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    username TEXT NOT NULL UNIQUE,
                    password_hash TEXT NOT NULL,
                    salt TEXT NOT NULL,
                    role TEXT NOT NULL,
                    created_at TEXT NOT NULL
                )
                """);

            st.execute("""
                CREATE TABLE IF NOT EXISTS machine_config (
                    config_key TEXT PRIMARY KEY,
                    config_value TEXT NOT NULL,
                    updated_at TEXT NOT NULL
                )
                """);

            st.execute("""
                CREATE TABLE IF NOT EXISTS orders (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    order_code TEXT NOT NULL UNIQUE,
                    quantity INTEGER NOT NULL,
                    delivered_qty INTEGER NOT NULL,
                    unit_price INTEGER NOT NULL,
                    total_amount INTEGER NOT NULL,
                    payment_provider TEXT NOT NULL,
                    status TEXT NOT NULL,
                    created_at TEXT NOT NULL,
                    paid_at TEXT,
                    completed_at TEXT,
                    note TEXT
                )
                """);

            st.execute("""
                CREATE TABLE IF NOT EXISTS environment_logs (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    temperature REAL NOT NULL,
                    humidity REAL NOT NULL,
                    fan_mode TEXT NOT NULL,
                    fan_pwm INTEGER NOT NULL,
                    recorded_at TEXT NOT NULL
                )
                """);

            st.execute("""
                CREATE TABLE IF NOT EXISTS alerts (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    alert_type TEXT NOT NULL,
                    severity TEXT NOT NULL,
                    message TEXT NOT NULL,
                    acknowledged INTEGER NOT NULL DEFAULT 0,
                    created_at TEXT NOT NULL
                )
                """);

            st.execute("""
                CREATE TABLE IF NOT EXISTS inventory_logs (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    delta INTEGER NOT NULL,
                    stock_before INTEGER NOT NULL,
                    stock_after INTEGER NOT NULL,
                    reason TEXT NOT NULL,
                    actor TEXT NOT NULL,
                    created_at TEXT NOT NULL
                )
                """);

            st.execute("CREATE INDEX IF NOT EXISTS idx_env_recorded_at ON environment_logs(recorded_at)");
            st.execute("CREATE INDEX IF NOT EXISTS idx_orders_created_at ON orders(created_at)");
            st.execute("CREATE INDEX IF NOT EXISTS idx_alerts_created_at ON alerts(created_at)");
        }
    }

    private void seedDefaultAdmin(Connection conn) throws SQLException {
        try (PreparedStatement countStmt = conn.prepareStatement("SELECT COUNT(*) FROM users");
             ResultSet rs = countStmt.executeQuery()) {
            if (rs.next() && rs.getInt(1) == 0) {
                String salt = PasswordUtil.generateSalt();
                String hash = PasswordUtil.hashPassword(AppConstants.DEFAULT_ADMIN_PASSWORD, salt);
                try (PreparedStatement insertStmt = conn.prepareStatement(
                        "INSERT INTO users(username, password_hash, salt, role, created_at) VALUES (?, ?, ?, ?, ?)")) {
                    insertStmt.setString(1, AppConstants.DEFAULT_ADMIN_USERNAME);
                    insertStmt.setString(2, hash);
                    insertStmt.setString(3, salt);
                    insertStmt.setString(4, "ADMIN");
                    insertStmt.setString(5, Instant.now().toString());
                    insertStmt.executeUpdate();
                }
            }
        }
    }

    private void seedDefaultConfigs(Connection conn) throws SQLException {
        Map<String, String> defaults = new LinkedHashMap<>();
        defaults.put(ConfigKeys.PRODUCT_NAME, AppConstants.DEFAULT_PRODUCT_NAME);
        defaults.put(ConfigKeys.UNIT_PRICE, String.valueOf(AppConstants.DEFAULT_UNIT_PRICE_VND));
        defaults.put(ConfigKeys.MAX_CAPACITY, String.valueOf(AppConstants.DEFAULT_MAX_CAPACITY));
        defaults.put(ConfigKeys.CURRENT_STOCK, String.valueOf(AppConstants.DEFAULT_INITIAL_STOCK));
        defaults.put(ConfigKeys.LASER_TIMEOUT_MS, String.valueOf(AppConstants.DEFAULT_LASER_TIMEOUT_MS));
        defaults.put(ConfigKeys.DISPENSE_MAX_RETRY, String.valueOf(AppConstants.DEFAULT_DISPENSE_MAX_RETRY));

        defaults.put(ConfigKeys.AUTO_TEMP_MIN, String.valueOf(AppConstants.DEFAULT_AUTO_TEMP_MIN));
        defaults.put(ConfigKeys.AUTO_TEMP_MAX, String.valueOf(AppConstants.DEFAULT_AUTO_TEMP_MAX));
        defaults.put(ConfigKeys.FAN_MIN_PWM, String.valueOf(AppConstants.DEFAULT_FAN_MIN_PWM));
        defaults.put(ConfigKeys.FAN_MAX_PWM, String.valueOf(AppConstants.DEFAULT_FAN_MAX_PWM));
        defaults.put(ConfigKeys.FAN_MODE, FanMode.AUTO.name());
        defaults.put(ConfigKeys.MANUAL_FAN_PWM, String.valueOf(AppConstants.DEFAULT_MANUAL_FAN_PWM));
        defaults.put(ConfigKeys.ALERT_TEMP_MAX, String.valueOf(AppConstants.DEFAULT_ALERT_TEMP_MAX));
        defaults.put(ConfigKeys.ENV_LOG_INTERVAL_SEC, String.valueOf(AppConstants.DEFAULT_ENV_LOG_INTERVAL_SECONDS));

        defaults.put(ConfigKeys.SERIAL_PORT, "");

        defaults.put(ConfigKeys.SERVO1_OPEN_ANGLE, String.valueOf(AppConstants.DEFAULT_SERVO1_OPEN_ANGLE));
        defaults.put(ConfigKeys.SERVO1_CLAMP_ANGLE, String.valueOf(AppConstants.DEFAULT_SERVO1_CLAMP_ANGLE));
        defaults.put(ConfigKeys.SERVO2_OPEN_ANGLE, String.valueOf(AppConstants.DEFAULT_SERVO2_OPEN_ANGLE));
        defaults.put(ConfigKeys.SERVO2_CLAMP_ANGLE, String.valueOf(AppConstants.DEFAULT_SERVO2_CLAMP_ANGLE));
        defaults.put(ConfigKeys.SERVO3_STOP_US, String.valueOf(AppConstants.DEFAULT_SERVO3_STOP_US));
        defaults.put(ConfigKeys.SERVO3_PUSH_PULSE_US, String.valueOf(AppConstants.DEFAULT_SERVO3_PUSH_PULSE_US));
        defaults.put(ConfigKeys.SERVO3_PUSH_DURATION_MS, String.valueOf(AppConstants.DEFAULT_SERVO3_PUSH_DURATION_MS));
        defaults.put(ConfigKeys.SERVO3_RETRACT_PULSE_US, String.valueOf(AppConstants.DEFAULT_SERVO3_RETRACT_PULSE_US));
        defaults.put(ConfigKeys.SERVO3_RETRACT_DURATION_MS, String.valueOf(AppConstants.DEFAULT_SERVO3_RETRACT_DURATION_MS));
        defaults.put(ConfigKeys.LASER_ENABLED, String.valueOf(AppConstants.DEFAULT_LASER_ENABLED));

        defaults.put(ConfigKeys.PAYOS_MODE, PayOsMode.MOCK.name());
        defaults.put(ConfigKeys.PAYOS_CLIENT_ID, "");
        defaults.put(ConfigKeys.PAYOS_API_KEY, "");
        defaults.put(ConfigKeys.PAYOS_CHECKSUM_KEY, "");

        try (Statement st = conn.createStatement()) {
            st.executeUpdate("DELETE FROM machine_config WHERE config_key = 'hardware_mode'");
        }

        String now = Instant.now().toString();
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT OR IGNORE INTO machine_config(config_key, config_value, updated_at) VALUES (?, ?, ?)")) {
            for (Map.Entry<String, String> entry : defaults.entrySet()) {
                ps.setString(1, entry.getKey());
                ps.setString(2, entry.getValue());
                ps.setString(3, now);
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    @Override
    public synchronized void close() {
        if (sharedConnection != null) {
            try {
                sharedConnection.close();
            } catch (SQLException ignored) {
            }
        }
    }

    @FunctionalInterface
    public interface SqlFunction<T, R> {
        R apply(T t) throws SQLException;
    }

    @FunctionalInterface
    public interface SqlConsumer<T> {
        void accept(T t) throws SQLException;
    }
}
