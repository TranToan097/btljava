package com.fruitvending;

import com.fruitvending.hardware.Esp32Manager;
import com.fruitvending.model.AlertType;
import com.fruitvending.model.CoolingConfig;
import com.fruitvending.model.FanMode;
import com.fruitvending.model.TelemetryData;
import com.fruitvending.repository.AlertRepository;
import com.fruitvending.repository.ConfigRepository;
import com.fruitvending.repository.DatabaseManager;
import com.fruitvending.repository.EnvironmentLogRepository;
import com.fruitvending.service.AlertService;
import com.fruitvending.service.CoolingService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class CoolingAndAlertTest {

    @TempDir
    Path tempDir;

    private DatabaseManager db;
    private Esp32Manager esp32Manager;
    private AlertService alertService;
    private CoolingService coolingService;

    @BeforeEach
    void setup() {
        db = new DatabaseManager(tempDir.resolve("cooling-test.db").toString());
        ConfigRepository configRepo = new ConfigRepository(db);
        EnvironmentLogRepository envRepo = new EnvironmentLogRepository(db);
        AlertRepository alertRepo = new AlertRepository(db);

        esp32Manager = new Esp32Manager(configRepo, new FakeEsp32Gateway());
        esp32Manager.start();
        alertService = new AlertService(alertRepo, (t, d) -> {});
        coolingService = new CoolingService(configRepo, envRepo, esp32Manager, alertService, (t, d) -> {});
    }

    @AfterEach
    void teardown() {
        esp32Manager.close();
        db.close();
    }

    @Test
    void manualFanModeUpdatesTelemetryPwm() {
        CoolingConfig cfg = coolingService.getCoolingConfig();
        cfg.setFanMode(FanMode.MANUAL);
        cfg.setManualFanPwm(85);
        coolingService.updateCoolingConfig(cfg);

        TelemetryData latest = esp32Manager.getLatestTelemetry();
        assertNotNull(latest);
        assertEquals(FanMode.MANUAL, latest.getFanMode());
        assertEquals(85, latest.getFanPwm());
    }

    @Test
    void overTempCreatesAlertWithCooldownAndExportsCsv() {
        TelemetryData hot = new TelemetryData(15.5, 70.0, FanMode.AUTO, 100, false, 1000, Instant.now().toString());
        coolingService.onTelemetry(hot);
        coolingService.onTelemetry(hot); // lan 2 trong thoi gian cooldown khong tao trung lap

        assertEquals(1, alertService.getRecentAlerts(10).stream()
                .filter(a -> a.getAlertType() == AlertType.OVER_TEMP)
                .count());

        String csv = coolingService.exportEnvironmentCsv(24);
        assertTrue(csv.contains("temperature_c,humidity_pct,fan_mode,fan_pwm_pct,recorded_at"));
        assertTrue(csv.contains("15.5"));
    }
}
