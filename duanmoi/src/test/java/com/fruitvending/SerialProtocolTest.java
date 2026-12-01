package com.fruitvending;

import com.fasterxml.jackson.databind.JsonNode;
import com.fruitvending.hardware.SerialProtocol;
import com.fruitvending.model.CoolingConfig;
import com.fruitvending.model.DispenseResult;
import com.fruitvending.model.FanMode;
import com.fruitvending.model.ServoConfig;
import com.fruitvending.model.ServoTarget;
import com.fruitvending.model.TelemetryData;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SerialProtocolTest {

    @Test
    void encodesCommandsAsSingleLineNdjson() throws Exception {
        String dispenseJson = SerialProtocol.encodeDispense("d-1", 5000);
        assertTrue(dispenseJson.endsWith("\n"));
        JsonNode node = SerialProtocol.parseLine(dispenseJson);
        assertEquals("DISPENSE", node.get("cmd").asText());
        assertEquals("d-1", node.get("reqId").asText());
        assertEquals(5000, node.get("timeoutMs").asInt());

        String fanJson = SerialProtocol.encodeFanMode("f-1", FanMode.MANUAL, 75);
        JsonNode fanNode = SerialProtocol.parseLine(fanJson);
        assertEquals("SET_FAN_MODE", fanNode.get("cmd").asText());
        assertEquals("MANUAL", fanNode.get("mode").asText());
        assertEquals(75, fanNode.get("manualPwm").asInt());

        String servoJson = SerialProtocol.encodeTestServo("t-1", ServoTarget.CLAMP_CLOSE);
        assertEquals("CLAMP_CLOSE", SerialProtocol.parseLine(servoJson).get("servoId").asText());

        CoolingConfig cfg = new CoolingConfig(FanMode.AUTO, 50, 4.0, 8.0, 20, 100, 12.0, 60);
        String coolJson = SerialProtocol.encodeCoolingConfig("c-1", cfg);
        assertEquals(4.0, SerialProtocol.parseLine(coolJson).get("targetMin").asDouble());

        ServoConfig srvCfg = new ServoConfig(90, 135, 90, 45, 1500, 1700, 1000, 1300, 1000, false);
        String srvConfigJson = SerialProtocol.encodeServoConfig("s-1", srvCfg);
        JsonNode srvNode = SerialProtocol.parseLine(srvConfigJson);
        assertEquals("SET_SERVO_CONFIG", srvNode.get("cmd").asText());
        assertEquals(135, srvNode.get("servo1ClampAngle").asInt());
        assertEquals(1700, srvNode.get("servo3PushPulseUs").asInt());
        assertFalse(srvNode.get("laserEnabled").asBoolean());
    }

    @Test
    void parsesTelemetryWithCurrentsAndNullableDhtFromEsp32() throws Exception {
        String telemetryLine = "{\"type\":\"TELEMETRY\",\"dhtValid\":true,\"temp\":6.4,\"humidity\":72.5,\"fanMode\":\"AUTO\",\"fanPwm\":65,\"laserEnabled\":true,\"laserBlocked\":false,\"servo13CurrentA\":0.42,\"servo2CurrentA\":0.38,\"servo13PeakA\":1.15,\"servo2PeakA\":0.95,\"uptimeMs\":124500}";
        TelemetryData t = SerialProtocol.parseTelemetry(SerialProtocol.parseLine(telemetryLine));
        assertEquals(6.4, t.getTemp());
        assertEquals(72.5, t.getHumidity());
        assertEquals(FanMode.AUTO, t.getFanMode());
        assertEquals(65, t.getFanPwm());
        assertEquals(Boolean.TRUE, t.getLaserEnabled());
        assertEquals(Boolean.FALSE, t.getLaserBlocked());
        assertEquals(0.42, t.getServo13CurrentA());
        assertEquals(0.38, t.getServo2CurrentA());
        assertEquals(1.15, t.getServo13PeakA());
        assertEquals(0.95, t.getServo2PeakA());

        String missingDhtAndLaserOffLine = "{\"type\":\"TELEMETRY\",\"dhtValid\":false,\"temp\":null,\"humidity\":null,\"fanMode\":\"MANUAL\",\"fanPwm\":40,\"laserEnabled\":false,\"laserBlocked\":null,\"servo13CurrentA\":0.10,\"servo2CurrentA\":0.08,\"uptimeMs\":2000}";
        TelemetryData tNoDht = SerialProtocol.parseTelemetry(SerialProtocol.parseLine(missingDhtAndLaserOffLine));
        assertNull(tNoDht.getTemp());
        assertNull(tNoDht.getHumidity());
        assertEquals(Boolean.FALSE, tNoDht.getLaserEnabled());
        assertNull(tNoDht.getLaserBlocked());
        assertEquals(0.10, tNoDht.getServo13CurrentA());

        String resultLine = "{\"type\":\"DISPENSE_RESULT\",\"reqId\":\"d-1\",\"status\":\"JAM\",\"elapsedMs\":5000}";
        DispenseResult r = SerialProtocol.parseDispenseResult(SerialProtocol.parseLine(resultLine));
        assertEquals("d-1", r.getReqId());
        assertEquals(DispenseResult.Status.JAM, r.getStatus());
        assertEquals(5000, r.getElapsedMs());
    }
}
