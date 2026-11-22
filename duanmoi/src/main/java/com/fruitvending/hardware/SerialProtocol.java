package com.fruitvending.hardware;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fruitvending.model.CoolingConfig;
import com.fruitvending.model.DispenseResult;
import com.fruitvending.model.FanMode;
import com.fruitvending.model.HardwareAck;
import com.fruitvending.model.ServoConfig;
import com.fruitvending.model.ServoTarget;
import com.fruitvending.model.TelemetryData;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Bo ma hoa/giai ma giao thuc NDJSON  đến ESP32
 */
public final class SerialProtocol {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private SerialProtocol() {
    }

    public static String encodePing(String reqId) {
        ObjectNode node = MAPPER.createObjectNode();
        node.put("cmd", "PING");
        node.put("reqId", reqId);
        return toJsonLine(node);
    }

    public static String encodeDispense(String reqId, int timeoutMs) {
        ObjectNode node = MAPPER.createObjectNode();
        node.put("cmd", "DISPENSE");
        node.put("reqId", reqId);
        node.put("timeoutMs", timeoutMs);
        return toJsonLine(node);
    }

    public static String encodeCoolingConfig(String reqId, CoolingConfig cfg) {
        ObjectNode node = MAPPER.createObjectNode();
        node.put("cmd", "SET_COOLING_CONFIG");
        node.put("reqId", reqId);
        node.put("targetMin", cfg.getAutoTempMin());
        node.put("targetMax", cfg.getAutoTempMax());
        node.put("fanMinPwm", cfg.getFanMinPwm());
        node.put("fanMaxPwm", cfg.getFanMaxPwm());
        return toJsonLine(node);
    }

    public static String encodeFanMode(String reqId, FanMode mode, int manualPwm) {
        ObjectNode node = MAPPER.createObjectNode();
        node.put("cmd", "SET_FAN_MODE");
        node.put("reqId", reqId);
        node.put("mode", mode.name());
        node.put("manualPwm", Math.max(0, Math.min(100, manualPwm)));
        return toJsonLine(node);
    }

    public static String encodeTestServo(String reqId, ServoTarget target) {
        ObjectNode node = MAPPER.createObjectNode();
        node.put("cmd", "TEST_SERVO");
        node.put("reqId", reqId);
        node.put("servoId", target.name());
        return toJsonLine(node);
    }

    public static String encodeServoConfig(String reqId, ServoConfig cfg) {
        ObjectNode node = MAPPER.createObjectNode();
        node.put("cmd", "SET_SERVO_CONFIG");
        node.put("reqId", reqId);
        node.put("servo1OpenAngle", cfg.getServo1OpenAngle());
        node.put("servo1ClampAngle", cfg.getServo1ClampAngle());
        node.put("servo2OpenAngle", cfg.getServo2OpenAngle());
        node.put("servo2ClampAngle", cfg.getServo2ClampAngle());
        node.put("servo3StopUs", cfg.getServo3StopUs());
        node.put("servo3PushPulseUs", cfg.getServo3PushPulseUs());
        node.put("servo3PushDurationMs", cfg.getServo3PushDurationMs());
        node.put("servo3RetractPulseUs", cfg.getServo3RetractPulseUs());
        node.put("servo3RetractDurationMs", cfg.getServo3RetractDurationMs());
        node.put("laserEnabled", cfg.isLaserEnabled());
        return toJsonLine(node);
    }

    public static String encodeReadLaser(String reqId) {
        ObjectNode node = MAPPER.createObjectNode();
        node.put("cmd", "READ_LASER");
        node.put("reqId", reqId);
        return toJsonLine(node);
    }

    public static JsonNode parseLine(String line) throws JsonProcessingException {
        return MAPPER.readTree(line);
    }

    public static TelemetryData parseTelemetry(JsonNode node) {
        FanMode mode = FanMode.AUTO;
        if (node.hasNonNull("fanMode")) {
            try {
                mode = FanMode.valueOf(node.get("fanMode").asText("AUTO").toUpperCase());
            } catch (IllegalArgumentException ignored) {
            }
        }
        boolean dhtValid = node.path("dhtValid").asBoolean(true);
        Double temp = (dhtValid && node.hasNonNull("temp")) ? node.get("temp").asDouble() : null;
        Double humidity = (dhtValid && node.hasNonNull("humidity")) ? node.get("humidity").asDouble() : null;
        Boolean laserEnabled = node.hasNonNull("laserEnabled") ? node.get("laserEnabled").asBoolean() : null;
        Boolean laserBlocked = node.hasNonNull("laserBlocked") ? node.get("laserBlocked").asBoolean() : null;
        Double s13Cur = node.hasNonNull("servo13CurrentA") ? node.get("servo13CurrentA").asDouble() : null;
        Double s2Cur = node.hasNonNull("servo2CurrentA") ? node.get("servo2CurrentA").asDouble() : null;
        Double s13Peak = node.hasNonNull("servo13PeakA") ? node.get("servo13PeakA").asDouble() : null;
        Double s2Peak = node.hasNonNull("servo2PeakA") ? node.get("servo2PeakA").asDouble() : null;

        return new TelemetryData(
                temp,
                humidity,
                mode,
                node.path("fanPwm").asInt(0),
                laserEnabled,
                laserBlocked,
                s13Cur,
                s2Cur,
                s13Peak,
                s2Peak,
                node.path("uptimeMs").asLong(0L),
                Instant.now().toString()
        );
    }

    public static DispenseResult parseDispenseResult(JsonNode node) {
        String reqId = node.path("reqId").asText("");
        String rawStatus = node.path("status").asText("ERROR").toUpperCase();
        DispenseResult.Status status;
        try {
            status = DispenseResult.Status.valueOf(rawStatus);
        } catch (IllegalArgumentException e) {
            status = DispenseResult.Status.ERROR;
        }
        long elapsedMs = node.path("elapsedMs").asLong(0L);
        String msg = node.path("message").asText("");
        return new DispenseResult(reqId, status, elapsedMs, msg);
    }

    @SuppressWarnings("unchecked")
    public static HardwareAck parseAck(JsonNode node) {
        String reqId = node.path("reqId").asText("");
        boolean ok = node.path("ok").asBoolean(false);
        String message = node.path("message").asText("");
        Map<String, Object> data = Collections.emptyMap();
        if (node.has("data") && node.get("data").isObject()) {
            data = MAPPER.convertValue(node.get("data"), LinkedHashMap.class);
        }
        return new HardwareAck(reqId, ok, message, data);
    }

    private static String toJsonLine(ObjectNode node) {
        try {
            return MAPPER.writeValueAsString(node) + "\n";
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Khong the ma hoa JSON lenh ESP32", e);
        }
    }
}
