package com.fruitvending.server;

import com.fruitvending.model.Order;
import com.fruitvending.service.VendingService;
import io.javalin.Javalin;
import io.javalin.http.Context;

import java.util.Map;

public class KioskController {
    private final VendingService vendingService;

    public KioskController(VendingService vendingService) {
        this.vendingService = vendingService;
    }

    public void register(Javalin app) {
        app.get("/api/kiosk/status", this::getStatus);
        app.post("/api/kiosk/orders", this::createOrder);
        app.post("/api/kiosk/orders/{code}/simulate-paid", this::simulatePaid);
        app.post("/api/kiosk/orders/{code}/cancel", this::cancelOrder);
    }

    private void getStatus(Context ctx) {
        ctx.json(vendingService.getKioskStatus());
    }

    private void createOrder(Context ctx) {
        CreateOrderRequest req = ctx.bodyAsClass(CreateOrderRequest.class);
        VendingService.CreateOrderResponse resp = vendingService.createOrder(req.quantity());
        ctx.status(201).json(resp);
    }

    private void simulatePaid(Context ctx) {
        String code = ctx.pathParam("code");
        Order order = vendingService.confirmPaymentAndDispense(code, true);
        ctx.json(Map.of("order", order, "message", "Đã xác nhận thanh toán giả lập, đang đẩy dĩa"));
    }

    private void cancelOrder(Context ctx) {
        String code = ctx.pathParam("code");
        vendingService.cancelActiveOrder(code);
        ctx.json(Map.of("ok", true, "message", "Đã hủy giao dịch"));
    }

    public record CreateOrderRequest(int quantity) {
    }
}
