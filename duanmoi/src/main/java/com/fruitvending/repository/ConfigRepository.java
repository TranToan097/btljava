package com.fruitvending.repository;

import com.fruitvending.config.AppConstants;
import com.fruitvending.config.AppConstants.ConfigKeys;
import com.fruitvending.model.CoolingConfig;
import com.fruitvending.model.FanMode;
import com.fruitvending.model.PayOsConfig;
import com.fruitvending.model.PayOsMode;
import com.fruitvending.model.ProductConfig;
import com.fruitvending.model.ServoConfig;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

public class ConfigRepository {
    private final DatabaseManager db;

    public ConfigRepository(DatabaseManager db) {
        this.db = db;
    }

    public String get(String key, String fallback) {
        return db.withConnection(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT config_value FROM machine_config WHERE config_key = ?")) {
                ps.setString(1, key);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return rs.getString(1);
                    }
                }
            }
            return fallback;
        });
    }

    public int getInt(String key, int fallback) {
        String val = get(key, null);
        if (val == null || val.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(val.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    public double getDouble(String key, double fallback) {
        String val = get(key, null);
        if (val == null || val.isBlank()) {
            return fallback;
        }
        try {
            return Double.parseDouble(val.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    public boolean getBoolean(String key, boolean fallback) {
        String val = get(key, null);
        if (val == null || val.isBlank()) {
            return fallback;
        }
        if ("true".equalsIgnoreCase(val.trim())) return true;
        if ("false".equalsIgnoreCase(val.trim())) return false;
        return fallback;
    }

    public void set(String key, String value) {
        db.withConnectionVoid(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO machine_config(config_key, config_value, updated_at) VALUES (?, ?, ?) " +
                            "ON CONFLICT(config_key) DO UPDATE SET config_value = excluded.config_value, updated_at = excluded.updated_at")) {
                ps.setString(1, key);
                ps.setString(2, value == null ? "" : value);
                ps.setString(3, Instant.now().toString());
                ps.executeUpdate();
            }
        });
    }

    public void setAll(Map<String, String> values) {
        String now = Instant.now().toString();
        db.withConnectionVoid(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO machine_config(config_key, config_value, updated_at) VALUES (?, ?, ?) " +
                            "ON CONFLICT(config_key) DO UPDATE SET config_value = excluded.config_value, updated_at = excluded.updated_at")) {
                for (Map.Entry<String, String> entry : values.entrySet()) {
                    ps.setString(1, entry.getKey());
                    ps.setString(2, entry.getValue() == null ? "" : entry.getValue());
                    ps.setString(3, now);
                    ps.addBatch();
                }
                ps.executeBatch();
            }
        });
    }

    public ProductConfig getProductConfig() {
        return new ProductConfig(
                get(ConfigKeys.PRODUCT_NAME, AppConstants.DEFAULT_PRODUCT_NAME),
                getInt(ConfigKeys.UNIT_PRICE, AppConstants.DEFAULT_UNIT_PRICE_VND),
                getInt(ConfigKeys.MAX_CAPACITY, AppConstants.DEFAULT_MAX_CAPACITY),
                getInt(ConfigKeys.LASER_TIMEOUT_MS, AppConstants.DEFAULT_LASER_TIMEOUT_MS),
                getInt(ConfigKeys.DISPENSE_MAX_RETRY, AppConstants.DEFAULT_DISPENSE_MAX_RETRY)
        );
    }

    public void saveProductConfig(ProductConfig config) {
        Map<String, String> updates = new LinkedHashMap<>();
        updates.put(ConfigKeys.PRODUCT_NAME, config.getProductName());
        updates.put(ConfigKeys.UNIT_PRICE, String.valueOf(config.getUnitPrice()));
        updates.put(ConfigKeys.MAX_CAPACITY, String.valueOf(config.getMaxCapacity()));
        updates.put(ConfigKeys.LASER_TIMEOUT_MS, String.valueOf(config.getLaserTimeoutMs()));
        updates.put(ConfigKeys.DISPENSE_MAX_RETRY, String.valueOf(config.getDispenseMaxRetry()));
        setAll(updates);
    }

    public int getCurrentStock() {
        return getInt(ConfigKeys.CURRENT_STOCK, AppConstants.DEFAULT_INITIAL_STOCK);
    }

    public void setCurrentStock(int stock) {
        set(ConfigKeys.CURRENT_STOCK, String.valueOf(stock));
    }

    public CoolingConfig getCoolingConfig() {
        FanMode mode = FanMode.AUTO;
        try {
            mode = FanMode.valueOf(get(ConfigKeys.FAN_MODE, FanMode.AUTO.name()));
        } catch (IllegalArgumentException ignored) {
        }
        return new CoolingConfig(
                mode,
                getInt(ConfigKeys.MANUAL_FAN_PWM, AppConstants.DEFAULT_MANUAL_FAN_PWM),
                getDouble(ConfigKeys.AUTO_TEMP_MIN, AppConstants.DEFAULT_AUTO_TEMP_MIN),
                getDouble(ConfigKeys.AUTO_TEMP_MAX, AppConstants.DEFAULT_AUTO_TEMP_MAX),
                getInt(ConfigKeys.FAN_MIN_PWM, AppConstants.DEFAULT_FAN_MIN_PWM),
                getInt(ConfigKeys.FAN_MAX_PWM, AppConstants.DEFAULT_FAN_MAX_PWM),
                getDouble(ConfigKeys.ALERT_TEMP_MAX, AppConstants.DEFAULT_ALERT_TEMP_MAX),
                getInt(ConfigKeys.ENV_LOG_INTERVAL_SEC, AppConstants.DEFAULT_ENV_LOG_INTERVAL_SECONDS)
        );
    }

    public void saveCoolingConfig(CoolingConfig cfg) {
        Map<String, String> updates = new LinkedHashMap<>();
        updates.put(ConfigKeys.FAN_MODE, cfg.getFanMode().name());
        updates.put(ConfigKeys.MANUAL_FAN_PWM, String.valueOf(cfg.getManualFanPwm()));
        updates.put(ConfigKeys.AUTO_TEMP_MIN, String.valueOf(cfg.getAutoTempMin()));
        updates.put(ConfigKeys.AUTO_TEMP_MAX, String.valueOf(cfg.getAutoTempMax()));
        updates.put(ConfigKeys.FAN_MIN_PWM, String.valueOf(cfg.getFanMinPwm()));
        updates.put(ConfigKeys.FAN_MAX_PWM, String.valueOf(cfg.getFanMaxPwm()));
        updates.put(ConfigKeys.ALERT_TEMP_MAX, String.valueOf(cfg.getAlertTempMax()));
        updates.put(ConfigKeys.ENV_LOG_INTERVAL_SEC, String.valueOf(cfg.getEnvLogIntervalSec()));
        setAll(updates);
    }

    public String getSerialPort() {
        return get(ConfigKeys.SERIAL_PORT, "");
    }

    public void setSerialPort(String serialPort) {
        set(ConfigKeys.SERIAL_PORT, serialPort == null ? "" : serialPort.trim());
    }

    public ServoConfig getServoConfig() {
        return new ServoConfig(
                getInt(ConfigKeys.SERVO1_OPEN_ANGLE, AppConstants.DEFAULT_SERVO1_OPEN_ANGLE),
                getInt(ConfigKeys.SERVO1_CLAMP_ANGLE, AppConstants.DEFAULT_SERVO1_CLAMP_ANGLE),
                getInt(ConfigKeys.SERVO2_OPEN_ANGLE, AppConstants.DEFAULT_SERVO2_OPEN_ANGLE),
                getInt(ConfigKeys.SERVO2_CLAMP_ANGLE, AppConstants.DEFAULT_SERVO2_CLAMP_ANGLE),
                getInt(ConfigKeys.SERVO3_STOP_US, AppConstants.DEFAULT_SERVO3_STOP_US),
                getInt(ConfigKeys.SERVO3_PUSH_PULSE_US, AppConstants.DEFAULT_SERVO3_PUSH_PULSE_US),
                getInt(ConfigKeys.SERVO3_PUSH_DURATION_MS, AppConstants.DEFAULT_SERVO3_PUSH_DURATION_MS),
                getInt(ConfigKeys.SERVO3_RETRACT_PULSE_US, AppConstants.DEFAULT_SERVO3_RETRACT_PULSE_US),
                getInt(ConfigKeys.SERVO3_RETRACT_DURATION_MS, AppConstants.DEFAULT_SERVO3_RETRACT_DURATION_MS),
                getBoolean(ConfigKeys.LASER_ENABLED, AppConstants.DEFAULT_LASER_ENABLED)
        );
    }

    public void saveServoConfig(ServoConfig cfg) {
        Map<String, String> updates = new LinkedHashMap<>();
        updates.put(ConfigKeys.SERVO1_OPEN_ANGLE, String.valueOf(cfg.getServo1OpenAngle()));
        updates.put(ConfigKeys.SERVO1_CLAMP_ANGLE, String.valueOf(cfg.getServo1ClampAngle()));
        updates.put(ConfigKeys.SERVO2_OPEN_ANGLE, String.valueOf(cfg.getServo2OpenAngle()));
        updates.put(ConfigKeys.SERVO2_CLAMP_ANGLE, String.valueOf(cfg.getServo2ClampAngle()));
        updates.put(ConfigKeys.SERVO3_STOP_US, String.valueOf(cfg.getServo3StopUs()));
        updates.put(ConfigKeys.SERVO3_PUSH_PULSE_US, String.valueOf(cfg.getServo3PushPulseUs()));
        updates.put(ConfigKeys.SERVO3_PUSH_DURATION_MS, String.valueOf(cfg.getServo3PushDurationMs()));
        updates.put(ConfigKeys.SERVO3_RETRACT_PULSE_US, String.valueOf(cfg.getServo3RetractPulseUs()));
        updates.put(ConfigKeys.SERVO3_RETRACT_DURATION_MS, String.valueOf(cfg.getServo3RetractDurationMs()));
        updates.put(ConfigKeys.LASER_ENABLED, String.valueOf(cfg.isLaserEnabled()));
        setAll(updates);
    }

    public PayOsConfig getPayOsConfig() {
        PayOsMode mode = PayOsMode.MOCK;
        try {
            mode = PayOsMode.valueOf(get(ConfigKeys.PAYOS_MODE, PayOsMode.MOCK.name()));
        } catch (IllegalArgumentException ignored) {
        }
        return new PayOsConfig(
                mode,
                get(ConfigKeys.PAYOS_CLIENT_ID, ""),
                get(ConfigKeys.PAYOS_API_KEY, ""),
                get(ConfigKeys.PAYOS_CHECKSUM_KEY, "")
        );
    }

    public void savePayOsConfig(PayOsConfig cfg) {
        Map<String, String> updates = new LinkedHashMap<>();
        updates.put(ConfigKeys.PAYOS_MODE, cfg.getMode().name());
        if (cfg.getClientId() != null) {
            updates.put(ConfigKeys.PAYOS_CLIENT_ID, cfg.getClientId());
        }
        if (cfg.getApiKey() != null) {
            updates.put(ConfigKeys.PAYOS_API_KEY, cfg.getApiKey());
        }
        if (cfg.getChecksumKey() != null) {
            updates.put(ConfigKeys.PAYOS_CHECKSUM_KEY, cfg.getChecksumKey());
        }
        setAll(updates);
    }
}
