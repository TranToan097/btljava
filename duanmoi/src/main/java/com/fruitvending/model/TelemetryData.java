package com.fruitvending.model;

public class TelemetryData {
    private Double temp;
    private Double humidity;
    private FanMode fanMode;
    private int fanPwm;
    private Boolean laserEnabled;
    private Boolean laserBlocked;
    private Double servo13CurrentA;
    private Double servo2CurrentA;
    private Double servo13PeakA;
    private Double servo2PeakA;
    private long uptimeMs;
    private String updatedAt;

    public TelemetryData() {
    }

    public TelemetryData(Double temp, Double humidity, FanMode fanMode, int fanPwm,
                         Boolean laserBlocked, long uptimeMs, String updatedAt) {
        this(temp, humidity, fanMode, fanPwm, null, laserBlocked, null, null, null, null, uptimeMs, updatedAt);
    }

    public TelemetryData(Double temp, Double humidity, FanMode fanMode, int fanPwm,
                         Boolean laserEnabled, Boolean laserBlocked,
                         Double servo13CurrentA, Double servo2CurrentA,
                         Double servo13PeakA, Double servo2PeakA,
                         long uptimeMs, String updatedAt) {
        this.temp = temp;
        this.humidity = humidity;
        this.fanMode = fanMode;
        this.fanPwm = fanPwm;
        this.laserEnabled = laserEnabled;
        this.laserBlocked = laserBlocked;
        this.servo13CurrentA = servo13CurrentA;
        this.servo2CurrentA = servo2CurrentA;
        this.servo13PeakA = servo13PeakA;
        this.servo2PeakA = servo2PeakA;
        this.uptimeMs = uptimeMs;
        this.updatedAt = updatedAt;
    }

    public Double getTemp() {
        return temp;
    }

    public void setTemp(Double temp) {
        this.temp = temp;
    }

    public Double getHumidity() {
        return humidity;
    }

    public void setHumidity(Double humidity) {
        this.humidity = humidity;
    }

    public FanMode getFanMode() {
        return fanMode;
    }

    public void setFanMode(FanMode fanMode) {
        this.fanMode = fanMode;
    }

    public int getFanPwm() {
        return fanPwm;
    }

    public void setFanPwm(int fanPwm) {
        this.fanPwm = fanPwm;
    }

    public Boolean getLaserEnabled() {
        return laserEnabled;
    }

    public void setLaserEnabled(Boolean laserEnabled) {
        this.laserEnabled = laserEnabled;
    }

    public Boolean getLaserBlocked() {
        return laserBlocked;
    }

    public void setLaserBlocked(Boolean laserBlocked) {
        this.laserBlocked = laserBlocked;
    }

    public Double getServo13CurrentA() {
        return servo13CurrentA;
    }

    public void setServo13CurrentA(Double servo13CurrentA) {
        this.servo13CurrentA = servo13CurrentA;
    }

    public Double getServo2CurrentA() {
        return servo2CurrentA;
    }

    public void setServo2CurrentA(Double servo2CurrentA) {
        this.servo2CurrentA = servo2CurrentA;
    }

    public Double getServo13PeakA() {
        return servo13PeakA;
    }

    public void setServo13PeakA(Double servo13PeakA) {
        this.servo13PeakA = servo13PeakA;
    }

    public Double getServo2PeakA() {
        return servo2PeakA;
    }

    public void setServo2PeakA(Double servo2PeakA) {
        this.servo2PeakA = servo2PeakA;
    }

    public long getUptimeMs() {
        return uptimeMs;
    }

    public void setUptimeMs(long uptimeMs) {
        this.uptimeMs = uptimeMs;
    }

    public String getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(String updatedAt) {
        this.updatedAt = updatedAt;
    }
}
