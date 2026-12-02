/* @module-note: Dong bo trang thai don hang giua Kiosk, Mobile Admin va he thong backend */
package com.fruitvending.hardware;

import com.fruitvending.model.CoolingConfig;
import com.fruitvending.model.DispenseResult;
import com.fruitvending.model.FanMode;
import com.fruitvending.model.HardwareAck;
import com.fruitvending.model.LaserReading;
import com.fruitvending.model.ServoConfig;
import com.fruitvending.model.ServoTarget;
import com.fruitvending.model.TelemetryData;
import com.fruitvending.repository.ConfigRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Quan ly ket noi USB Serial toi ESP32-S3 va dong bo cau hinh lam lanh khi ket noi.
 */
public class Esp32Manager implements Esp32EventListener, AutoCloseable {
    private static final Logger log = LoggerFactory.getLogger(Esp32Manager.class);

    private final ConfigRepository configRepository;
    private final List<Esp32EventListener> listeners = new CopyOnWriteArrayList<>();
    private final Esp32Gateway injectedGateway;

    private volatile Esp32Gateway activeGateway;
    private volatile TelemetryData latestTelemetry;

    public Esp32Manager(ConfigRepository configRepository) {
        this(configRepository, null);
    }

    public Esp32Manager(ConfigRepository configRepository, Esp32Gateway injectedGateway) {
        this.configRepository = configRepository;
        this.injectedGateway = injectedGateway;
    }

    public synchronized void start() {
        if (injectedGateway != null) {
            injectedGateway.setListener(this);
            this.activeGateway = injectedGateway;
            injectedGateway.connect();
            syncCoolingToHardware();
            syncServoToHardware();
            return;
        }

        String savedPort = configRepository.getSerialPort();
        if (savedPort == null || savedPort.isBlank()) {
            log.info("Chua cau hinh cong COM cho ESP32. He thong khoi dong o trang thai cho ket noi.");
            this.activeGateway = null;
            this.latestTelemetry = null;
            return;
        }

        try {
            connectSerial(savedPort);
        } catch (Exception e) {
            log.warn("Khong the tu dong ket noi ESP32 tai {}: {}. He thong o trang thai chua ket noi.", savedPort, e.getMessage());
            this.activeGateway = null;
            this.latestTelemetry = null;
        }
    }

    public synchronized void connectSerial(String serialPort) {
        String port = serialPort == null ? "" : serialPort.trim();
        if (port.isBlank()) {
            throw new IllegalArgumentException("Vui long chon cong COM de ket noi ESP32");
        }

        disconnectSerial();
        configRepository.setSerialPort(port);

        Esp32Gateway next = (injectedGateway != null) ? injectedGateway : new SerialEsp32Gateway(port);
        next.setListener(this);
        this.activeGateway = next;

        try {
            next.connect();
            syncCoolingToHardware();
            syncServoToHardware();
        } catch (RuntimeException ex) {
            next.setListener(null);
            this.activeGateway = null;
            this.latestTelemetry = null;
            throw ex;
        }
    }

    public synchronized void disconnectSerial() {
        if (activeGateway != null) {
            activeGateway.setListener(null);
            activeGateway.disconnect();
            activeGateway = null;
        }
        this.latestTelemetry = null;
    }

    public void syncCoolingToHardware() {
        Esp32Gateway gw = activeGateway;
        if (gw == null || !gw.isConnected()) {
            return;
        }
        CoolingConfig cfg = configRepository.getCoolingConfig();
        gw.setCoolingConfig(cfg);
        gw.setFanMode(cfg.getFanMode(), cfg.getManualFanPwm());
    }

    public void syncServoToHardware() {
        Esp32Gateway gw = activeGateway;
        if (gw == null || !gw.isConnected()) {
            return;
        }
        gw.setServoConfig(configRepository.getServoConfig());
    }

    public void addListener(Esp32EventListener listener) {
        listeners.add(listener);
    }

    public boolean isConnected() {
        return activeGateway != null && activeGateway.isConnected();
    }

    public String getPortInfo() {
        if (activeGateway != null) {
            return activeGateway.getPortInfo();
        }
        String saved = configRepository.getSerialPort();
        return (saved == null || saved.isBlank()) ? "Chưa kết nối" : saved;
    }

    public TelemetryData getLatestTelemetry() {
        return isConnected() ? latestTelemetry : null;
    }

    public HardwareAck ping() {
        return requireConnected().ping();
    }

    public DispenseResult dispenseOne(int timeoutMs) {
        return requireConnected().dispenseOne(timeoutMs);
    }

    public HardwareAck setCoolingConfig(CoolingConfig cfg) {
        return requireConnected().setCoolingConfig(cfg);
    }

    public HardwareAck setFanMode(FanMode mode, int manualPwm) {
        return requireConnected().setFanMode(mode, manualPwm);
    }

    public HardwareAck setServoConfig(ServoConfig cfg) {
        return requireConnected().setServoConfig(cfg);
    }

    public HardwareAck testServo(ServoTarget target) {
        return requireConnected().testServo(target);
    }

    public LaserReading readLaser() {
        return requireConnected().readLaser();
    }

    private Esp32Gateway requireConnected() {
        Esp32Gateway gw = activeGateway;
        if (gw == null || !gw.isConnected()) {
            throw new IllegalStateException("ESP32 chua duoc ket noi");
        }
        return gw;
    }

    @Override
    public void onTelemetry(TelemetryData telemetry) {
        this.latestTelemetry = telemetry;
        for (Esp32EventListener l : listeners) {
            l.onTelemetry(telemetry);
        }
    }

    @Override
    public void onDisconnected(String reason) {
        this.latestTelemetry = null;
        for (Esp32EventListener l : listeners) {
            l.onDisconnected(reason);
        }
    }

    @Override
    public void onHardwareError(String code, String message) {
        for (Esp32EventListener l : listeners) {
            l.onHardwareError(code, message);
        }
    }

    @Override
    public synchronized void close() {
        disconnectSerial();
    }
}
