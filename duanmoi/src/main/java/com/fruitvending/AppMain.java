/* @module-note: Khoi tao he thong may ban trai cay tu dong va cau hinh Javalin server */
package com.fruitvending;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fruitvending.config.AppConstants;
import com.fruitvending.desktop.PcLauncherFrame;
import com.fruitvending.hardware.Esp32Manager;
import com.fruitvending.payment.PaymentGatewayManager;
import com.fruitvending.repository.AlertRepository;
import com.fruitvending.repository.ConfigRepository;
import com.fruitvending.repository.DatabaseManager;
import com.fruitvending.repository.EnvironmentLogRepository;
import com.fruitvending.repository.InventoryLogRepository;
import com.fruitvending.repository.OrderRepository;
import com.fruitvending.repository.UserRepository;
import com.fruitvending.server.AdminController;
import com.fruitvending.server.AuthController;
import com.fruitvending.server.JavalinServer;
import com.fruitvending.server.KioskController;
import com.fruitvending.server.WebSocketHub;
import com.fruitvending.service.AlertService;
import com.fruitvending.service.AuthService;
import com.fruitvending.service.CoolingService;
import com.fruitvending.service.InventoryService;
import com.fruitvending.service.NetworkUtil;
import com.fruitvending.service.VendingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.awt.GraphicsEnvironment;
import java.util.concurrent.CountDownLatch;

public class AppMain {
    private static final Logger log = LoggerFactory.getLogger(AppMain.class);

    public static void main(String[] args) throws InterruptedException {
        boolean headless = false;
        int port = AppConstants.DEFAULT_SERVER_PORT;
        String dbPath = AppConstants.DEFAULT_DB_PATH;

        for (String arg : args) {
            if ("--headless".equalsIgnoreCase(arg)) {
                headless = true;
            } else if (arg.startsWith("--port=")) {
                port = Integer.parseInt(arg.substring("--port=".length()));
            } else if (arg.startsWith("--db=")) {
                dbPath = arg.substring("--db=".length());
            }
        }

        ObjectMapper mapper = new ObjectMapper();
        WebSocketHub wsHub = new WebSocketHub(mapper);

        DatabaseManager db = new DatabaseManager(dbPath);
        ConfigRepository configRepo = new ConfigRepository(db);
        UserRepository userRepo = new UserRepository(db);
        OrderRepository orderRepo = new OrderRepository(db);
        EnvironmentLogRepository envLogRepo = new EnvironmentLogRepository(db);
        AlertRepository alertRepo = new AlertRepository(db);
        InventoryLogRepository invLogRepo = new InventoryLogRepository(db);

        Esp32Manager esp32Manager = new Esp32Manager(configRepo);
        PaymentGatewayManager paymentManager = new PaymentGatewayManager(configRepo);

        AuthService authService = new AuthService(userRepo);
        AlertService alertService = new AlertService(alertRepo, wsHub);
        InventoryService inventoryService = new InventoryService(configRepo, invLogRepo);
        CoolingService coolingService = new CoolingService(configRepo, envLogRepo, esp32Manager, alertService, wsHub);
        VendingService vendingService = new VendingService(
                inventoryService,
                configRepo,
                orderRepo,
                paymentManager,
                esp32Manager,
                alertService,
                wsHub
        );

        esp32Manager.addListener(coolingService);
        esp32Manager.addListener(vendingService);
        esp32Manager.start();
        vendingService.reconcileInitialState();

        KioskController kioskController = new KioskController(vendingService);
        AuthController authController = new AuthController(authService);
        AdminController adminController = new AdminController(
                authController,
                vendingService,
                coolingService,
                inventoryService,
                alertService,
                esp32Manager,
                configRepo,
                port
        );

        JavalinServer server = new JavalinServer(port, mapper, wsHub, kioskController, authController, adminController);
        server.start();

        CountDownLatch shutdownLatch = new CountDownLatch(1);
        Runnable shutdownAll = () -> {
            log.info("Dang dung he thong May Ban Trai Cay Tu Dong...");
            server.close();
            vendingService.close();
            esp32Manager.close();
            db.close();
            shutdownLatch.countDown();
        };

        Runtime.getRuntime().addShutdownHook(new Thread(shutdownAll, "app-shutdown-hook"));

        log.info("PC Kiosk URL : {}", NetworkUtil.buildKioskUrl(port));
        log.info("Mobile PWA   : {}", NetworkUtil.buildMobileUrl(port));

        if (!headless && !GraphicsEnvironment.isHeadless()) {
            int finalPort = port;
            SwingUtilities.invokeLater(() -> {
                try {
                    UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
                } catch (Exception ignored) {
                }
                PcLauncherFrame frame = new PcLauncherFrame(finalPort, esp32Manager, () -> {
                    shutdownAll.run();
                    System.exit(0);
                });
                frame.setVisible(true);
            });
        }

        shutdownLatch.await();
    }
}
