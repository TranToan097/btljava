package com.fruitvending.server;

import com.fruitvending.service.AuthService;
import io.javalin.Javalin;
import io.javalin.http.Context;
import io.javalin.http.UnauthorizedResponse;

import java.util.Map;

public class AuthController {
    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    public void register(Javalin app) {
        app.post("/api/auth/login", this::login);
        app.post("/api/auth/logout", this::logout);
        app.post("/api/auth/change-password", this::changePassword);
    }

    public AuthService.SessionInfo requireSession(Context ctx) {
        String token = extractBearerToken(ctx);
        return authService.validateToken(token)
                .orElseThrow(() -> new UnauthorizedResponse("Phien dang nhap khong hop le hoac da het han"));
    }

    private void login(Context ctx) {
        LoginRequest req = ctx.bodyAsClass(LoginRequest.class);
        AuthService.LoginResult result = authService.login(req.username(), req.password());
        ctx.json(result);
    }

    private void logout(Context ctx) {
        String token = extractBearerToken(ctx);
        authService.logout(token);
        ctx.json(Map.of("ok", true));
    }

    private void changePassword(Context ctx) {
        AuthService.SessionInfo session = requireSession(ctx);
        ChangePasswordRequest req = ctx.bodyAsClass(ChangePasswordRequest.class);
        authService.changePassword(session.username(), req.oldPassword(), req.newPassword());
        ctx.json(Map.of("ok", true, "message", "Đổi mật khẩu thành công"));
    }

    public static String extractBearerToken(Context ctx) {
        String header = ctx.header("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            return header.substring(7).trim();
        }
        return null;
    }

    public record LoginRequest(String username, String password) {
    }

    public record ChangePasswordRequest(String oldPassword, String newPassword) {
    }
}
