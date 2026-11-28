package com.fruitvending.repository;

import com.fruitvending.model.Order;
import com.fruitvending.model.OrderStatus;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class OrderRepository {
    private final DatabaseManager db;

    public OrderRepository(DatabaseManager db) {
        this.db = db;
    }

    public Order insert(Order order) {
        return db.withConnection(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO orders(order_code, quantity, delivered_qty, unit_price, total_amount, payment_provider, status, created_at, paid_at, completed_at, note) " +
                            "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, order.getOrderCode());
                ps.setInt(2, order.getQuantity());
                ps.setInt(3, order.getDeliveredQty());
                ps.setInt(4, order.getUnitPrice());
                ps.setInt(5, order.getTotalAmount());
                ps.setString(6, order.getPaymentProvider());
                ps.setString(7, order.getStatus().name());
                ps.setString(8, order.getCreatedAt());
                ps.setString(9, order.getPaidAt());
                ps.setString(10, order.getCompletedAt());
                ps.setString(11, order.getNote());
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) {
                        order.setId(keys.getLong(1));
                    }
                }
            }
            return order;
        });
    }

    public void update(Order order) {
        db.withConnectionVoid(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE orders SET delivered_qty = ?, status = ?, paid_at = ?, completed_at = ?, note = ? WHERE order_code = ?")) {
                ps.setInt(1, order.getDeliveredQty());
                ps.setString(2, order.getStatus().name());
                ps.setString(3, order.getPaidAt());
                ps.setString(4, order.getCompletedAt());
                ps.setString(5, order.getNote());
                ps.setString(6, order.getOrderCode());
                ps.executeUpdate();
            }
        });
    }

    public Optional<Order> findByCode(String orderCode) {
        return db.withConnection(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT * FROM orders WHERE order_code = ?")) {
                ps.setString(1, orderCode);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return Optional.of(mapRow(rs));
                    }
                }
            }
            return Optional.empty();
        });
    }

    public List<Order> findRecent(int limit) {
        return db.withConnection(conn -> {
            List<Order> list = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT * FROM orders ORDER BY id DESC LIMIT ?")) {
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

    public int sumCompletedRevenueToday(String utcDatePrefix) {
        return db.withConnection(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT COALESCE(SUM(delivered_qty * unit_price), 0) FROM orders " +
                            "WHERE status IN ('COMPLETED', 'PARTIAL_ERROR') AND created_at LIKE ?")) {
                ps.setString(1, utcDatePrefix + "%");
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? rs.getInt(1) : 0;
                }
            }
        });
    }

    public int countCompletedOrdersToday(String utcDatePrefix) {
        return db.withConnection(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT COUNT(*) FROM orders WHERE status IN ('COMPLETED', 'PARTIAL_ERROR') AND created_at LIKE ?")) {
                ps.setString(1, utcDatePrefix + "%");
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? rs.getInt(1) : 0;
                }
            }
        });
    }

    private Order mapRow(ResultSet rs) throws SQLException {
        Order o = new Order();
        o.setId(rs.getLong("id"));
        o.setOrderCode(rs.getString("order_code"));
        o.setQuantity(rs.getInt("quantity"));
        o.setDeliveredQty(rs.getInt("delivered_qty"));
        o.setUnitPrice(rs.getInt("unit_price"));
        o.setTotalAmount(rs.getInt("total_amount"));
        o.setPaymentProvider(rs.getString("payment_provider"));
        o.setStatus(OrderStatus.valueOf(rs.getString("status")));
        o.setCreatedAt(rs.getString("created_at"));
        o.setPaidAt(rs.getString("paid_at"));
        o.setCompletedAt(rs.getString("completed_at"));
        o.setNote(rs.getString("note"));
        return o;
    }
}
