package com.fruitvending.repository;

import com.fruitvending.model.EnvironmentLog;
import com.fruitvending.model.FanMode;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

public class EnvironmentLogRepository {
    private final DatabaseManager db;

    public EnvironmentLogRepository(DatabaseManager db) {
        this.db = db;
    }

    public EnvironmentLog insert(double temperature, double humidity, FanMode fanMode, int fanPwm, String recordedAt) {
        return db.withConnection(conn -> {
            EnvironmentLog log = new EnvironmentLog(0, temperature, humidity, fanMode, fanPwm, recordedAt);
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO environment_logs(temperature, humidity, fan_mode, fan_pwm, recorded_at) VALUES (?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                ps.setDouble(1, temperature);
                ps.setDouble(2, humidity);
                ps.setString(3, fanMode.name());
                ps.setInt(4, fanPwm);
                ps.setString(5, recordedAt);
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) {
                        log.setId(keys.getLong(1));
                    }
                }
            }
            return log;
        });
    }

    public List<EnvironmentLog> findSinceHours(int hours, int limit) {
        String cutoff = Instant.now().minus(hours, ChronoUnit.HOURS).toString();
        return db.withConnection(conn -> {
            List<EnvironmentLog> list = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, temperature, humidity, fan_mode, fan_pwm, recorded_at " +
                            "FROM environment_logs WHERE recorded_at >= ? ORDER BY id DESC LIMIT ?")) {
                ps.setString(1, cutoff);
                ps.setInt(2, limit);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        list.add(mapRow(rs));
                    }
                }
            }
            return list;
        });
    }

    private EnvironmentLog mapRow(ResultSet rs) throws SQLException {
        return new EnvironmentLog(
                rs.getLong("id"),
                rs.getDouble("temperature"),
                rs.getDouble("humidity"),
                FanMode.valueOf(rs.getString("fan_mode")),
                rs.getInt("fan_pwm"),
                rs.getString("recorded_at")
        );
    }
}
