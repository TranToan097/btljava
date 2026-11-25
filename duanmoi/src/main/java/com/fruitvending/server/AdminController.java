package com.fruitvending.server;

import com.fruitvending.hardware.Esp32Manager;
import com.fruitvending.hardware.SerialEsp32Gateway;
import com.fruitvending.model.CoolingConfig;
import com.fruitvending.model.MachineState;
import com.fruitvending.model.PayOsConfig;
import com.fruitvending.model.PayOsMode;
import com.fruitvending.model.ProductConfig;
import com.fruitvending.model.ServoConfig;
import com.fruitvending.payment.QrCodeUtil;
import com.fruitvending.repository.ConfigRepository;
import com.fruitvending.service.AlertService;
import com.fruitvending.service.AuthService;
import com.fruitvending.service.CoolingService;
import com.fruitvending.service.InventoryService;
import com.fruitvending.service.NetworkUtil;
import com.fruitvending.service.VendingService;
import io.javalin.Javalin;
import io.javalin.http.Context;

import java.util.LinkedHashMap;
import java.util.Map;

public class AdminController {
    private static final String ATTR_SESSION = "adminSession";

    private final AuthController authController;
    private final VendingService vendingService;
    private final CoolingService coolingService;
    private final InventoryService inventoryService;
    private final AlertService alertService;
    private final Esp32Manager esp32Manager;
    private final ConfigRepository configRepository;
    private final int serverPort;

    public AdminController(AuthController authController,
                           VendingService vendingService,
                           CoolingService coolingService,
                           InventoryService inventoryService,
                           AlertService alertService,
                           Esp32Manager esp32Manager,
                           ConfigRepository configRepository,
                           int serverPort) {
        this.authController = authController;
        this.vendingService = vendingService;
        this.coolingService = coolingService;
        this.inventoryService = inventoryService;
        this.alertService = alertService;
        this.esp32Manager = esp32Manager;
        this.configRepository = configRepository;
        this.serverPort = serverPort;
    }

    public void register(Javalin app) {
        app.before("/api/admin/*", ctx -> {
            AuthService.SessionInfo session = authController.requireSession(ctx);
            ctx.attribute(ATTR_SESSION, session);
        });

        app.get("/api/admin/dashboard", this::getDashboard);
        app.post("/api/admin/inventory/fill", this::fillInventory);
        app.get("/api/admin/inventory/logs", this::getInventoryLogs);
        app.put("/api/admin/product", this::updateProduct);
        app.put("/api/admin/cooling", this::updateCooling);
        app.get("/api/admin/servo", this::getServoConfig);
        app.put("/api/admin/servo", this::updateServoConfig);
        app.post("/api/admin/hardware/test", this::testHardware);
        app.post("/api/admin/machine/clear-jam", this::clearJam);
        app.put("/api/admin/machine/maintenance", this::setMaintenance);
        app.get("/api/admin/logs/environment", this::getEnvironmentLogs);
        app.get("/api/admin/logs/environment/export", this::exportEnvironmentCsv);
        app.get("/api/admin/alerts", this::getAlerts);
        app.post("/api/admin/alerts/{id}/ack", this::ackAlert);
        app.post("/api/admin/alerts/ack-all", this::ackAllAlerts);
        app.get("/api/admin/orders", this::getOrders);
        app.get("/api/admin/system/network", this::getNetworkInfo);
        app.get("/api/admin/system/serial-ports", this::getSerialPorts);
        app.put("/api/admin/system/serial", this::updateSerialConnection);
        app.get("/api/admin/system/payos", this::getPayOs);
        app.put("/api/admin/system/payos", this::updatePayOs);
    }

    private void getDashboard(Context ctx) {
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("state", vendingService.getState().name());
        resp.put("product", inventoryService.getProductConfig());
        resp.put("currentStock", inventoryService.getCurrentStock());
        resp.put("cooling", coolingService.getCoolingConfig());
        resp.put("servo", vendingService.getServoConfig());
        resp.put("telemetry", esp32Manager.getLatestTelemetry());
        resp.put("hardwareConnected", esp32Manager.isConnected());
        resp.put("portInfo", esp32Manager.getPortInfo());
        resp.put("payOsMode", configRepository.getPayOsConfig().getMode().name());
        resp.put("todayRevenue", vendingService.getTodayRevenue());
        resp.put("todayOrders", vendingService.getTodayOrderCount());
        resp.put("unreadAlerts", alertService.getUnreadCount());
        resp.put("alerts", alertService.getRecentAlerts(10));
        ctx.json(resp);
    }

    private void fillInventory(Context ctx) {
        FillInventoryRequest req = ctx.bodyAsClass(FillInventoryRequest.class);
        String actor = actorName(ctx);
        int stock = inventoryService.fillStock(req.newStock(), req.reason(), actor);
        vendingService.syncStateAfterInventoryChange();
        ctx.json(Map.of(
                "currentStock", stock,
                "state", vendingService.getState().name(),
                "message", "Đã cập nhật tồn kho: " + stock
        ));
    }

    private void getInventoryLogs(Context ctx) {
        ctx.json(inventoryService.getRecentLogs(50));
    }

    private void updateProduct(Context ctx) {
        ProductConfig req = ctx.bodyAsClass(ProductConfig.class);
        ProductConfig saved = inventoryService.updateProductConfig(
                req.getProductName(),
                req.getUnitPrice(),
                req.getMaxCapacity(),
                req.getLaserTimeoutMs(),
                req.getDispenseMaxRetry()
        );
        vendingService.syncStateAfterInventoryChange();
        ctx.json(Map.of(
                "product", saved,
                "currentStock", inventoryService.getCurrentStock(),
                "state", vendingService.getState().name()
        ));
    }

    private void updateCooling(Context ctx) {
        CoolingConfig req = ctx.bodyAsClass(CoolingConfig.class);
        CoolingConfig saved = coolingService.updateCoolingConfig(req);
        ctx.json(Map.of("cooling", saved, "telemetry", esp32Manager.getLatestTelemetry()));
    }

    private void getServoConfig(Context ctx) {
        ctx.json(vendingService.getServoConfig());
    }

    private void updateServoConfig(Context ctx) {
        ServoConfig req = ctx.bodyAsClass(ServoConfig.class);
        ServoConfig saved = vendingService.updateServoConfig(req);
        ctx.json(Map.of("ok", true, "servo", saved));
    }

    private void testHardware(Context ctx) {
        HardwareTestRequest req = ctx.bodyAsClass(HardwareTestRequest.class);
        Object result = vendingService.runHardwareTest(req.action(), actorName(ctx));
        ctx.json(Map.of("ok", true, "action", req.action(), "result", result));
    }

    private void clearJam(Context ctx) {
        MachineState state = vendingService.clearJam(actorName(ctx));
        ctx.json(Map.of("ok", true, "state", state.name()));
    }

    private void setMaintenance(Context ctx) {
        MaintenanceRequest req = ctx.bodyAsClass(MaintenanceRequest.class);
        MachineState state = vendingService.setMaintenanceMode(req.enabled(), actorName(ctx));
        ctx.json(Map.of("ok", true, "state", state.name()));
    }

    private void getEnvironmentLogs(Context ctx) {
        int hours = ctx.queryParamAsClass("hours", Integer.class).getOrDefault(24);
        ctx.json(coolingService.getEnvironmentLogs(hours, 500));
    }

    private void exportEnvironmentCsv(Context ctx) {
        int hours = ctx.queryParamAsClass("hours", Integer.class).getOrDefault(24);
        String csv = coolingService.exportEnvironmentCsv(hours);
        ctx.header("Content-Disposition", "attachment; filename=\"environment_logs_" + hours + "h.csv\"");
        ctx.contentType("text/csv; charset=UTF-8");
        ctx.result(csv);
    }

    private void getAlerts(Context ctx) {
        ctx.json(Map.of(
                "unreadCount", alertService.getUnreadCount(),
                "items", alertService.getRecentAlerts(100)
        ));
    }

    private void ackAlert(Context ctx) {
        long id = Long.parseLong(ctx.pathParam("id"));
        alertService.acknowledge(id);
        ctx.json(Map.of("ok", true, "unreadCount", alertService.getUnreadCount()));
    }

    private void ackAllAlerts(Context ctx) {
        alertService.acknowledgeAll();
        ctx.json(Map.of("ok", true, "unreadCount", 0));
    }

    private void getOrders(Context ctx) {
        ctx.json(Map.of(
                "todayRevenue", vendingService.getTodayRevenue(),
                "todayOrders", vendingService.getTodayOrderCount(),
                "items", vendingService.getRecentOrders(100)
        ));
    }

    private void getNetworkInfo(Context ctx) {
        String lanIp = NetworkUtil.resolveBestLanIp();
        String mobileUrl = "http://" + lanIp + ":" + serverPort + "/mobile";
        String kioskUrl = "http://localhost:" + serverPort + "/kiosk";
        String qrBase64 = QrCodeUtil.generateQrBase64Png(mobileUrl, 240);
        ctx.json(Map.of(
                "lanIp", lanIp,
                "port", serverPort,
                "mobileUrl", mobileUrl,
                "kioskUrl", kioskUrl,
                "mobileQrBase64", qrBase64
        ));
    }

    private void getSerialPorts(Context ctx) {
        ctx.json(SerialEsp32Gateway.listAvailablePorts());
    }

    private void updateSerialConnection(Context ctx) {
        SerialConnectionRequest req = ctx.bodyAsClass(SerialConnectionRequest.class);
        if ("DISCONNECT".equalsIgnoreCase(req.action())) {
            esp32Manager.disconnectSerial();
        } else {
            esp32Manager.connectSerial(req.serialPort());
        }
        vendingService.onHardwareConnectionChanged();
        ctx.json(Map.of(
                "ok", true,
                "hardwareConnected", esp32Manager.isConnected(),
                "portInfo", esp32Manager.getPortInfo(),
                "state", vendingService.getState().name()
        ));
    }

    private void getPayOs(Context ctx) {
        PayOsConfig cfg = configRepository.getPayOsConfig();
        ctx.json(Map.of(
                "mode", cfg.getMode().name(),
                "clientIdConfigured", cfg.getClientId() != null && !cfg.getClientId().isBlank(),
                "apiKeyConfigured", cfg.getApiKey() != null && !cfg.getApiKey().isBlank(),
                "checksumConfigured", cfg.getChecksumKey() != null && !cfg.getChecksumKey().isBlank(),
                "clientIdMasked", mask(cfg.getClientId())
        ));
    }

    private void updatePayOs(Context ctx) {
        PayOsUpdateRequest req = ctx.bodyAsClass(PayOsUpdateRequest.class);
        PayOsConfig current = configRepository.getPayOsConfig();
        PayOsMode mode = PayOsMode.valueOf(req.mode().toUpperCase());

        String clientId = (req.clientId() != null && !req.clientId().isBlank()) ? req.clientId().trim() : current.getClientId();
        String apiKey = (req.apiKey() != null && !req.apiKey().isBlank()) ? req.apiKey().trim() : current.getApiKey();
        String checksum = (req.checksumKey() != null && !req.checksumKey().isBlank()) ? req.checksumKey().trim() : current.getChecksumKey();

        PayOsConfig next = new PayOsConfig(mode, clientId, apiKey, checksum);
        configRepository.savePayOsConfig(next);
        ctx.json(Map.of("ok", true, "mode", next.getMode().name()));
    }

    private static String actorName(Context ctx) {
        AuthService.SessionInfo s = ctx.attribute(ATTR_SESSION);
        return s != null ? s.username() : "admin";
    }

    private static String mask(String val) {
        if (val == null || val.isBlank()) return "";
        if (val.length() <= 6) return "******";
        return val.substring(0, 3) + "***" + val.substring(val.length() - 3);
    }

    public record FillInventoryRequest(int newStock, String reason) {
    }

    public record HardwareTestRequest(String action) {
    }

    public record MaintenanceRequest(boolean enabled) {
    }

    public record SerialConnectionRequest(String action, String serialPort) {
    }

    public record PayOsUpdateRequest(String mode, String clientId, String apiKey, String checksumKey) {
    }
}
