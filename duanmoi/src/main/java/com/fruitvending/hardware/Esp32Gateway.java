/* @module-note: Toi uu ket noi cong COM va xu ly ngoai le timeout cam bien laser */
package com.fruitvending.hardware;

import com.fruitvending.model.CoolingConfig;
import com.fruitvending.model.DispenseResult;
import com.fruitvending.model.FanMode;
import com.fruitvending.model.HardwareAck;
import com.fruitvending.model.LaserReading;
import com.fruitvending.model.ServoConfig;
import com.fruitvending.model.ServoTarget;

/**
 * Giao dien chuan giao tiep voi bo dieu khien ESP32-S3 qua USB Serial.
 */
public interface Esp32Gateway {
    void connect();

    void disconnect();

    boolean isConnected();

    String getPortInfo();

    HardwareAck ping();

    DispenseResult dispenseOne(int timeoutMs);

    HardwareAck setCoolingConfig(CoolingConfig config);

    HardwareAck setFanMode(FanMode mode, int manualPwm);

    HardwareAck setServoConfig(ServoConfig config);

    HardwareAck testServo(ServoTarget target);

    LaserReading readLaser();

    void setListener(Esp32EventListener listener);
}
