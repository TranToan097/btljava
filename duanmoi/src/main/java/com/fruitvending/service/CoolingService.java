package com.fruitvending.service;

import com.fruitvending.hardware.Esp32EventListener;
import com.fruitvending.hardware.Esp32Manager;
import com.fruitvending.model.CoolingConfig;
import com.fruitvending.model.EnvironmentLog;
import com.fruitvending.model.FanMode;
import com.fruitvending.model.TelemetryData;
import com.fruitvending.repository.ConfigRepository;
import com.fruitvending.repository.EnvironmentLogRepository;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

public class CoolingService implements Esp32EventListener {
    private final ConfigRepository configRepository;
    private final EnvironmentLogRepository envLogRepository;
    private final Esp32Manager esp32Manager;
    private final AlertService alertService;
    private final EventBroadcaster broadcaster;

    private volatile Instant lastEnvLogAt = Instant.EPOCH;

    public CoolingService(ConfigRepository configRepository,
                          EnvironmentLogRepository envLogRepository,
                          Esp32Manager esp32Manager,
                          AlertService alertService,
                          EventBroadcaster broadcaster) {
        this.configRepository = configRepository;
        this.envLogRepository = envLogRepository;
        this.esp32Manager = esp32Manager;
        this.alertService = alertService;
        this.broadcaster = broadcaster;
    }

    public CoolingConfig getCoolingConfig() {
        return configRepository.getCoolingConfig();
    }

    public CoolingConfig updateCoolingConfig(CoolingConfig cfg) {
        if (cfg.getAutoTempMin() >= cfg.getAutoTempMax()) {
            throw new IllegalArgumentException("Nhiet do Auto Min phai nho hon Auto Max");
        }
        if (cfg.getFanMinPwm() < 0 || cfg.getFanMinPwm() > 100
                || cfg.getFanMaxPwm() < 0 || cfg.getFanMaxPwm() > 100
                || cfg.getFanMinPwm() > cfg.getFanMaxPwm()) {
            throw new IllegalArgumentException("PWM Min/Max khong hop le (0..100)");
        }
        if (cfg.getManualFanPwm() < 0 || cfg.getManualFanPwm() > 100) {
            throw new IllegalArgumentException("PWM thu cong phai tu 0..100%");
        }
        if (cfg.getEnvLogIntervalSec() < 10 || cfg.getEnvLogIntervalSec() > 3600) {
            throw new IllegalArgumentException("Chu ky ghi log phai tu 10..3600 giay");
        }
        if (cfg.getFanMode() == null) {
            cfg.setFanMode(FanMode.AUTO);
        }

        configRepository.saveCoolingConfig(cfg);
        if (esp32Manager.isConnected()) {
            esp32Manager.setCoolingConfig(cfg);
            esp32Manager.setFanMode(cfg.getFanMode(), cfg.getManualFanPwm());
        }
        return cfg;
    }

    @Override
    public void onTelemetry(TelemetryData telemetry) {
        broadcaster.broadcast("TELEMETRY_UPDATE", telemetry);

        if (telemetry.getTemp() == null || telemetry.getHumidity() == null) {
            return;
        }

        CoolingConfig cfg = configRepository.getCoolingConfig();
        Instant now = Instant.now();

        boolean overTemp = telemetry.getTemp() > cfg.getAlertTempMax();
        boolean alertCreated = false;
        if (overTemp) {
            alertCreated = alertService.createOverTempAlert(telemetry.getTemp(), cfg.getAlertTempMax()) != null;
        }

        long elapsedSec = Duration.between(lastEnvLogAt, now).getSeconds();
        if (alertCreated || elapsedSec >= cfg.getEnvLogIntervalSec()) {
            lastEnvLogAt = now;
            envLogRepository.insert(
                    telemetry.getTemp(),
                    telemetry.getHumidity(),
                    telemetry.getFanMode(),
                    telemetry.getFanPwm(),
                    now.toString()
            );
        }
    }

    @Override
    public void onDisconnected(String reason) {
        // Xu ly chuyen trang thai may duoc thuc hien trong VendingService
    }

    @Override
    public void onHardwareError(String code, String message) {
        // Co the mo rong log them neu can
    }

    public List<EnvironmentLog> getEnvironmentLogs(int hours, int limit) {
        int safeHours = Math.max(1, Math.min(720, hours));
        int safeLimit = Math.max(10, Math.min(2000, limit));
        return envLogRepository.findSinceHours(safeHours, safeLimit);
    }

    public String exportEnvironmentCsv(int hours) {
        List<EnvironmentLog> logs = getEnvironmentLogs(hours, 2000);
        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF'); // UTF-8 BOM de Excel mo khong loi font tieng Viet
        sb.append("id,temperature_c,humidity_pct,fan_mode,fan_pwm_pct,recorded_at\n");
        for (EnvironmentLog log : logs) {
            sb.append(log.getId()).append(',')
              .append(log.getTemperature()).append(',')
              .append(log.getHumidity()).append(',')
              .append(log.getFanMode()).append(',')
              .append(log.getFanPwm()).append(',')
              .append(log.getRecordedAt()).append('\n');
        }
        return sb.toString();
    }
}
