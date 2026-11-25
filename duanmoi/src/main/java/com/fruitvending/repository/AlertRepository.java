package com.fruitvending.repository;

import com.fruitvending.model.AlertRecord;
import com.fruitvending.model.AlertSeverity;
import com.fruitvending.model.AlertType;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public class AlertRepository {
    private final DatabaseManager db;

    public AlertRepository(DatabaseManager db) {
        this.db = db;
    }

    public AlertRecord insert(AlertType type, AlertSeverity severity, String message, String createdAt) {
        return db.withConnection(conn -> {
            AlertRecord record = new AlertRecord(0, type, severity, message, false, createdAt);
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO alerts(alert_type, severity, message, acknowledged, created_at) VALUES (?, ?, ?, 0, ?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, type.name());
                ps.setString(2, severity.name());
                ps.setString(3, message);
                ps.setString(4, createdAt);
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) {
                        record.setId(keys.getLong(1));
                    }
                }
            }
            return record;
        });
    }

    public List<AlertRecord> findRecent(int limit) {
        return db.withConnection(conn -> {
            List<AlertRecord> list = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, alert_type, severity, message, acknowledged, created_at FROM alerts ORDER BY id DESC LIMIT ?")) {
                ps.setInt(1, limit);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        list.add(mapRow(rs));
                    }
                }
            }
            return list;
        });
    }

    public int countUnread() {
        return db.withConnection(conn -> {
            try (PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM alerts WHERE acknowledged = 0");
                 ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        });
    }

    public void acknowledge(long id) {
        db.withConnectionVoid(conn -> {
            try (PreparedStatement ps = conn.prepareStatement("UPDATE alerts SET acknowledged = 1 WHERE id = ?")) {
                ps.setLong(1, id);
                ps.executeUpdate();
            }
        });
    }

    public void acknowledgeAll() {
        db.withConnectionVoid(conn -> {
            try (PreparedStatement ps = conn.prepareStatement("UPDATE alerts SET acknowledged = 1 WHERE acknowledged = 0")) {
                ps.executeUpdate();
            }
        });
    }

    private AlertRecord mapRow(ResultSet rs) throws SQLException {
        return new AlertRecord(
                rs.getLong("id"),
                AlertType.valueOf(rs.getString("alert_type")),
                AlertSeverity.valueOf(rs.getString("severity")),
                rs.getString("message"),
                rs.getInt("acknowledged") == 1,
                rs.getString("created_at")
        );
    }
}
