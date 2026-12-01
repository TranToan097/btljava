package com.fruitvending;

import com.fruitvending.config.AppConstants;
import com.fruitvending.hardware.Esp32EventListener;
import com.fruitvending.hardware.Esp32Gateway;
import com.fruitvending.model.CoolingConfig;
import com.fruitvending.model.DispenseResult;
import com.fruitvending.model.FanMode;
import com.fruitvending.model.HardwareAck;
import com.fruitvending.model.LaserReading;
import com.fruitvending.model.ServoConfig;
import com.fruitvending.model.ServoTarget;
import com.fruitvending.model.TelemetryData;

import java.time.Instant;
import java.util.Map;

/**
 * Doi tuong gia lap ESP32 chi dung trong Unit Test (khong nam trong production code).
 */
class FakeEsp32Gateway implements Esp32Gateway {
    private boolean connected;
    private Esp32EventListener listener;
    private int forceJamCount = 0;
    private FanMode fanMode = FanMode.AUTO;
    private int manualFanPwm = AppConstants.DEFAULT_MANUAL_FAN_PWM;

    @Override
    public void connect() {
        connected = true;
    }

    @Override
    public void disconnect() {
        connected = false;
    }

    @Override
    public boolean isConnected() {
        return connected;
    }

    @Override
    public String getPortInfo() {
        return "TEST-COM";
    }

    @Override
    public HardwareAck ping() {
        return new HardwareAck("p-test", true, "PONG", Map.of());
    }

    @Override
    public DispenseResult dispenseOne(int timeoutMs) {
        if (forceJamCount > 0) {
            forceJamCount--;
            return new DispenseResult("d-test", DispenseResult.Status.JAM, 50, "Test jam");
        }
        return new DispenseResult("d-test", DispenseResult.Status.OK, 20, "OK");
    }

    @Override
    public HardwareAck setCoolingConfig(CoolingConfig config) {
        return new HardwareAck("c-test", true, "OK", Map.of());
    }

    @Override
    public HardwareAck setFanMode(FanMode mode, int manualPwm) {
        this.fanMode = mode;
        this.manualFanPwm = manualPwm;
        emitTelemetry(6.0, 70.0, false);
        return new HardwareAck("f-test", true, "OK", Map.of("fanPwm", manualPwm));
    }

    @Override
    public HardwareAck setServoConfig(ServoConfig config) {
        this.lastServoConfig = config;
        return new HardwareAck("s-test", true, "OK", Map.of());
    }

    private ServoConfig lastServoConfig;
    private ServoTarget lastTestedTarget;

    ServoConfig getLastServoConfig() {
        return lastServoConfig;
    }

    ServoTarget getLastTestedTarget() {
        return lastTestedTarget;
    }

    @Override
    public HardwareAck testServo(ServoTarget target) {
        this.lastTestedTarget = target;
        return new HardwareAck("t-test", true, "OK", Map.of("servo", target.name()));
    }

    @Override
    public LaserReading readLaser() {
        return new LaserReading(false, Instant.now().toString());
    }

    @Override
    public void setListener(Esp32EventListener listener) {
        this.listener = listener;
    }

    void setForceJamCount(int count) {
        this.forceJamCount = Math.max(0, count);
    }

    void emitTelemetry(double temp, double humidity, boolean laserBlocked) {
        if (listener != null) {
            int pwm = (fanMode == FanMode.MANUAL) ? manualFanPwm : 50;
            listener.onTelemetry(new TelemetryData(temp, humidity, fanMode, pwm, laserBlocked, 1000L, Instant.now().toString()));
        }
    }
}
