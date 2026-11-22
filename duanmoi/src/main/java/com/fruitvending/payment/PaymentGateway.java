package com.fruitvending.payment;

import com.fruitvending.model.Order;

public interface PaymentGateway {
    PaymentIntent createPayment(Order order);

    boolean isPaid(Order order);

    boolean isMockMode();

    String getProviderName();
}
