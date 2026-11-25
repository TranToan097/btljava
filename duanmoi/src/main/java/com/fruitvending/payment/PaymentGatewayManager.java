package com.fruitvending.payment;

import com.fruitvending.model.Order;
import com.fruitvending.model.PayOsConfig;
import com.fruitvending.model.PayOsMode;
import com.fruitvending.repository.ConfigRepository;

public class PaymentGatewayManager {
    private final ConfigRepository configRepository;
    private final MockPayOsGateway mockGateway = new MockPayOsGateway();

    public PaymentGatewayManager(ConfigRepository configRepository) {
        this.configRepository = configRepository;
    }

    public PaymentGateway currentGateway() {
        PayOsConfig cfg = configRepository.getPayOsConfig();
        if (cfg.getMode() == PayOsMode.LIVE) {
            return new RealPayOsGateway(cfg);
        }
        return mockGateway;
    }

    public PayOsMode getMode() {
        return configRepository.getPayOsConfig().getMode();
    }

    public PaymentIntent createPayment(Order order) {
        return currentGateway().createPayment(order);
    }
}
