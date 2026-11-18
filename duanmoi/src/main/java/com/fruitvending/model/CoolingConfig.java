package com.fruitvending.model;

public class CoolingConfig {
    private FanMode fanMode;
    private int manualFanPwm;
    private double autoTempMin;
    private double autoTempMax;
    private int fanMinPwm;
    private int fanMaxPwm;
    private double alertTempMax;
    private int envLogIntervalSec;

    public CoolingConfig() {
    }

    public CoolingConfig(FanMode fanMode, int manualFanPwm, double autoTempMin, double autoTempMax,
                         int fanMinPwm, int fanMaxPwm, double alertTempMax, int envLogIntervalSec) {
        this.fanMode = fanMode;
        this.manualFanPwm = manualFanPwm;
        this.autoTempMin = autoTempMin;
        this.autoTempMax = autoTempMax;
        this.fanMinPwm = fanMinPwm;
        this.fanMaxPwm = fanMaxPwm;
        this.alertTempMax = alertTempMax;
        this.envLogIntervalSec = envLogIntervalSec;
    }

    public FanMode getFanMode() {
        return fanMode;
    }

    public void setFanMode(FanMode fanMode) {
        this.fanMode = fanMode;
    }

    public int getManualFanPwm() {
        return manualFanPwm;
    }

    public void setManualFanPwm(int manualFanPwm) {
        this.manualFanPwm = manualFanPwm;
    }

    public double getAutoTempMin() {
        return autoTempMin;
    }

    public void setAutoTempMin(double autoTempMin) {
        this.autoTempMin = autoTempMin;
    }

    public double getAutoTempMax() {
        return autoTempMax;
    }

    public void setAutoTempMax(double autoTempMax) {
        this.autoTempMax = autoTempMax;
    }

    public int getFanMinPwm() {
        return fanMinPwm;
    }

    public void setFanMinPwm(int fanMinPwm) {
        this.fanMinPwm = fanMinPwm;
    }

    public int getFanMaxPwm() {
        return fanMaxPwm;
    }

    public void setFanMaxPwm(int fanMaxPwm) {
        this.fanMaxPwm = fanMaxPwm;
    }

    public double getAlertTempMax() {
        return alertTempMax;
    }

    public void setAlertTempMax(double alertTempMax) {
        this.alertTempMax = alertTempMax;
    }

    public int getEnvLogIntervalSec() {
        return envLogIntervalSec;
    }

    public void setEnvLogIntervalSec(int envLogIntervalSec) {
        this.envLogIntervalSec = envLogIntervalSec;
    }
}
