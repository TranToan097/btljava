package com.fruitvending.server;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fruitvending.service.EventBroadcaster;
import io.javalin.websocket.WsConfig;
import io.javalin.websocket.WsContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.TimeUnit;

public class WebSocketHub implements EventBroadcaster {
    private static final Logger log = LoggerFactory.getLogger(WebSocketHub.class);

    private final Set<WsContext> clients = new CopyOnWriteArraySet<>();
    private final ObjectMapper mapper;

    public WebSocketHub(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public void configure(WsConfig ws) {
        ws.onConnect(ctx -> {
            ctx.enableAutomaticPings(20, TimeUnit.SECONDS);
            clients.add(ctx);
        });
        ws.onClose(clients::remove);
        ws.onError(ctx -> clients.remove(ctx));
    }

    @Override
    public void broadcast(String eventType, Object data) {
        if (clients.isEmpty()) {
            return;
        }
        try {
            Map<String, Object> envelope = new LinkedHashMap<>();
            envelope.put("type", eventType);
            envelope.put("timestamp", Instant.now().toString());
            envelope.put("data", data);
            String json = mapper.writeValueAsString(envelope);

            for (WsContext ctx : clients) {
                try {
                    if (ctx.session.isOpen()) {
                        ctx.send(json);
                    } else {
                        clients.remove(ctx);
                    }
                } catch (Exception e) {
                    clients.remove(ctx);
                }
            }
        } catch (Exception e) {
            log.warn("Khong the gui su kien WebSocket {}: {}", eventType, e.getMessage());
        }
    }
}
