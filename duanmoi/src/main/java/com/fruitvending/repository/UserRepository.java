package com.fruitvending.repository;

import com.fruitvending.model.UserAccount;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.Optional;

public class UserRepository {
    private final DatabaseManager db;

    public UserRepository(DatabaseManager db) {
        this.db = db;
    }

    public Optional<UserAccount> findByUsername(String username) {
        return db.withConnection(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, username, password_hash, salt, role, created_at FROM users WHERE username = ?")) {
                ps.setString(1, username);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return Optional.of(new UserAccount(
                                rs.getLong("id"),
                                rs.getString("username"),
                                rs.getString("password_hash"),
                                rs.getString("salt"),
                                rs.getString("role"),
                                rs.getString("created_at")
                        ));
                    }
                }
            }
            return Optional.empty();
        });
    }

    public void updatePassword(String username, String newHash, String newSalt) {
        db.withConnectionVoid(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE users SET password_hash = ?, salt = ? WHERE username = ?")) {
                ps.setString(1, newHash);
                ps.setString(2, newSalt);
                ps.setString(3, username);
                ps.executeUpdate();
            }
        });
    }
}
