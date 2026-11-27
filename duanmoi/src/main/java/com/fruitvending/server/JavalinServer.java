package com.fruitvending.server;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fruitvending.service.VendingService;
import io.javalin.Javalin;
import io.javalin.http.HttpStatus;
import io.javalin.http.UnauthorizedResponse;
import io.javalin.http.staticfiles.Location;
import io.javalin.json.JavalinJackson;

import java.util.Map;

public class JavalinServer implements AutoCloseable {
    private final Javalin app;
    private final int port;

    public JavalinServer(int port,
                         ObjectMapper mapper,
                         WebSocketHub wsHub,
                         KioskController kioskController,
                         AuthController authController,
                         AdminController adminController) {
        this.port = port;
        mapper.registerModule(new JavaTimeModule());
        mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

        this.app = Javalin.create(config -> {
            config.jsonMapper(new JavalinJackson(mapper, true));
            config.staticFiles.add("/web", Location.CLASSPATH);
            config.showJavalinBanner = false;
        });

        app.get("/", ctx -> ctx.redirect("/kiosk.html"));
        app.get("/kiosk", ctx -> ctx.redirect("/kiosk.html"));
        app.get("/mobile", ctx -> ctx.redirect("/mobile.html"));

        app.ws("/ws/events", wsHub::configure);
        kioskController.register(app);
        authController.register(app);
        adminController.register(app);

        app.exception(UnauthorizedResponse.class, (e, ctx) ->
                ctx.status(HttpStatus.UNAUTHORIZED).json(Map.of("error", "UNAUTHORIZED", "message", e.getMessage()))
        );
        app.exception(SecurityException.class, (e, ctx) ->
                ctx.status(HttpStatus.UNAUTHORIZED).json(Map.of("error", "UNAUTHORIZED", "message", e.getMessage()))
        );
        app.exception(VendingService.BusyException.class, (e, ctx) ->
                ctx.status(HttpStatus.CONFLICT).json(Map.of("error", "MACHINE_BUSY", "message", e.getMessage()))
        );
        app.exception(IllegalArgumentException.class, (e, ctx) ->
                ctx.status(HttpStatus.BAD_REQUEST).json(Map.of("error", "BAD_REQUEST", "message", e.getMessage()))
        );
        app.exception(IllegalStateException.class, (e, ctx) ->
                ctx.status(HttpStatus.CONFLICT).json(Map.of("error", "INVALID_STATE", "message", e.getMessage()))
        );
        app.exception(Exception.class, (e, ctx) ->
                ctx.status(HttpStatus.INTERNAL_SERVER_ERROR).json(Map.of("error", "INTERNAL_ERROR", "message", e.getMessage() == null ? "Unknown error" : e.getMessage()))
        );
    }

    public void start() {
        app.start("0.0.0.0", port);
    }

    @Override
    public void close() {
        app.stop();
    }
}
