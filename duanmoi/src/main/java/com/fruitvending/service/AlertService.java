package com.fruitvending.service;

import com.fruitvending.config.AppConstants;
import com.fruitvending.model.AlertRecord;
import com.fruitvending.model.AlertSeverity;
import com.fruitvending.model.AlertType;
import com.fruitvending.repository.AlertRepository;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class AlertService {
    private final AlertRepository alertRepository;
    private final EventBroadcaster broadcaster;
    private final Map<AlertType, Instant> lastAlertAt = new ConcurrentHashMap<>();

    public AlertService(AlertRepository alertRepository, EventBroadcaster broadcaster) {
        this.alertRepository = alertRepository;
        this.broadcaster = broadcaster;
    }

    public AlertRecord createAlertWithCooldown(AlertType type, AlertSeverity severity, String message, int cooldownSeconds) {
        Instant now = Instant.now();
        Instant prev = lastAlertAt.get(type);
        if (prev != null && Duration.between(prev, now).getSeconds() < cooldownSeconds) {
            return null;
        }
        lastAlertAt.put(type, now);
        return createAlert(type, severity, message);
    }

    public AlertRecord createOverTempAlert(double temp, double threshold) {
        String msg = String.format("Cảnh báo quá nhiệt khoang trái cây: %.1f°C (ngưỡng cho phép: %.1f°C)", temp, threshold);
        return createAlertWithCooldown(
                AlertType.OVER_TEMP,
                AlertSeverity.WARNING,
                msg,
                AppConstants.DEFAULT_ALERT_COOLDOWN_SECONDS
        );
    }

    public AlertRecord createAlert(AlertType type, AlertSeverity severity, String message) {
        AlertRecord record = alertRepository.insert(type, severity, message, Instant.now().toString());
        broadcaster.broadcast("ALERT_CREATED", record);
        return record;
    }

    public List<AlertRecord> getRecentAlerts(int limit) {
        return alertRepository.findRecent(limit);
    }

    public int getUnreadCount() {
        return alertRepository.countUnread();
    }

    public void acknowledge(long id) {
        alertRepository.acknowledge(id);
    }

    public void acknowledgeAll() {
        alertRepository.acknowledgeAll();
    }
}
