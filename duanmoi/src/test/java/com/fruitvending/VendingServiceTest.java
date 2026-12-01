package com.fruitvending;

import com.fruitvending.config.AppConstants;
import com.fruitvending.hardware.Esp32Manager;
import com.fruitvending.model.AlertType;
import com.fruitvending.model.MachineState;
import com.fruitvending.model.Order;
import com.fruitvending.model.OrderStatus;
import com.fruitvending.model.ServoConfig;
import com.fruitvending.model.ServoTarget;
import com.fruitvending.payment.PaymentGatewayManager;
import com.fruitvending.repository.AlertRepository;
import com.fruitvending.repository.ConfigRepository;
import com.fruitvending.repository.DatabaseManager;
import com.fruitvending.repository.InventoryLogRepository;
import com.fruitvending.repository.OrderRepository;
import com.fruitvending.service.AlertService;
import com.fruitvending.service.InventoryService;
import com.fruitvending.service.VendingService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

class VendingServiceTest {

    @TempDir
    Path tempDir;

    private DatabaseManager db;
    private ConfigRepository configRepo;
    private FakeEsp32Gateway fakeEsp32;
    private Esp32Manager esp32Manager;
    private InventoryService inventoryService;
    private OrderRepository orderRepo;
    private AlertService alertService;
    private VendingService vendingService;

    @BeforeEach
    void setup() {
        db = new DatabaseManager(tempDir.resolve("vending-test.db").toString());
        configRepo = new ConfigRepository(db);
        orderRepo = new OrderRepository(db);
        AlertRepository alertRepo = new AlertRepository(db);
        InventoryLogRepository invRepo = new InventoryLogRepository(db);

        fakeEsp32 = new FakeEsp32Gateway();
        esp32Manager = new Esp32Manager(configRepo, fakeEsp32);
        esp32Manager.start();

        PaymentGatewayManager paymentManager = new PaymentGatewayManager(configRepo);
        alertService = new AlertService(alertRepo, (t, d) -> {});
        inventoryService = new InventoryService(configRepo, invRepo);
        vendingService = new VendingService(inventoryService, configRepo, orderRepo, paymentManager, esp32Manager, alertService, (t, d) -> {});
    }

    @AfterEach
    void teardown() {
        vendingService.close();
        esp32Manager.close();
        db.close();
    }

    @Test
    void startsDisconnectedWithNoTelemetryWhenNoSerialPortConfigured() {
        Esp32Manager prodManager = new Esp32Manager(configRepo);
        prodManager.start();
        VendingService prodVending = new VendingService(
                inventoryService, configRepo, orderRepo, new PaymentGatewayManager(configRepo), prodManager, alertService, (t, d) -> {}
        );
        try {
            assertFalse(prodManager.isConnected());
            assertNull(prodManager.getLatestTelemetry());
            assertEquals(MachineState.DISCONNECTED, prodVending.getState());
        } finally {
            prodVending.close();
            prodManager.close();
        }
    }

    @Test
    void defaultCapacityAndStockShouldBeThree() {
        assertEquals(AppConstants.DEFAULT_MAX_CAPACITY, inventoryService.getProductConfig().getMaxCapacity());
        assertEquals(3, inventoryService.getCurrentStock());
        assertEquals(MachineState.IDLE, vendingService.getState());
    }

    @Test
    void normalPurchaseTwoTraysDecrementsStockAndCompletes() {
        var created = vendingService.createOrder(2);
        assertEquals(MachineState.AWAITING_PAYMENT, vendingService.getState());

        vendingService.confirmPaymentAndDispense(created.order().getOrderCode(), true);
        waitUntil(() -> vendingService.getState() == MachineState.IDLE);

        Order done = orderRepo.findByCode(created.order().getOrderCode()).orElseThrow();
        assertEquals(OrderStatus.COMPLETED, done.getStatus());
        assertEquals(2, done.getDeliveredQty());
        assertEquals(1, inventoryService.getCurrentStock());
    }

    @Test
    void buyingAllThreeTraysTransitionsToOutOfStock() {
        var created = vendingService.createOrder(3);
        vendingService.confirmPaymentAndDispense(created.order().getOrderCode(), true);
        waitUntil(() -> vendingService.getState() == MachineState.OUT_OF_STOCK);

        assertEquals(0, inventoryService.getCurrentStock());
        assertEquals(MachineState.OUT_OF_STOCK, vendingService.getState());
    }

    @Test
    void singleJamRecoversOnAutomaticRetry() {
        fakeEsp32.setForceJamCount(1);

        var created = vendingService.createOrder(1);
        vendingService.confirmPaymentAndDispense(created.order().getOrderCode(), true);
        waitUntil(() -> vendingService.getState() == MachineState.IDLE);

        Order done = orderRepo.findByCode(created.order().getOrderCode()).orElseThrow();
        assertEquals(OrderStatus.COMPLETED, done.getStatus());
        assertEquals(1, done.getDeliveredQty());
        assertEquals(2, inventoryService.getCurrentStock());
    }

    @Test
    void persistentJamLocksMachineAndCreatesAlertThenClearJamRestoresIdle() {
        fakeEsp32.setForceJamCount(2);

        var created = vendingService.createOrder(1);
        vendingService.confirmPaymentAndDispense(created.order().getOrderCode(), true);
        waitUntil(() -> vendingService.getState() == MachineState.ERROR_JAMMED);

        Order failed = orderRepo.findByCode(created.order().getOrderCode()).orElseThrow();
        assertEquals(OrderStatus.FAILED_JAM, failed.getStatus());
        assertEquals(0, failed.getDeliveredQty());
        assertTrue(alertService.getRecentAlerts(5).stream().anyMatch(a -> a.getAlertType() == AlertType.DISPENSE_JAM));

        assertEquals(MachineState.IDLE, vendingService.clearJam("admin"));
    }

    @Test
    void hardwareTestRejectedWhileAwaitingPayment() {
        vendingService.createOrder(1);
        assertEquals(MachineState.AWAITING_PAYMENT, vendingService.getState());
        assertThrows(VendingService.BusyException.class, () -> vendingService.runHardwareTest("PING", "mobile"));
    }

    @Test
    void updateServoConfigValidationAndPersistenceTest() {
        assertFalse(vendingService.getServoConfig().isLaserEnabled());

        ServoConfig invalidAngle = new ServoConfig(200, 135, 90, 45, 1500, 1700, 1000, 1300, 1000);
        assertThrows(IllegalArgumentException.class, () -> vendingService.updateServoConfig(invalidAngle));

        ServoConfig custom = new ServoConfig(80, 145, 100, 40, 1510, 1750, 1200, 1250, 1100, true);
        ServoConfig saved = vendingService.updateServoConfig(custom);
        assertEquals(145, saved.getServo1ClampAngle());
        assertTrue(saved.isLaserEnabled());
        assertTrue(configRepo.getServoConfig().isLaserEnabled());
        assertEquals(1750, configRepo.getServoConfig().getServo3PushPulseUs());
        assertEquals(1200, fakeEsp32.getLastServoConfig().getServo3PushDurationMs());
        assertTrue(fakeEsp32.getLastServoConfig().isLaserEnabled());
    }

    @Test
    void clampAndSliderTestActionsWork() {
        vendingService.runHardwareTest("CLAMP_CLOSE", "admin");
        assertEquals(ServoTarget.CLAMP_CLOSE, fakeEsp32.getLastTestedTarget());

        vendingService.runHardwareTest("SLIDER_PUSH", "admin");
        assertEquals(ServoTarget.SLIDER_PUSH, fakeEsp32.getLastTestedTarget());

        vendingService.runHardwareTest("SLIDER_RETRACT", "admin");
        assertEquals(ServoTarget.SLIDER_RETRACT, fakeEsp32.getLastTestedTarget());
    }

    private static void waitUntil(BooleanSupplier condition) {
        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline) {
            if (condition.getAsBoolean()) {
                return;
            }
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        assertTrue(condition.getAsBoolean(), "Condition did not become true within timeout");
    }
}
