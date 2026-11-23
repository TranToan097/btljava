package com.fruitvending.model;

public class PayOsConfig {
    private PayOsMode mode;
    private String clientId;
    private String apiKey;
    private String checksumKey;

    public PayOsConfig() {
    }

    public PayOsConfig(PayOsMode mode, String clientId, String apiKey, String checksumKey) {
        this.mode = mode;
        this.clientId = clientId;
        this.apiKey = apiKey;
        this.checksumKey = checksumKey;
    }

    public PayOsMode getMode() {
        return mode;
    }

    public void setMode(PayOsMode mode) {
        this.mode = mode;
    }

    public String getClientId() {
        return clientId;
    }

    public void setClientId(String clientId) {
        this.clientId = clientId;
    }

    public String getApiKey() {
        return apiKey;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }

    public String getChecksumKey() {
        return checksumKey;
    }

    public void setChecksumKey(String checksumKey) {
        this.checksumKey = checksumKey;
    }
}
