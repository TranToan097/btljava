package com.fruitvending.repository;

import com.fruitvending.model.InventoryLog;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public class InventoryLogRepository {
    private final DatabaseManager db;

    public InventoryLogRepository(DatabaseManager db) {
        this.db = db;
    }

    public InventoryLog insert(int delta, int stockBefore, int stockAfter, String reason, String actor, String createdAt) {
        return db.withConnection(conn -> {
            InventoryLog log = new InventoryLog(0, delta, stockBefore, stockAfter, reason, actor, createdAt);
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO inventory_logs(delta, stock_before, stock_after, reason, actor, created_at) VALUES (?, ?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                ps.setInt(1, delta);
                ps.setInt(2, stockBefore);
                ps.setInt(3, stockAfter);
                ps.setString(4, reason);
                ps.setString(5, actor);
                ps.setString(6, createdAt);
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

    public List<InventoryLog> findRecent(int limit) {
        return db.withConnection(conn -> {
            List<InventoryLog> list = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, delta, stock_before, stock_after, reason, actor, created_at FROM inventory_logs ORDER BY id DESC LIMIT ?")) {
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

    private InventoryLog mapRow(ResultSet rs) throws SQLException {
        return new InventoryLog(
                rs.getLong("id"),
                rs.getInt("delta"),
                rs.getInt("stock_before"),
                rs.getInt("stock_after"),
                rs.getString("reason"),
                rs.getString("actor"),
                rs.getString("created_at")
        );
    }
}
