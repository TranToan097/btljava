package com.fruitvending.service;

import com.fruitvending.model.InventoryLog;
import com.fruitvending.model.ProductConfig;
import com.fruitvending.repository.ConfigRepository;
import com.fruitvending.repository.InventoryLogRepository;

import java.time.Instant;
import java.util.List;

public class InventoryService {
    private final ConfigRepository configRepository;
    private final InventoryLogRepository inventoryLogRepository;

    public InventoryService(ConfigRepository configRepository, InventoryLogRepository inventoryLogRepository) {
        this.configRepository = configRepository;
        this.inventoryLogRepository = inventoryLogRepository;
    }

    public synchronized ProductConfig getProductConfig() {
        return configRepository.getProductConfig();
    }

    public synchronized ProductConfig updateProductConfig(String name, int unitPrice, int maxCapacity, int laserTimeoutMs, int dispenseMaxRetry) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Ten san pham khong duoc de trong");
        }
        if (unitPrice < 1000) {
            throw new IllegalArgumentException("Don gia toi thieu la 1.000 VND");
        }
        if (maxCapacity < 1 || maxCapacity > 100) {
            throw new IllegalArgumentException("Suc chua toi da phai trong khoang 1..100");
        }
        if (laserTimeoutMs < 1000 || laserTimeoutMs > 30000) {
            throw new IllegalArgumentException("Timeout laser phai trong khoang 1000..30000 ms");
        }
        if (dispenseMaxRetry < 0 || dispenseMaxRetry > 3) {
            throw new IllegalArgumentException("So lan thu lai phai trong khoang 0..3");
        }

        ProductConfig cfg = new ProductConfig(name.trim(), unitPrice, maxCapacity, laserTimeoutMs, dispenseMaxRetry);
        configRepository.saveProductConfig(cfg);

        int current = configRepository.getCurrentStock();
        if (current > maxCapacity) {
            configRepository.setCurrentStock(maxCapacity);
            inventoryLogRepository.insert(
                    maxCapacity - current,
                    current,
                    maxCapacity,
                    "Dieu chinh giam suc chua toi da xuong " + maxCapacity,
                    "admin",
                    Instant.now().toString()
            );
        }
        return cfg;
    }

    public synchronized int getCurrentStock() {
        return configRepository.getCurrentStock();
    }

    public synchronized int fillStock(int newStock, String reason, String actor) {
        ProductConfig cfg = configRepository.getProductConfig();
        if (newStock < 0 || newStock > cfg.getMaxCapacity()) {
            throw new IllegalArgumentException("So luong ton phai tu 0 den " + cfg.getMaxCapacity());
        }
        int before = configRepository.getCurrentStock();
        configRepository.setCurrentStock(newStock);
        inventoryLogRepository.insert(
                newStock - before,
                before,
                newStock,
                (reason == null || reason.isBlank()) ? "Nap ton kho thu cong" : reason.trim(),
                (actor == null || actor.isBlank()) ? "admin" : actor,
                Instant.now().toString()
        );
        return newStock;
    }

    public synchronized int consumeOneForSale(String orderCode) {
        int before = configRepository.getCurrentStock();
        int after = Math.max(0, before - 1);
        configRepository.setCurrentStock(after);
        inventoryLogRepository.insert(
                after - before,
                before,
                after,
                "Ban hang don " + orderCode,
                "kiosk",
                Instant.now().toString()
        );
        return after;
    }

    public List<InventoryLog> getRecentLogs(int limit) {
        return inventoryLogRepository.findRecent(limit);
    }
}
