package com.fruitvending.service;

import com.fruitvending.config.AppConstants;
import com.fruitvending.config.PasswordUtil;
import com.fruitvending.model.UserAccount;
import com.fruitvending.repository.UserRepository;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class AuthService {
    private final UserRepository userRepository;
    private final Map<String, SessionInfo> activeSessions = new ConcurrentHashMap<>();

    public AuthService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public LoginResult login(String username, String password) {
        if (username == null || password == null) {
            throw new IllegalArgumentException("Thieu ten dang nhap hoac mat khau");
        }
        UserAccount user = userRepository.findByUsername(username.trim())
                .orElseThrow(() -> new SecurityException("Sai ten dang nhap hoac mat khau"));

        if (!PasswordUtil.verify(password, user.getSalt(), user.getPasswordHash())) {
            throw new SecurityException("Sai ten dang nhap hoac mat khau");
        }

        String token = UUID.randomUUID().toString();
        Instant expiresAt = Instant.now().plus(AppConstants.ADMIN_SESSION_TTL_HOURS, ChronoUnit.HOURS);
        SessionInfo session = new SessionInfo(token, user.getUsername(), user.getRole(), expiresAt);
        activeSessions.put(token, session);
        return new LoginResult(token, user.getUsername(), user.getRole(), expiresAt.toString());
    }

    public Optional<SessionInfo> validateToken(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        SessionInfo session = activeSessions.get(token);
        if (session == null) {
            return Optional.empty();
        }
        if (Instant.now().isAfter(session.expiresAt())) {
            activeSessions.remove(token);
            return Optional.empty();
        }
        return Optional.of(session);
    }

    public void logout(String token) {
        if (token != null) {
            activeSessions.remove(token);
        }
    }

    public void changePassword(String username, String oldPassword, String newPassword) {
        if (newPassword == null || newPassword.length() < 6) {
            throw new IllegalArgumentException("Mat khau moi phai co it nhat 6 ky tu");
        }
        UserAccount user = userRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalStateException("Khong tim thay tai khoan"));
        if (!PasswordUtil.verify(oldPassword, user.getSalt(), user.getPasswordHash())) {
            throw new SecurityException("Mat khau cu khong chinh xac");
        }
        String newSalt = PasswordUtil.generateSalt();
        String newHash = PasswordUtil.hashPassword(newPassword, newSalt);
        userRepository.updatePassword(username, newHash, newSalt);
    }

    public record SessionInfo(String token, String username, String role, Instant expiresAt) {
    }

    public record LoginResult(String token, String username, String role, String expiresAt) {
    }
}
