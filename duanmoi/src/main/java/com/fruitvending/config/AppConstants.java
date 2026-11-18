/* @module-note: Xu ly giao thuc truyen nhan du lieu JSON qua USB Serial voi ESP32-S3 */
package com.fruitvending.config;

/**
 * Tap trung tat ca cac hang so cau hinh mac dinh cua he thong o dau file
 * de de dang sua chua nhanh trong code.
 * Ngoai ra cac thong so nghiep vu nay cung duoc luu trong SQLite va cho phep
 * chinh sua truc tiep tren giao dien Quan tri (Admin).
 */
public final class AppConstants {

    // =========================================================================
    // 1. THONG SO PHAN CUNG & SUC CHUA MAY BAN HANG (DE DANG SUA TAI DAY)
    // =========================================================================

    /** Suc chua toi da cua chong dia trai cay (mac dinh: 3 dia). */
    public static final int DEFAULT_MAX_CAPACITY = 3;

    /** So dia ton kho khoi tao lan dau chay app. */
    public static final int DEFAULT_INITIAL_STOCK = 3;

    /** So luong toi da khach duoc chon trong 1 don hang. */
    public static final int DEFAULT_MAX_ORDER_QUANTITY = 3;

    /** Thoi gian cho cam bien laser xac nhan dia da roi (mili-giay). */
    public static final int DEFAULT_LASER_TIMEOUT_MS = 5000;

    /** So lan tu dong thu day lai neu dia bi ket (mac dinh: 1 lan). */
    public static final int DEFAULT_DISPENSE_MAX_RETRY = 1;

    /** Toc do baud UART giao tiep USB Serial voi ESP32-S3. */
    public static final int DEFAULT_SERIAL_BAUD_RATE = 115200;

    /** Thoi gian timeout cho cac lenh ping/test/config gui xuong ESP32 (ms). */
    public static final int DEFAULT_ESP32_CMD_TIMEOUT_MS = 4000;

    // =========================================================================
    // 1B. THONG SO MAC DINH CHO 3 SERVO (GPIO 15, 16, 18)
    // =========================================================================

    /** Goc mo (nha chen) cua Servo 1 (MG996R 180 do, GPIO 15). */
    public static final int DEFAULT_SERVO1_OPEN_ANGLE = 90;

    /** Goc kep (giu chen) cua Servo 1 (MG996R 180 do, GPIO 15). */
    public static final int DEFAULT_SERVO1_CLAMP_ANGLE = 135;

    /** Goc mo (nha chen) cua Servo 2 (MG996R 180 do, GPIO 16). */
    public static final int DEFAULT_SERVO2_OPEN_ANGLE = 90;

    /** Goc kep (giu chen) cua Servo 2 (MG996R 180 do, GPIO 16). */
    public static final int DEFAULT_SERVO2_CLAMP_ANGLE = 45;

    /** Xung dung cho Servo 3 (MG996R 360 do thanh truot, GPIO 18). */
    public static final int DEFAULT_SERVO3_STOP_US = 1500;

    /** Xung chay chieu DAY cho Servo 3 (us, 1000..2000). */
    public static final int DEFAULT_SERVO3_PUSH_PULSE_US = 1700;

    /** Thoi gian chay chieu DAY cho Servo 3 (ms). */
    public static final int DEFAULT_SERVO3_PUSH_DURATION_MS = 1000;

    /** Xung chay chieu RUT cho Servo 3 (us, 1000..2000). */
    public static final int DEFAULT_SERVO3_RETRACT_PULSE_US = 1300;

    /** Thoi gian chay chieu RUT cho Servo 3 (ms). */
    public static final int DEFAULT_SERVO3_RETRACT_DURATION_MS = 1000;

    /** Bat/tat che do phat hien dia roi bang cam bien laser (mac dinh false neu chua lap laser). */
    public static final boolean DEFAULT_LASER_ENABLED = false;

    // =========================================================================
    // 2. THONG SO SAN PHAM & THANH TOAN
    // =========================================================================

    /** Ten loai dia trai cay mac dinh. */
    public static final String DEFAULT_PRODUCT_NAME = "Dĩa trái cây tươi hỗn hợp";

    /** Don gia moi dia mac dinh (VND). */
    public static final int DEFAULT_UNIT_PRICE_VND = 25000;

    /** Thoi gian hieu luc ma QR thanh toan (giay). */
    public static final int DEFAULT_PAYMENT_EXPIRE_SECONDS = 180;

    // =========================================================================
    // 3. THONG SO LAM LANH (QUAT PWM) & CANH BAO QUA NHIET
    // =========================================================================

    /** Nguong nhiet do duoi cua che do quat AUTO (do C). */
    public static final double DEFAULT_AUTO_TEMP_MIN = 4.0;

    /** Nguong nhiet do tren cua che do quat AUTO (do C). */
    public static final double DEFAULT_AUTO_TEMP_MAX = 8.0;

    /** Muc PWM toi thieu cua quat long soc o che do AUTO (%). */
    public static final int DEFAULT_FAN_MIN_PWM = 20;

    /** Muc PWM toi da cua quat long soc o che do AUTO (%). */
    public static final int DEFAULT_FAN_MAX_PWM = 100;

    /** Muc PWM mac dinh khi chuyen sang che do thu cong MANUAL (%). */
    public static final int DEFAULT_MANUAL_FAN_PWM = 60;

    /** Nguong nhiet do canh bao qua nhiet (do C). */
    public static final double DEFAULT_ALERT_TEMP_MAX = 12.0;

    /** Thoi gian gian cach giua 2 lan tao canh bao qua nhiet lien tiep (giay). */
    public static final int DEFAULT_ALERT_COOLDOWN_SECONDS = 300;

    /** Chu ky tu dong luu log nhiet do & do am vao SQLite (giay). */
    public static final int DEFAULT_ENV_LOG_INTERVAL_SECONDS = 60;

    // =========================================================================
    // 4. THONG SO SERVER, DATABASE & TAI KHOAN QUAN TRI MAC DINH
    // =========================================================================

    /** Cong HTTP & WebSocket server chay tren Laptop. */
    public static final int DEFAULT_SERVER_PORT = 8081;

    /** Duong dan file co so du lieu SQLite cuc bo. */
    public static final String DEFAULT_DB_PATH = "data/vending.db";

    /** Tai khoan quan tri mac dinh lan dau khoi tao. */
    public static final String DEFAULT_ADMIN_USERNAME = "admin";

    /** Mat khau quan tri mac dinh (khuyen nghi doi trong giao dien Admin). */
    public static final String DEFAULT_ADMIN_PASSWORD = "admin123";

    /** Thoi han phien dang nhap Admin (gio). */
    public static final long ADMIN_SESSION_TTL_HOURS = 12;

    private AppConstants() {
    }

    /**
     * Cac khoa luu trong bang SQLite {@code machine_config}.
     */
    public static final class ConfigKeys {
        public static final String PRODUCT_NAME = "product_name";
        public static final String UNIT_PRICE = "unit_price";
        public static final String MAX_CAPACITY = "max_capacity";
        public static final String CURRENT_STOCK = "current_stock";
        public static final String LASER_TIMEOUT_MS = "laser_timeout_ms";
        public static final String DISPENSE_MAX_RETRY = "dispense_max_retry";

        public static final String AUTO_TEMP_MIN = "auto_temp_min";
        public static final String AUTO_TEMP_MAX = "auto_temp_max";
        public static final String FAN_MIN_PWM = "fan_min_pwm";
        public static final String FAN_MAX_PWM = "fan_max_pwm";
        public static final String FAN_MODE = "fan_mode";
        public static final String MANUAL_FAN_PWM = "manual_fan_pwm";
        public static final String ALERT_TEMP_MAX = "alert_temp_max";
        public static final String ENV_LOG_INTERVAL_SEC = "env_log_interval_sec";

        public static final String SERIAL_PORT = "serial_port";

        public static final String SERVO1_OPEN_ANGLE = "servo1_open_angle";
        public static final String SERVO1_CLAMP_ANGLE = "servo1_clamp_angle";
        public static final String SERVO2_OPEN_ANGLE = "servo2_open_angle";
        public static final String SERVO2_CLAMP_ANGLE = "servo2_clamp_angle";
        public static final String SERVO3_STOP_US = "servo3_stop_us";
        public static final String SERVO3_PUSH_PULSE_US = "servo3_push_pulse_us";
        public static final String SERVO3_PUSH_DURATION_MS = "servo3_push_duration_ms";
        public static final String SERVO3_RETRACT_PULSE_US = "servo3_retract_pulse_us";
        public static final String SERVO3_RETRACT_DURATION_MS = "servo3_retract_duration_ms";
        public static final String LASER_ENABLED = "laser_enabled";

        public static final String PAYOS_MODE = "payos_mode";
        public static final String PAYOS_CLIENT_ID = "payos_client_id";
        public static final String PAYOS_API_KEY = "payos_api_key";
        public static final String PAYOS_CHECKSUM_KEY = "payos_checksum_key";

        private ConfigKeys() {
        }
    }
}
