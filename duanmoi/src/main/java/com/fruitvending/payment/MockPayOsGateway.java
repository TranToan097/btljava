package com.fruitvending.payment;

import com.fruitvending.model.Order;

/**
 * Cong thanh toan gia lap cho phep test quy trinh QR va bam nut "Da nhan duoc tien".
 */
public class MockPayOsGateway implements PaymentGateway {

    @Override
    public PaymentIntent createPayment(Order order) {
        String qrContent = "PAYOS-MOCK|" + order.getOrderCode() + "|" + order.getTotalAmount() + "VND";
        String qrBase64 = QrCodeUtil.generateQrBase64Png(qrContent, 260);
        return new PaymentIntent(
                order.getOrderCode(),
                qrContent,
                qrBase64,
                "mock://payos/" + order.getOrderCode(),
                getProviderName(),
                true
        );
    }

    @Override
    public boolean isPaid(Order order) {
        return false;
    }

    @Override
    public boolean isMockMode() {
        return true;
    }

    @Override
    public String getProviderName() {
        return "PAYOS_MOCK";
    }
}
