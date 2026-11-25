package com.fruitvending.payment;

public class PaymentIntent {
    private String orderCode;
    private String qrContent;
    private String qrImageBase64;
    private String checkoutUrl;
    private String provider;
    private boolean mockMode;

    public PaymentIntent() {
    }

    public PaymentIntent(String orderCode, String qrContent, String qrImageBase64,
                         String checkoutUrl, String provider, boolean mockMode) {
        this.orderCode = orderCode;
        this.qrContent = qrContent;
        this.qrImageBase64 = qrImageBase64;
        this.checkoutUrl = checkoutUrl;
        this.provider = provider;
        this.mockMode = mockMode;
    }

    public String getOrderCode() {
        return orderCode;
    }

    public void setOrderCode(String orderCode) {
        this.orderCode = orderCode;
    }

    public String getQrContent() {
        return qrContent;
    }

    public void setQrContent(String qrContent) {
        this.qrContent = qrContent;
    }

    public String getQrImageBase64() {
        return qrImageBase64;
    }

    public void setQrImageBase64(String qrImageBase64) {
        this.qrImageBase64 = qrImageBase64;
    }

    public String getCheckoutUrl() {
        return checkoutUrl;
    }

    public void setCheckoutUrl(String checkoutUrl) {
        this.checkoutUrl = checkoutUrl;
    }

    public String getProvider() {
        return provider;
    }

    public void setProvider(String provider) {
        this.provider = provider;
    }

    public boolean isMockMode() {
        return mockMode;
    }

    public void setMockMode(boolean mockMode) {
        this.mockMode = mockMode;
    }
}
