package com.fruitvending.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fruitvending.model.Order;
import com.fruitvending.model.PayOsConfig;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HexFormat;

/**
 * Khung tich hop PayOS v2 API that (su dung java.net.http.HttpClient + HMAC-SHA256).
 * Yeu cau dien du Client ID, API Key va Checksum Key trong phan Cai dat Admin.
 */
public class RealPayOsGateway implements PaymentGateway {
    private static final String PAYOS_API_URL = "https://api-merchant.payos.vn/v2/payment-requests";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final PayOsConfig config;
    private final HttpClient httpClient;

    public RealPayOsGateway(PayOsConfig config) {
        this.config = config;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    @Override
    public PaymentIntent createPayment(Order order) {
        validateKeys();
        try {
            long numericOrderCode = Math.abs(order.getOrderCode().hashCode() & 0x7FFFFFFFL);
            if (numericOrderCode == 0) {
                numericOrderCode = System.currentTimeMillis() % 1_000_000_000L;
            }
            String description = "TraiCay " + order.getOrderCode();
            if (description.length() > 25) {
                description = description.substring(0, 25);
            }
            String cancelUrl = "http://localhost:8081/kiosk";
            String returnUrl = "http://localhost:8081/kiosk";

            String rawSignature = "amount=" + order.getTotalAmount()
                    + "&cancelUrl=" + cancelUrl
                    + "&description=" + description
                    + "&orderCode=" + numericOrderCode
                    + "&returnUrl=" + returnUrl;
            String signature = hmacSha256(rawSignature, config.getChecksumKey());

            ObjectNode body = MAPPER.createObjectNode();
            body.put("orderCode", numericOrderCode);
            body.put("amount", order.getTotalAmount());
            body.put("description", description);
            body.put("cancelUrl", cancelUrl);
            body.put("returnUrl", returnUrl);
            body.put("signature", signature);

            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(PAYOS_API_URL))
                    .timeout(Duration.ofSeconds(15))
                    .header("Content-Type", "application/json")
                    .header("x-client-id", config.getClientId())
                    .header("x-api-key", config.getApiKey())
                    .POST(HttpRequest.BodyPublishers.ofString(MAPPER.writeValueAsString(body)))
                    .build();

            HttpResponse<String> res = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            JsonNode json = MAPPER.readTree(res.body());
            if (res.statusCode() >= 400 || !"00".equals(json.path("code").asText())) {
                throw new IllegalStateException("PayOS API loi: " + json.path("desc").asText(res.body()));
            }
            JsonNode data = json.path("data");
            String qrCode = data.path("qrCode").asText("");
            String checkoutUrl = data.path("checkoutUrl").asText("");
            String qrImageBase64 = QrCodeUtil.generateQrBase64Png(qrCode.isBlank() ? checkoutUrl : qrCode, 260);
            return new PaymentIntent(order.getOrderCode(), qrCode, qrImageBase64, checkoutUrl, getProviderName(), false);
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Khong the tao don PayOS Live: " + e.getMessage(), e);
        }
    }

    @Override
    public boolean isPaid(Order order) {
        validateKeys();
        // Co the mo rong polling GET /v2/payment-requests/{id} hoac Webhook PayOS tai day
        return false;
    }

    @Override
    public boolean isMockMode() {
        return false;
    }

    @Override
    public String getProviderName() {
        return "PAYOS_LIVE";
    }

    private void validateKeys() {
        if (isBlank(config.getClientId()) || isBlank(config.getApiKey()) || isBlank(config.getChecksumKey())) {
            throw new IllegalStateException("Chua cau hinh du Client ID / API Key / Checksum Key cho PayOS Live");
        }
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static String hmacSha256(String data, String key) throws Exception {
        Mac sha256 = Mac.getInstance("HmacSHA256");
        SecretKeySpec secretKey = new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        sha256.init(secretKey);
        return HexFormat.of().formatHex(sha256.doFinal(data.getBytes(StandardCharsets.UTF_8)));
    }
}
