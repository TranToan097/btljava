package com.fruitvending.model;

public class ProductConfig {
    private String productName;
    private int unitPrice;
    private int maxCapacity;
    private int laserTimeoutMs;
    private int dispenseMaxRetry;

    public ProductConfig() {
    }

    public ProductConfig(String productName, int unitPrice, int maxCapacity, int laserTimeoutMs, int dispenseMaxRetry) {
        this.productName = productName;
        this.unitPrice = unitPrice;
        this.maxCapacity = maxCapacity;
        this.laserTimeoutMs = laserTimeoutMs;
        this.dispenseMaxRetry = dispenseMaxRetry;
    }

    public String getProductName() {
        return productName;
    }

    public void setProductName(String productName) {
        this.productName = productName;
    }

    public int getUnitPrice() {
        return unitPrice;
    }

    public void setUnitPrice(int unitPrice) {
        this.unitPrice = unitPrice;
    }

    public int getMaxCapacity() {
        return maxCapacity;
    }

    public void setMaxCapacity(int maxCapacity) {
        this.maxCapacity = maxCapacity;
    }

    public int getLaserTimeoutMs() {
        return laserTimeoutMs;
    }

    public void setLaserTimeoutMs(int laserTimeoutMs) {
        this.laserTimeoutMs = laserTimeoutMs;
    }

    public int getDispenseMaxRetry() {
        return dispenseMaxRetry;
    }

    public void setDispenseMaxRetry(int dispenseMaxRetry) {
        this.dispenseMaxRetry = dispenseMaxRetry;
    }
}
