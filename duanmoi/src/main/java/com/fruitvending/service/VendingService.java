package com.fruitvending.service;

import com.fruitvending.config.AppConstants;
import com.fruitvending.hardware.Esp32EventListener;
import com.fruitvending.hardware.Esp32Manager;
import com.fruitvending.model.AlertSeverity;
import com.fruitvending.model.AlertType;
import com.fruitvending.model.DispenseResult;
import com.fruitvending.model.MachineState;
import com.fruitvending.model.Order;
import com.fruitvending.model.OrderStatus;
import com.fruitvending.model.PayOsMode;
import com.fruitvending.model.ProductConfig;
import com.fruitvending.model.ServoConfig;
import com.fruitvending.model.ServoTarget;
import com.fruitvending.model.TelemetryData;
import com.fruitvending.payment.PaymentGatewayManager;
import com.fruitvending.payment.PaymentIntent;
import com.fruitvending.repository.ConfigRepository;
import com.fruitvending.repository.OrderRepository;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Trung tam dieu phoi may trang thai ban hang, khoa dong bo phan cung va xu ly ket dia.
 */
public class VendingService implements Esp32EventListener, AutoCloseable {
    private static final DateTimeFormatter CODE_TIME_FMT = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private final InventoryService inventoryService;
    private final ConfigRepository configRepository;
    private final OrderRepository orderRepository;
    private final PaymentGatewayManager paymentManager;
    private final Esp32Manager esp32Manager;
    private final AlertService alertService;
    private final EventBroadcaster broadcaster;

    private final ExecutorService dispenseExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "vending-dispense-worker");
        t.setDaemon(true);
        return t;
    });
    private final ScheduledExecutorService expiryScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "payment-expiry-timer");
        t.setDaemon(true);
        return t;
    });

    private final Object stateLock = new Object();
    private MachineState state = MachineState.IDLE;
    private Order activeOrder;
    private PaymentIntent activePaymentIntent;
    private Instant activePaymentExpiresAt;
    private ScheduledFuture<?> activeExpiryTask;

    public VendingService(InventoryService inventoryService,
                          ConfigRepository configRepository,
                          OrderRepository orderRepository,
                          PaymentGatewayManager paymentManager,
                          Esp32Manager esp32Manager,
                          AlertService alertService,
                          EventBroadcaster broadcaster) {
        this.inventoryService = inventoryService;
        this.configRepository = configRepository;
        this.orderRepository = orderRepository;
        this.paymentManager = paymentManager;
        this.esp32Manager = esp32Manager;
        this.alertService = alertService;
        this.broadcaster = broadcaster;
        reconcileInitialState();
    }

    public void reconcileInitialState() {
        synchronized (stateLock) {
            if (!esp32Manager.isConnected()) {
                state = MachineState.DISCONNECTED;
            } else if (inventoryService.getCurrentStock() <= 0) {
                state = MachineState.OUT_OF_STOCK;
            } else {
                state = MachineState.IDLE;
            }
        }
    }

    public MachineState getState() {
        synchronized (stateLock) {
            return state;
        }
    }

    public Map<String, Object> getKioskStatus() {
        synchronized (stateLock) {
            ProductConfig product = inventoryService.getProductConfig();
            int stock = inventoryService.getCurrentStock();
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("state", state.name());
            map.put("product", product);
            map.put("currentStock", stock);
            map.put("payOsMode", paymentManager.getMode().name());
            map.put("hardwareConnected", esp32Manager.isConnected());
            map.put("telemetry", esp32Manager.getLatestTelemetry());
            if (activeOrder != null && state == MachineState.AWAITING_PAYMENT) {
                Map<String, Object> pending = new LinkedHashMap<>();
                pending.put("order", activeOrder);
                pending.put("payment", activePaymentIntent);
                pending.put("expiresAt", activePaymentExpiresAt != null ? activePaymentExpiresAt.toString() : null);
                map.put("activePayment", pending);
            } else {
                map.put("activePayment", null);
            }
            return map;
        }
    }

    public CreateOrderResponse createOrder(int quantity) {
        synchronized (stateLock) {
            if (state != MachineState.IDLE) {
                throw new BusyException("May dang o trang thai " + state + ", tam thoi khong the tao don");
            }
            if (!esp32Manager.isConnected()) {
                throw new IllegalStateException("ESP32 chua ket noi");
            }
            ProductConfig product = inventoryService.getProductConfig();
            int stock = inventoryService.getCurrentStock();
            if (stock <= 0) {
                state = MachineState.OUT_OF_STOCK;
                broadcastStateChanged();
                throw new IllegalStateException("May da het hang");
            }
            if (quantity < 1 || quantity > stock) {
                throw new IllegalArgumentException("So luong phai tu 1 den " + stock);
            }

            Order order = new Order();
            order.setOrderCode("ORD-" + LocalDateTime.now().format(CODE_TIME_FMT) + "-" + UUID.randomUUID().toString().substring(0, 3).toUpperCase());
            order.setQuantity(quantity);
            order.setDeliveredQty(0);
            order.setUnitPrice(product.getUnitPrice());
            order.setTotalAmount(quantity * product.getUnitPrice());
            order.setPaymentProvider(paymentManager.currentGateway().getProviderName());
            order.setStatus(OrderStatus.PENDING);
            order.setCreatedAt(Instant.now().toString());

            PaymentIntent intent = paymentManager.createPayment(order);
            orderRepository.insert(order);

            this.activeOrder = order;
            this.activePaymentIntent = intent;
            this.activePaymentExpiresAt = Instant.now().plusSeconds(AppConstants.DEFAULT_PAYMENT_EXPIRE_SECONDS);
            this.state = MachineState.AWAITING_PAYMENT;

            scheduleExpiry(order.getOrderCode());
            broadcastStateChanged();
            return new CreateOrderResponse(order, intent, activePaymentExpiresAt.toString());
        }
    }

    public void cancelActiveOrder(String orderCode) {
        synchronized (stateLock) {
            if (state != MachineState.AWAITING_PAYMENT || activeOrder == null || !activeOrder.getOrderCode().equals(orderCode)) {
                throw new IllegalArgumentException("Khong tim thay don hang dang cho thanh toan: " + orderCode);
            }
            cancelExpiryTask();
            activeOrder.setStatus(OrderStatus.CANCELLED);
            activeOrder.setCompletedAt(Instant.now().toString());
            activeOrder.setNote("Khach huy giao dich");
            orderRepository.update(activeOrder);

            clearActivePayment();
            state = inventoryService.getCurrentStock() > 0 ? MachineState.IDLE : MachineState.OUT_OF_STOCK;
            broadcastStateChanged();
        }
    }

    public Order confirmPaymentAndDispense(String orderCode, boolean simulated) {
        Order targetOrder;
        synchronized (stateLock) {
            if (state != MachineState.AWAITING_PAYMENT || activeOrder == null || !activeOrder.getOrderCode().equals(orderCode)) {
                throw new IllegalArgumentException("Don hang khong o trang thai cho thanh toan: " + orderCode);
            }
            if (simulated && paymentManager.getMode() != PayOsMode.MOCK) {
                throw new IllegalStateException("Che do gia lap thanh toan chi hoat dong khi dang chon PAYOS_MOCK");
            }
            cancelExpiryTask();
            activeOrder.setStatus(OrderStatus.PAID);
            activeOrder.setPaidAt(Instant.now().toString());
            orderRepository.update(activeOrder);

            targetOrder = activeOrder;
            this.activePaymentIntent = null;
            this.activePaymentExpiresAt = null;
            this.state = MachineState.DISPENSING;
            broadcastStateChanged();
        }

        dispenseExecutor.submit(() -> runDispenseSequence(targetOrder));
        return targetOrder;
    }

    private void runDispenseSequence(Order order) {
        ProductConfig product = inventoryService.getProductConfig();
        int totalQty = order.getQuantity();
        int maxRetry = Math.max(0, product.getDispenseMaxRetry());
        int timeoutMs = Math.max(1000, product.getLaserTimeoutMs());

        boolean jammed = false;
        String failMessage = null;

        for (int index = 1; index <= totalQty; index++) {
            broadcastOrderProgress(order, "DISPENSING", index, totalQty, "Đang đẩy dĩa " + index + "/" + totalQty + "...");
            DispenseResult result = null;

            for (int attempt = 0; attempt <= maxRetry; attempt++) {
                if (attempt > 0) {
                    broadcastOrderProgress(order, "RETRYING", index, totalQty,
                            "Chưa thấy dĩa rơi, đang thử đẩy lại (" + index + "/" + totalQty + ")...");
                }
                try {
                    result = esp32Manager.dispenseOne(timeoutMs);
                } catch (Exception e) {
                    result = new DispenseResult("", DispenseResult.Status.ERROR, 0, e.getMessage());
                }

                if (result.getStatus() == DispenseResult.Status.OK) {
                    break;
                }
            }

            if (result != null && result.getStatus() == DispenseResult.Status.OK) {
                inventoryService.consumeOneForSale(order.getOrderCode());
                order.setDeliveredQty(order.getDeliveredQty() + 1);
                orderRepository.update(order);
                broadcastOrderProgress(order, "TRAY_DELIVERED", order.getDeliveredQty(), totalQty,
                        "Đã ra dĩa " + order.getDeliveredQty() + "/" + totalQty);
            } else {
                jammed = true;
                failMessage = result != null ? result.getMessage() : "Ket dia khong xac dinh";
                break;
            }
        }

        synchronized (stateLock) {
            order.setCompletedAt(Instant.now().toString());
            if (jammed) {
                order.setStatus(order.getDeliveredQty() > 0 ? OrderStatus.PARTIAL_ERROR : OrderStatus.FAILED_JAM);
                order.setNote("Ket dia tai dia thu " + (order.getDeliveredQty() + 1) + ": " + failMessage);
                orderRepository.update(order);

                this.activeOrder = null;
                this.state = MachineState.ERROR_JAMMED;

                alertService.createAlert(
                        AlertType.DISPENSE_JAM,
                        AlertSeverity.CRITICAL,
                        "Kẹt dĩa ở đơn " + order.getOrderCode() + " (đã ra " + order.getDeliveredQty() + "/" + totalQty + " dĩa). Máy đã tạm khóa!"
                );
                broadcastOrderProgress(order, "JAMMED", order.getDeliveredQty(), totalQty,
                        "Kẹt dĩa! Vui lòng chụp mã đơn " + order.getOrderCode() + " để được hỗ trợ.");
            } else {
                order.setStatus(OrderStatus.COMPLETED);
                orderRepository.update(order);
                this.activeOrder = null;
                int remaining = inventoryService.getCurrentStock();
                this.state = remaining > 0 ? MachineState.IDLE : MachineState.OUT_OF_STOCK;
                broadcastOrderProgress(order, "COMPLETED", totalQty, totalQty,
                        "Hoàn tất! Mời quý khách nhận đủ " + totalQty + " dĩa trái cây.");
            }
            broadcastStateChanged();
        }
    }

    public ServoConfig getServoConfig() {
        return configRepository.getServoConfig();
    }

    public ServoConfig updateServoConfig(ServoConfig cfg) {
        if (cfg.getServo1OpenAngle() < 0 || cfg.getServo1OpenAngle() > 180
                || cfg.getServo1ClampAngle() < 0 || cfg.getServo1ClampAngle() > 180
                || cfg.getServo2OpenAngle() < 0 || cfg.getServo2OpenAngle() > 180
                || cfg.getServo2ClampAngle() < 0 || cfg.getServo2ClampAngle() > 180) {
            throw new IllegalArgumentException("Goc servo 180 do phai nam trong khoang 0..180");
        }
        if (cfg.getServo3StopUs() < 1000 || cfg.getServo3StopUs() > 2000
                || cfg.getServo3PushPulseUs() < 1000 || cfg.getServo3PushPulseUs() > 2000
                || cfg.getServo3RetractPulseUs() < 1000 || cfg.getServo3RetractPulseUs() > 2000) {
            throw new IllegalArgumentException("Xung servo 360 do phai nam trong khoang 1000..2000 us");
        }
        if (cfg.getServo3PushDurationMs() < 50 || cfg.getServo3PushDurationMs() > 15000
                || cfg.getServo3RetractDurationMs() < 50 || cfg.getServo3RetractDurationMs() > 15000) {
            throw new IllegalArgumentException("Thoi gian day/rut servo 360 do phai nam trong khoang 50..15000 ms");
        }
        configRepository.saveServoConfig(cfg);
        if (esp32Manager.isConnected()) {
            esp32Manager.setServoConfig(cfg);
        }
        return cfg;
    }

    public Object runHardwareTest(String action, String actor) {
        synchronized (stateLock) {
            if (state == MachineState.AWAITING_PAYMENT || state == MachineState.DISPENSING) {
                throw new BusyException("MACHINE_BUSY: Khach dang thao tac mua hang");
            }
        }
        String normalized = action == null ? "" : action.trim().toUpperCase();
        ProductConfig product = inventoryService.getProductConfig();
        return switch (normalized) {
            case "PING" -> esp32Manager.ping();
            case "READ_LASER" -> esp32Manager.readLaser();
            case "SERVO_1" -> esp32Manager.testServo(ServoTarget.SERVO_1);
            case "SERVO_2" -> esp32Manager.testServo(ServoTarget.SERVO_2);
            case "SERVO_BOTH" -> esp32Manager.testServo(ServoTarget.BOTH);
            case "CLAMP_CLOSE" -> esp32Manager.testServo(ServoTarget.CLAMP_CLOSE);
            case "CLAMP_OPEN" -> esp32Manager.testServo(ServoTarget.CLAMP_OPEN);
            case "SLIDER_PUSH" -> esp32Manager.testServo(ServoTarget.SLIDER_PUSH);
            case "SLIDER_RETRACT" -> esp32Manager.testServo(ServoTarget.SLIDER_RETRACT);
            case "SLIDER_STOP" -> esp32Manager.testServo(ServoTarget.SLIDER_STOP);
            case "DISPENSE_TEST" -> esp32Manager.dispenseOne(product.getLaserTimeoutMs());
            default -> throw new IllegalArgumentException("Lenh test khong hop le: " + action);
        };
    }

    public MachineState clearJam(String actor) {
        synchronized (stateLock) {
            if (state == MachineState.AWAITING_PAYMENT || state == MachineState.DISPENSING) {
                throw new BusyException("MACHINE_BUSY");
            }
            if (!esp32Manager.isConnected()) {
                state = MachineState.DISCONNECTED;
            } else {
                state = inventoryService.getCurrentStock() > 0 ? MachineState.IDLE : MachineState.OUT_OF_STOCK;
            }
            broadcastStateChanged();
            return state;
        }
    }

    public MachineState setMaintenanceMode(boolean enabled, String actor) {
        synchronized (stateLock) {
            if (state == MachineState.AWAITING_PAYMENT || state == MachineState.DISPENSING) {
                throw new BusyException("MACHINE_BUSY: Khong the bat bao tri khi dang co don hang");
            }
            if (enabled) {
                state = MachineState.MAINTENANCE;
            } else {
                if (!esp32Manager.isConnected()) {
                    state = MachineState.DISCONNECTED;
                } else {
                    state = inventoryService.getCurrentStock() > 0 ? MachineState.IDLE : MachineState.OUT_OF_STOCK;
                }
            }
            broadcastStateChanged();
            return state;
        }
    }

    public void syncStateAfterInventoryChange() {
        synchronized (stateLock) {
            if (state == MachineState.IDLE || state == MachineState.OUT_OF_STOCK) {
                state = inventoryService.getCurrentStock() > 0 ? MachineState.IDLE : MachineState.OUT_OF_STOCK;
                broadcastStateChanged();
            }
        }
    }

    public void onHardwareConnectionChanged() {
        synchronized (stateLock) {
            if (esp32Manager.isConnected()) {
                if (state == MachineState.DISCONNECTED) {
                    state = inventoryService.getCurrentStock() > 0 ? MachineState.IDLE : MachineState.OUT_OF_STOCK;
                }
            } else if (state != MachineState.AWAITING_PAYMENT && state != MachineState.DISPENSING) {
                state = MachineState.DISCONNECTED;
            }
            broadcastStateChanged();
        }
    }

    public List<Order> getRecentOrders(int limit) {
        return orderRepository.findRecent(limit);
    }

    public int getTodayRevenue() {
        return orderRepository.sumCompletedRevenueToday(Instant.now().atOffset(ZoneOffset.UTC).toLocalDate().toString());
    }

    public int getTodayOrderCount() {
        return orderRepository.countCompletedOrdersToday(Instant.now().atOffset(ZoneOffset.UTC).toLocalDate().toString());
    }

    @Override
    public void onTelemetry(TelemetryData telemetry) {
        synchronized (stateLock) {
            if (state == MachineState.DISCONNECTED) {
                state = inventoryService.getCurrentStock() > 0 ? MachineState.IDLE : MachineState.OUT_OF_STOCK;
                broadcastStateChanged();
            }
        }
    }

    @Override
    public void onDisconnected(String reason) {
        synchronized (stateLock) {
            if (state != MachineState.AWAITING_PAYMENT && state != MachineState.DISPENSING) {
                state = MachineState.DISCONNECTED;
                broadcastStateChanged();
            }
        }
        alertService.createAlert(
                AlertType.ESP32_DISCONNECTED,
                AlertSeverity.CRITICAL,
                "Mất kết nối USB với ESP32: " + reason
        );
    }

    @Override
    public void onHardwareError(String code, String message) {
        alertService.createAlert(
                AlertType.ESP32_DISCONNECTED,
                AlertSeverity.WARNING,
                "Lỗi phần cứng ESP32 [" + code + "]: " + message
        );
    }

    private void scheduleExpiry(String orderCode) {
        cancelExpiryTask();
        activeExpiryTask = expiryScheduler.schedule(() -> {
            synchronized (stateLock) {
                if (state == MachineState.AWAITING_PAYMENT && activeOrder != null && activeOrder.getOrderCode().equals(orderCode)) {
                    activeOrder.setStatus(OrderStatus.EXPIRED);
                    activeOrder.setCompletedAt(Instant.now().toString());
                    activeOrder.setNote("Het han thanh toan QR");
                    orderRepository.update(activeOrder);
                    clearActivePayment();
                    state = inventoryService.getCurrentStock() > 0 ? MachineState.IDLE : MachineState.OUT_OF_STOCK;
                    broadcastStateChanged();
                }
            }
        }, AppConstants.DEFAULT_PAYMENT_EXPIRE_SECONDS, TimeUnit.SECONDS);
    }

    private void cancelExpiryTask() {
        if (activeExpiryTask != null) {
            activeExpiryTask.cancel(false);
            activeExpiryTask = null;
        }
    }

    private void clearActivePayment() {
        this.activeOrder = null;
        this.activePaymentIntent = null;
        this.activePaymentExpiresAt = null;
    }

    private void broadcastStateChanged() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("state", state.name());
        payload.put("currentStock", inventoryService.getCurrentStock());
        payload.put("hardwareConnected", esp32Manager.isConnected());
        broadcaster.broadcast("MACHINE_STATE_CHANGED", payload);
    }

    private void broadcastOrderProgress(Order order, String phase, int current, int total, String message) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("orderCode", order.getOrderCode());
        payload.put("status", order.getStatus().name());
        payload.put("phase", phase);
        payload.put("current", current);
        payload.put("total", total);
        payload.put("message", message);
        broadcaster.broadcast("ORDER_PROGRESS", payload);
    }

    @Override
    public void close() {
        cancelExpiryTask();
        expiryScheduler.shutdownNow();
        dispenseExecutor.shutdownNow();
    }

    public record CreateOrderResponse(Order order, PaymentIntent payment, String expiresAt) {
    }

    public static class BusyException extends IllegalStateException {
        public BusyException(String message) {
            super(message);
        }
    }
}
