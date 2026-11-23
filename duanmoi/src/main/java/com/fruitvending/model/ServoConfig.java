package com.fruitvending.model;

import com.fruitvending.config.AppConstants;

/**
 * Cau hinh goc kep/nha cho 2 servo 180 do (GPIO 15, 16),
 * xung + thoi gian day/rut cho servo 360 do (GPIO 18),
 * va tuy chon bat/tat che do phat hien bang laser.
 */
public class ServoConfig {
    private int servo1OpenAngle;
    private int servo1ClampAngle;
    private int servo2OpenAngle;
    private int servo2ClampAngle;
    private int servo3StopUs;
    private int servo3PushPulseUs;
    private int servo3PushDurationMs;
    private int servo3RetractPulseUs;
    private int servo3RetractDurationMs;
    private boolean laserEnabled = AppConstants.DEFAULT_LASER_ENABLED;

    public ServoConfig() {
    }

    public ServoConfig(int servo1OpenAngle, int servo1ClampAngle,
                       int servo2OpenAngle, int servo2ClampAngle,
                       int servo3StopUs, int servo3PushPulseUs, int servo3PushDurationMs,
                       int servo3RetractPulseUs, int servo3RetractDurationMs) {
        this(servo1OpenAngle, servo1ClampAngle, servo2OpenAngle, servo2ClampAngle,
                servo3StopUs, servo3PushPulseUs, servo3PushDurationMs,
                servo3RetractPulseUs, servo3RetractDurationMs, AppConstants.DEFAULT_LASER_ENABLED);
    }

    public ServoConfig(int servo1OpenAngle, int servo1ClampAngle,
                       int servo2OpenAngle, int servo2ClampAngle,
                       int servo3StopUs, int servo3PushPulseUs, int servo3PushDurationMs,
                       int servo3RetractPulseUs, int servo3RetractDurationMs,
                       boolean laserEnabled) {
        this.servo1OpenAngle = servo1OpenAngle;
        this.servo1ClampAngle = servo1ClampAngle;
        this.servo2OpenAngle = servo2OpenAngle;
        this.servo2ClampAngle = servo2ClampAngle;
        this.servo3StopUs = servo3StopUs;
        this.servo3PushPulseUs = servo3PushPulseUs;
        this.servo3PushDurationMs = servo3PushDurationMs;
        this.servo3RetractPulseUs = servo3RetractPulseUs;
        this.servo3RetractDurationMs = servo3RetractDurationMs;
        this.laserEnabled = laserEnabled;
    }

    public int getServo1OpenAngle() {
        return servo1OpenAngle;
    }

    public void setServo1OpenAngle(int servo1OpenAngle) {
        this.servo1OpenAngle = servo1OpenAngle;
    }

    public int getServo1ClampAngle() {
        return servo1ClampAngle;
    }

    public void setServo1ClampAngle(int servo1ClampAngle) {
        this.servo1ClampAngle = servo1ClampAngle;
    }

    public int getServo2OpenAngle() {
        return servo2OpenAngle;
    }

    public void setServo2OpenAngle(int servo2OpenAngle) {
        this.servo2OpenAngle = servo2OpenAngle;
    }

    public int getServo2ClampAngle() {
        return servo2ClampAngle;
    }

    public void setServo2ClampAngle(int servo2ClampAngle) {
        this.servo2ClampAngle = servo2ClampAngle;
    }

    public int getServo3StopUs() {
        return servo3StopUs;
    }

    public void setServo3StopUs(int servo3StopUs) {
        this.servo3StopUs = servo3StopUs;
    }

    public int getServo3PushPulseUs() {
        return servo3PushPulseUs;
    }

    public void setServo3PushPulseUs(int servo3PushPulseUs) {
        this.servo3PushPulseUs = servo3PushPulseUs;
    }

    public int getServo3PushDurationMs() {
        return servo3PushDurationMs;
    }

    public void setServo3PushDurationMs(int servo3PushDurationMs) {
        this.servo3PushDurationMs = servo3PushDurationMs;
    }

    public int getServo3RetractPulseUs() {
        return servo3RetractPulseUs;
    }

    public void setServo3RetractPulseUs(int servo3RetractPulseUs) {
        this.servo3RetractPulseUs = servo3RetractPulseUs;
    }

    public int getServo3RetractDurationMs() {
        return servo3RetractDurationMs;
    }

    public void setServo3RetractDurationMs(int servo3RetractDurationMs) {
        this.servo3RetractDurationMs = servo3RetractDurationMs;
    }

    public boolean isLaserEnabled() {
        return laserEnabled;
    }

    public void setLaserEnabled(boolean laserEnabled) {
        this.laserEnabled = laserEnabled;
    }
}
