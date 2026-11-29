package com.fruitvending;

import com.fruitvending.config.AppConstants;
import com.fruitvending.repository.ConfigRepository;
import com.fruitvending.repository.DatabaseManager;
import com.fruitvending.repository.InventoryLogRepository;
import com.fruitvending.repository.UserRepository;
import com.fruitvending.service.AuthService;
import com.fruitvending.service.InventoryService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class AuthAndInventoryTest {

    @TempDir
    Path tempDir;

    private DatabaseManager db;
    private AuthService authService;
    private InventoryService inventoryService;

    @BeforeEach
    void setup() {
        db = new DatabaseManager(tempDir.resolve("auth-inv-test.db").toString());
        authService = new AuthService(new UserRepository(db));
        inventoryService = new InventoryService(new ConfigRepository(db), new InventoryLogRepository(db));
    }

    @AfterEach
    void teardown() {
        db.close();
    }

    @Test
    void defaultAdminLoginLogoutAndChangePasswordWork() {
        assertThrows(SecurityException.class, () -> authService.login("admin", "wrong"));

        var session = authService.login(AppConstants.DEFAULT_ADMIN_USERNAME, AppConstants.DEFAULT_ADMIN_PASSWORD);
        assertTrue(authService.validateToken(session.token()).isPresent());

        authService.changePassword("admin", AppConstants.DEFAULT_ADMIN_PASSWORD, "newpass123");
        assertThrows(SecurityException.class, () -> authService.login("admin", AppConstants.DEFAULT_ADMIN_PASSWORD));
        assertNotNull(authService.login("admin", "newpass123").token());

        authService.logout(session.token());
        assertTrue(authService.validateToken(session.token()).isEmpty());
    }

    @Test
    void fillStockEnforcesMaxCapacityOfThree() {
        assertEquals(3, inventoryService.getProductConfig().getMaxCapacity());
        assertThrows(IllegalArgumentException.class, () -> inventoryService.fillStock(4, "overfill", "admin"));

        assertEquals(0, inventoryService.fillStock(0, "empty", "admin"));
        assertEquals(3, inventoryService.fillStock(3, "refill", "admin"));
        assertEquals(2, inventoryService.getRecentLogs(10).size());
    }
}
