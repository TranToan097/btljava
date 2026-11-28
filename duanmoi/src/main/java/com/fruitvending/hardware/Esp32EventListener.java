/* @module-note: Cung cap API dieu khien servo, quat PWM va doc du lieu cam bien realtime */
package com.fruitvending.hardware;

import com.fruitvending.model.TelemetryData;

public interface Esp32EventListener {
    void onTelemetry(TelemetryData telemetry);

    void onDisconnected(String reason);

    void onHardwareError(String code, String message);
}
