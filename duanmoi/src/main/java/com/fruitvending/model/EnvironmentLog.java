package com.fruitvending.model;

public class EnvironmentLog {
    private long id;
    private double temperature;
    private double humidity;
    private FanMode fanMode;
    private int fanPwm;
    private String recordedAt;

    public EnvironmentLog() {
    }

    public EnvironmentLog(long id, double temperature, double humidity, FanMode fanMode, int fanPwm, String recordedAt) {
        this.id = id;
        this.temperature = temperature;
        this.humidity = humidity;
        this.fanMode = fanMode;
        this.fanPwm = fanPwm;
        this.recordedAt = recordedAt;
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public double getTemperature() {
        return temperature;
    }

    public void setTemperature(double temperature) {
        this.temperature = temperature;
    }

    public double getHumidity() {
        return humidity;
    }

    public void setHumidity(double humidity) {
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

    public String getRecordedAt() {
        return recordedAt;
    }

    public void setRecordedAt(String recordedAt) {
        this.recordedAt = recordedAt;
    }
}
