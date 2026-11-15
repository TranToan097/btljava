package com.fruitvending.model;

public class AlertRecord {
    private long id;
    private AlertType alertType;
    private AlertSeverity severity;
    private String message;
    private boolean acknowledged;
    private String createdAt;

    public AlertRecord() {
    }

    public AlertRecord(long id, AlertType alertType, AlertSeverity severity, String message, boolean acknowledged, String createdAt) {
        this.id = id;
        this.alertType = alertType;
        this.severity = severity;
        this.message = message;
        this.acknowledged = acknowledged;
        this.createdAt = createdAt;
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public AlertType getAlertType() {
        return alertType;
    }

    public void setAlertType(AlertType alertType) {
        this.alertType = alertType;
    }

    public AlertSeverity getSeverity() {
        return severity;
    }

    public void setSeverity(AlertSeverity severity) {
        this.severity = severity;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public boolean isAcknowledged() {
        return acknowledged;
    }

    public void setAcknowledged(boolean acknowledged) {
        this.acknowledged = acknowledged;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(String createdAt) {
        this.createdAt = createdAt;
    }
}
