package com.fruitvending.hardware;

import com.fasterxml.jackson.databind.JsonNode;
import com.fazecast.jSerialComm.SerialPort;
import com.fruitvending.config.AppConstants;
import com.fruitvending.model.CoolingConfig;
import com.fruitvending.model.DispenseResult;
import com.fruitvending.model.FanMode;
import com.fruitvending.model.HardwareAck;
import com.fruitvending.model.LaserReading;
import com.fruitvending.model.ServoConfig;
import com.fruitvending.model.ServoTarget;
import com.fruitvending.model.TelemetryData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Ket noi ESP32-S3 that qua cong USB Serial (115200 bps, 8N1) dung jSerialComm.
 */
public class SerialEsp32Gateway implements Esp32Gateway {
    private static final Logger log = LoggerFactory.getLogger(SerialEsp32Gateway.class);

    private final String portName;
    private final Map<String, CompletableFuture<JsonNode>> pendingRequests = new ConcurrentHashMap<>();
    private final Object writeLock = new Object();

    private volatile SerialPort serialPort;
    private volatile boolean running;
    private volatile Esp32EventListener listener;
    private Thread readerThread;

    public SerialEsp32Gateway(String portName) {
        this.portName = portName == null ? "" : portName.trim();
    }

    public static List<PortDescriptor> listAvailablePorts() {
        List<PortDescriptor> ports = new ArrayList<>();
        for (SerialPort p : SerialPort.getCommPorts()) {
            ports.add(new PortDescriptor(p.getSystemPortName(), p.getDescriptivePortName()));
        }
        return ports;
    }

    @Override
    public synchronized void connect() {
        if (isConnected()) {
            return;
        }
        if (portName.isBlank()) {
            throw new IllegalStateException("Chua chon cong COM cho ESP32");
        }
        SerialPort port = SerialPort.getCommPort(portName);
        port.setBaudRate(AppConstants.DEFAULT_SERIAL_BAUD_RATE);
        port.setNumDataBits(8);
        port.setNumStopBits(SerialPort.ONE_STOP_BIT);
        port.setParity(SerialPort.NO_PARITY);
        port.setComPortTimeouts(SerialPort.TIMEOUT_READ_SEMI_BLOCKING, 1000, 1000);

        if (!port.openPort()) {
            throw new IllegalStateException("Khong the mo cong Serial: " + portName);
        }

        this.serialPort = port;
        this.running = true;
        this.readerThread = new Thread(this::readLoop, "esp32-serial-reader-" + portName);
        this.readerThread.setDaemon(true);
        this.readerThread.start();
        log.info("Da ket noi USB Serial ESP32 tai cong {}", portName);
    }

    @Override
    public synchronized void disconnect() {
        running = false;
        failAllPending("Ngat ket noi Serial");
        if (serialPort != null) {
            try {
                serialPort.closePort();
            } catch (Exception ignored) {
            }
            serialPort = null;
        }
        if (readerThread != null) {
            readerThread.interrupt();
            readerThread = null;
        }
    }

    @Override
    public boolean isConnected() {
        return running && serialPort != null && serialPort.isOpen();
    }

    @Override
    public String getPortInfo() {
        return portName.isBlank() ? "Chưa chọn" : portName;
    }

    @Override
    public HardwareAck ping() {
        String reqId = nextReqId("p");
        JsonNode resp = sendAndWait(reqId, SerialProtocol.encodePing(reqId), AppConstants.DEFAULT_ESP32_CMD_TIMEOUT_MS);
        return SerialProtocol.parseAck(resp);
    }

    @Override
    public DispenseResult dispenseOne(int timeoutMs) {
        String reqId = nextReqId("d");
        int waitMs = Math.max(timeoutMs, 1000) + 8000;
        try {
            JsonNode resp = sendAndWait(reqId, SerialProtocol.encodeDispense(reqId, timeoutMs), waitMs);
            if ("ERROR".equalsIgnoreCase(resp.path("type").asText())) {
                return new DispenseResult(reqId, DispenseResult.Status.ERROR, 0, resp.path("message").asText("ESP32 error"));
            }
            return SerialProtocol.parseDispenseResult(resp);
        } catch (RuntimeException ex) {
            return new DispenseResult(reqId, DispenseResult.Status.JAM, timeoutMs, "Mat phan hoi tu ESP32: " + ex.getMessage());
        }
    }

    @Override
    public HardwareAck setCoolingConfig(CoolingConfig config) {
        String reqId = nextReqId("c");
        JsonNode resp = sendAndWait(reqId, SerialProtocol.encodeCoolingConfig(reqId, config), AppConstants.DEFAULT_ESP32_CMD_TIMEOUT_MS);
        return SerialProtocol.parseAck(resp);
    }

    @Override
    public HardwareAck setFanMode(FanMode mode, int manualPwm) {
        String reqId = nextReqId("f");
        JsonNode resp = sendAndWait(reqId, SerialProtocol.encodeFanMode(reqId, mode, manualPwm), AppConstants.DEFAULT_ESP32_CMD_TIMEOUT_MS);
        return SerialProtocol.parseAck(resp);
    }

    @Override
    public HardwareAck setServoConfig(ServoConfig config) {
        String reqId = nextReqId("s");
        JsonNode resp = sendAndWait(reqId, SerialProtocol.encodeServoConfig(reqId, config), AppConstants.DEFAULT_ESP32_CMD_TIMEOUT_MS);
        return SerialProtocol.parseAck(resp);
    }

    @Override
    public HardwareAck testServo(ServoTarget target) {
        String reqId = nextReqId("t");
        JsonNode resp = sendAndWait(reqId, SerialProtocol.encodeTestServo(reqId, target), AppConstants.DEFAULT_ESP32_CMD_TIMEOUT_MS);
        return SerialProtocol.parseAck(resp);
    }

    @Override
    public LaserReading readLaser() {
        String reqId = nextReqId("l");
        JsonNode resp = sendAndWait(reqId, SerialProtocol.encodeReadLaser(reqId), AppConstants.DEFAULT_ESP32_CMD_TIMEOUT_MS);
        HardwareAck ack = SerialProtocol.parseAck(resp);
        boolean blocked = ack.getData() != null && Boolean.TRUE.equals(ack.getData().get("laserBlocked"));
        return new LaserReading(blocked, Instant.now().toString());
    }

    @Override
    public void setListener(Esp32EventListener listener) {
        this.listener = listener;
    }

    private JsonNode sendAndWait(String reqId, String jsonLine, int timeoutMs) {
        if (!isConnected()) {
            throw new IllegalStateException("ESP32 chua ket noi (" + getPortInfo() + ")");
        }
        CompletableFuture<JsonNode> future = new CompletableFuture<>();
        pendingRequests.put(reqId, future);
        try {
            byte[] bytes = jsonLine.getBytes(StandardCharsets.UTF_8);
            synchronized (writeLock) {
                int written = serialPort.writeBytes(bytes, bytes.length);
                if (written < 0) {
                    throw new IllegalStateException("Ghi du lieu xuong cong COM that bai");
                }
            }
            return future.get(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            throw new IllegalStateException("Het thoi gian cho phan hoi ESP32 (" + timeoutMs + "ms)", e);
        } catch (Exception e) {
            throw new IllegalStateException("Loi giao tiep ESP32: " + e.getMessage(), e);
        } finally {
            pendingRequests.remove(reqId);
        }
    }

    private void readLoop() {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(serialPort.getInputStream(), StandardCharsets.UTF_8))) {
            while (running && serialPort != null && serialPort.isOpen()) {
                try {
                    String line = reader.readLine();
                    if (line == null) {
                        if (running) {
                            handleUnexpectedDisconnect("Cong USB Serial da bi dong");
                        }
                        break;
                    }
                    line = line.trim();
                    if (!line.isEmpty()) {
                        handleIncomingLine(line);
                    }
                } catch (Exception readEx) {
                    if (running && (serialPort == null || !serialPort.isOpen())) {
                        handleUnexpectedDisconnect("Mat ket noi USB voi ESP32: " + readEx.getMessage());
                        break;
                    }
                }
            }
        } catch (Exception e) {
            if (running) {
                handleUnexpectedDisconnect("Loi luong doc Serial: " + e.getMessage());
            }
        }
    }

    private void handleIncomingLine(String line) {
        try {
            JsonNode node = SerialProtocol.parseLine(line);
            String type = node.path("type").asText("").toUpperCase();
            String reqId = node.path("reqId").asText("");

            if ("TELEMETRY".equals(type)) {
                TelemetryData data = SerialProtocol.parseTelemetry(node);
                if (listener != null) {
                    listener.onTelemetry(data);
                }
                return;
            }

            if (!reqId.isBlank()) {
                CompletableFuture<JsonNode> pending = pendingRequests.remove(reqId);
                if (pending != null) {
                    pending.complete(node);
                    return;
                }
            }

            if ("ERROR".equals(type) && listener != null) {
                listener.onHardwareError(
                        node.path("code").asText("ESP32_ERR"),
                        node.path("message").asText("Loi phan cung khong xac dinh")
                );
            }
        } catch (Exception e) {
            log.debug("Bo qua dong Serial khong phai JSON hop le: {}", line);
        }
    }

    private void handleUnexpectedDisconnect(String reason) {
        running = false;
        failAllPending(reason);
        if (serialPort != null) {
            try {
                serialPort.closePort();
            } catch (Exception ignored) {
            }
            serialPort = null;
        }
        if (listener != null) {
            listener.onDisconnected(reason);
        }
    }

    private void failAllPending(String reason) {
        pendingRequests.forEach((id, fut) -> fut.completeExceptionally(new IllegalStateException(reason)));
        pendingRequests.clear();
    }

    private String nextReqId(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    public record PortDescriptor(String portName, String description) {
    }
}
