# Đặc Tả Phần Mềm (Software Specification v1.0)
## Hệ Thống Máy Bán Trái Cây Tự Động (PC Kiosk + Mobile Admin PWA)

---

## 1. Tổng Quan Hệ Thống & Kiến Trúc Kết Nối

### 1.1 Mục tiêu đồ án
- Xây dựng **1 bộ source code Java duy nhất** (Maven, Java 17+) phục vụ cả **Laptop màn hình cảm ứng (PC App)** và **Điện thoại quản trị lưu động (Mobile Admin PWA trên iOS/Android)**.
- Đồng bộ sẵn sàng với phần cứng **ESP32-S3 N16R8** qua cổng **USB Serial (UART 115200 bps)** bằng giao thức NDJSON. Khi chưa kết nối ESP32, các thông số cảm biến sẽ hiển thị **"Không có"**.
- Tích hợp sẵn **Chế độ giả lập thanh toán (Mock PayOS)** giúp test quy trình QR mà chưa cần API Key PayOS.

### 1.2 Sơ đồ kiến trúc tổng thể

```mermaid
flowchart LR
    subgraph Hardware["Phần cứng (ESP32-S3 N16R8)"]
        DHT["DHT22\nNhiệt độ & Độ ẩm"]
        LASER["Diode Laser + Quang trở\nXác nhận dĩa rơi"]
        SERVO["2x Servo MG996R\nĐẩy dĩa trái cây"]
        FAN["Quạt lồng sóc\nĐiều khiển PWM"]
        ESP["ESP32-S3 Firmware\n(Tích hợp sau)"]
        DHT --> ESP
        LASER --> ESP
        ESP --> SERVO
        ESP --> FAN
    end

    subgraph Laptop["Laptop Cảm Ứng (1 Ứng Dụng Java Duy Nhất)"]
        SERIAL["Esp32Manager\nUSB Serial (jSerialComm)"]
        CORE["Core Services\nVending, Cooling, Inventory, Alert, Auth"]
        PAY["PaymentGatewayManager\nMockPayOS / RealPayOS"]
        DB[("SQLite\ndata/vending.db")]
        SRV["Javalin Server (:8081)\nREST API + WebSocket"]
        LAUNCHER["PcLauncherFrame (Swing)\nMở Kiosk + QR Mobile"]

        SERIAL <--> CORE
        CORE <--> DB
        CORE <--> PAY
        CORE <--> SRV
        SRV <--> LAUNCHER
    end

    subgraph Clients["Giao Diện Dùng Chung (1 Bộ Code Web/PWA)"]
        PCUI["PC Kiosk UI (/kiosk)\nMặc định: Người mua -> Đăng nhập: Admin"]
        MOBUI["Mobile Admin PWA (/mobile)\nChỉ dành cho Quản trị viên"]
    end

    ESP <== "USB Serial\n(NDJSON 115200 bps)" ==> SERIAL
    SRV <--> PCUI
    SRV <== "Wi-Fi LAN\n(REST + WebSocket)" ==> MOBUI
```

### 1.3 Vì sao Mobile kết nối Wi-Fi tới Laptop thay vì nối thẳng ESP32?
1. **Một nguồn dữ liệu duy nhất (Single Source of Truth):** Laptop lưu toàn bộ SQLite DB (tồn kho, lịch sử giao dịch PayOS, log môi trường, cảnh báo). Mobile đọc/ghi trực tiếp qua Laptop đảm bảo đồng bộ 100% với màn hình bán hàng.
2. **Khóa tránh xung đột phần cứng:** Khi khách hàng đang thanh toán hoặc máy đang đẩy dĩa trên PC, lệnh test từ Mobile sẽ bị chặn (`409 MACHINE_BUSY`) để tránh làm kẹt dĩa.
3. **Code ESP32 tối giản & ổn định:** ESP32 chỉ làm nhiệm vụ đọc cảm biến và điều khiển cơ cấu chấp hành qua 1 kênh USB Serial duy nhất, không lo rớt Wi-Fi làm gián đoạn quá trình đẩy dĩa.

### 1.4 So sánh chức năng PC App và Mobile App

| Nhóm chức năng | PC App (`/kiosk`) | Mobile Admin PWA (`/mobile`) |
| :--- | :---: | :---: |
| **Giao diện mặc định khi mở** | Màn hình **Người mua hàng** (cảm ứng) | Màn hình **Đăng nhập Quản trị** |
| **Cách truy cập Quản trị** | Nhấn giữ logo góc trái 3 giây (hoặc `Ctrl+Shift+A`) → Đăng nhập | Đăng nhập trực tiếp (quét QR từ PC để mở nhanh URL) |
| **Mua hàng & Thanh toán QR** | Có (Chọn số lượng, hiện QR, lấy dĩa) | Không |
| **Dashboard Nhiệt độ, Độ ẩm, Quạt, Tồn kho** | Có (Realtime WebSocket) | Có (Realtime WebSocket) |
| **Cảnh báo quá nhiệt / kẹt dĩa / mất USB** | Có | Có (nổi bật realtime) |
| **Điều khiển quạt (`AUTO` / `MANUAL` PWM 0–100%)** | Có | Có (qua Wi-Fi tới Laptop → ESP32) |
| **Test máy (đẩy thử 1 dĩa, Servo 1/2/Cả 2, Laser, Ping)** | Có | Có (chặn khi khách đang mua) |
| **Nạp tồn kho (Fill), sửa thông số, gỡ lỗi kẹt dĩa** | Có | Có |
| **Biểu đồ & Log môi trường + Xuất CSV + Lịch sử thanh toán** | Có | Có |
| **Cấu hình cổng COM, Key PayOS, QR LAN** | Có (chỉnh trực tiếp) | Chỉ xem trạng thái |

---

## 2. Nghiệp Vụ Cốt Lõi & Máy Trạng Thái

### 2.1 Sơ đồ trạng thái máy (`MachineState`)

```mermaid
stateDiagram-v2
    [*] --> IDLE
    IDLE --> AWAITING_PAYMENT : Khách bấm Thanh toán QR
    AWAITING_PAYMENT --> IDLE : Khách hủy hoặc Hết hạn (180s)
    AWAITING_PAYMENT --> DISPENSING : Đã nhận tiền (PayOS / Nút giả lập)
    DISPENSING --> IDLE : Đẩy đủ & tồn kho > 0
    DISPENSING --> OUT_OF_STOCK : Đẩy đủ & tồn kho = 0
    DISPENSING --> ERROR_JAMMED : Kẹt dĩa sau khi tự thử lại 1 lần
    ERROR_JAMMED --> IDLE : Admin xác nhận đã gỡ kẹt (nếu tồn kho > 0)
    ERROR_JAMMED --> OUT_OF_STOCK : Admin xác nhận đã gỡ kẹt (nếu tồn kho = 0)
    OUT_OF_STOCK --> IDLE : Admin nạp thêm tồn kho
    IDLE --> MAINTENANCE : Admin bật Bảo trì
    OUT_OF_STOCK --> MAINTENANCE : Admin bật Bảo trì
    MAINTENANCE --> IDLE : Admin tắt Bảo trì (tồn kho > 0)
    MAINTENANCE --> OUT_OF_STOCK : Admin tắt Bảo trì (tồn kho = 0)
    IDLE --> DISCONNECTED : Mất kết nối USB ESP32
    DISCONNECTED --> IDLE : Kết nối lại USB ESP32 thành công
```

> **Quy tắc khóa đồng bộ (`Concurrency Lock`):** Khi máy ở `AWAITING_PAYMENT` hoặc `DISPENSING`, mọi lệnh Test phần cứng hay bật Bảo trì từ Mobile/Admin đều bị từ chối với mã `409 Conflict (MACHINE_BUSY)`.

### 2.2 Sơ đồ tuần tự luồng Mua hàng & Xử lý kẹt dĩa

```mermaid
sequenceDiagram
    actor Buyer as Người mua (PC Kiosk)
    participant API as Javalin + VendingService
    participant Pay as PaymentGateway (Mock/PayOS)
    participant ESP as ESP32-S3 (USB Serial)
    actor Admin as Quản trị (PC / Mobile)

    Buyer->>API: POST /api/kiosk/orders (quantity = N)
    API->>Pay: createPayment(order)
    Pay-->>API: Mã QR + Checkout URL
    API-->>Buyer: Hiển thị QR + đếm ngược 180s (trạng thái AWAITING_PAYMENT)

    alt Chế độ Mock PayOS
        Buyer->>API: Bấm "Giả lập: Đã nhận được tiền"
    else Chế độ PayOS Live
        API->>Pay: Kiểm tra trạng thái đã thanh toán
    end

    loop Từng dĩa i = 1..N
        API->>ESP: {"cmd":"DISPENSE","reqId":"...","timeoutMs":5000}
        alt Tia laser xác nhận dĩa rơi
            ESP-->>API: {"type":"DISPENSE_RESULT","status":"OK"}
            API->>API: Trừ 1 tồn kho, tăng delivered_qty
            API-->>Buyer: WS ORDER_PROGRESS (Đã ra i/N dĩa)
        else Quá 5000ms không cắt tia laser (JAM)
            ESP-->>API: {"type":"DISPENSE_RESULT","status":"JAM"}
            API-->>Buyer: WS ORDER_PROGRESS (Đang thử đẩy lại...)
            API->>ESP: Thử đẩy lại lần 2 (DISPENSE)
            alt Lần 2 vẫn JAM
                ESP-->>API: {"type":"DISPENSE_RESULT","status":"JAM"}
                API->>API: Lưu đơn PARTIAL_ERROR/FAILED_JAM, chuyển ERROR_JAMMED
                API-->>Buyer: Hiện mã đơn để hỗ trợ hoàn tiền
                API-->>Admin: WS ALERT_CREATED (CRITICAL: Kẹt dĩa!)
            end
        end
    end
```

### 2.3 Điều khiển làm lạnh (`AUTO` + `MANUAL`) & Cảnh báo quá nhiệt
- **Chế độ Tự động (`AUTO` — mặc định):** ESP32 tự nội suy tuyến tính tốc độ PWM quạt lồng sóc dựa trên nhiệt độ DHT22:
  - $T \le T_{\min}$ (`4.0°C`) $\rightarrow$ `fanMinPwm` (`20%`).
  - $T \ge T_{\max}$ (`8.0°C`) $\rightarrow$ `fanMaxPwm` (`100%`).
  - $T_{\min} < T < T_{\max}$ $\rightarrow$ nội suy tuyến tính giữa `fanMinPwm` và `fanMaxPwm`.
- **Chế độ Thủ công (`MANUAL`):** Admin trên PC hoặc Mobile chuyển công tắc sang `MANUAL` và kéo thanh trượt `0% - 100%`; Laptop gửi ngay lệnh `SET_FAN_MODE` xuống ESP32.
- **Cảnh báo quá nhiệt:** Khi nhiệt độ đo được $> T_{\text{alert}}$ (`12.0°C`):
  - Tự động ghi log môi trường tức thời + tạo cảnh báo `OVER_TEMP` (có cooldown `300 giây` để tránh spam).
  - Đẩy cảnh báo realtime tới PC Admin & Mobile Admin.
  - **Không tự động khóa bán hàng** (chỉ cảnh báo và ghi log).

---

## 3. Phần Cứng & Giao Thức Đồng Bộ ESP32-S3 (USB Serial NDJSON)

### 3.1 Sơ đồ chân ESP32-S3 N16R8 (`firmware/esp32_vending/include/config.h`)

| Thành phần | Chân GPIO | Thông số / Ghi chú |
| :--- | :--- | :--- |
| **Servo 1 (MG996R 180°)** | `GPIO 15` | Kẹp / nhả chén bên trái (LEDC ch.1, `50 Hz`, `1000–2000 us`) |
| **Servo 2 (MG996R 180°)** | `GPIO 16` | Kẹp / nhả chén bên phải (LEDC ch.2, `50 Hz`, `1000–2000 us`) |
| **Servo 3 (MG996R 360°)** | `GPIO 18` | Dẫn động thanh trượt đẩy/rút chén (LEDC ch.0, `50 Hz`, dừng `1500 us`) |
| **Đo dòng Servo 1 + Servo 3** | `GPIO 8` | ADC đọc áp qua $R_{\text{shunt}} = 0.12\,\Omega$ + LM358 (`10k/1k`, Gain = 11x $\Rightarrow 1320\,\text{mV/A}$). Servo 1 và 3 không chạy đồng thời. |
| **Đo dòng Servo 2** | `GPIO 3` | ADC đọc áp qua $R_{\text{shunt}} = 0.12\,\Omega$ + LM358 Gain = 11x ($I = V_{\text{mV}} / 1320$) |
| **Cảm biến DHT22** | `GPIO 4` | Đọc nhiệt độ & độ ẩm khoang mỗi `2000 ms` |
| **Diode Laser / Quang trở** | `GPIO 5` / `GPIO 6` | Xác nhận dĩa rơi |
| **Quạt lồng sóc PWM** | `GPIO 7` | LEDC ch.4 (`25 kHz`, 8-bit — tách timer với Servo) |

- **Thông số UART (`Serial0`):** `115200 bps`, `8 data bits`, `No parity`, `1 stop bit (8N1)`.
- **Định dạng:** **NDJSON** (mỗi gói tin là 1 chuỗi JSON trên 1 dòng, kết thúc bằng `\n`).

### 3.2 Lệnh từ PC gửi xuống ESP32

| Lệnh (`cmd`) | Mô tả | Ví dụ JSON |
| :--- | :--- | :--- |
| `PING` | Kiểm tra kết nối / Heartbeat | `{"cmd":"PING","reqId":"p1"}` |
| `DISPENSE` | Kẹp Servo 1+2 → Đẩy/rút Servo 3 → Nhả Servo 1+2 & chờ laser | `{"cmd":"DISPENSE","reqId":"d1","timeoutMs":5000}` |
| `SET_COOLING_CONFIG` | Đồng bộ ngưỡng Auto Cooling | `{"cmd":"SET_COOLING_CONFIG","reqId":"c1","targetMin":4.0,"targetMax":8.0,"fanMinPwm":20,"fanMaxPwm":100}` |
| `SET_FAN_MODE` | Chuyển `AUTO` / `MANUAL` & mức PWM thủ công | `{"cmd":"SET_FAN_MODE","reqId":"f1","mode":"MANUAL","manualPwm":75}` |
| `SET_SERVO_CONFIG` | Đồng bộ góc mở/kẹp (Servo 1,2), xung/thời gian đẩy/rút (Servo 3) & bật/tắt laser | `{"cmd":"SET_SERVO_CONFIG","reqId":"s1","servo1OpenAngle":90,"servo1ClampAngle":135,"servo2OpenAngle":90,"servo2ClampAngle":45,"servo3StopUs":1500,"servo3PushPulseUs":1700,"servo3PushDurationMs":1000,"servo3RetractPulseUs":1300,"servo3RetractDurationMs":1000,"laserEnabled":false}` |
| `TEST_SERVO` | Test servo (`SERVO_1`, `SERVO_2`, `BOTH`, `CLAMP_CLOSE`, `CLAMP_OPEN`, `SLIDER_PUSH`, `SLIDER_RETRACT`, `SLIDER_STOP`) | `{"cmd":"TEST_SERVO","reqId":"t1","servoId":"CLAMP_CLOSE"}` |
| `READ_LASER` | Đọc trạng thái cảm biến laser / quang trở | `{"cmd":"READ_LASER","reqId":"l1"}` |

### 3.3 Dữ liệu & Phản hồi từ ESP32 gửi lên PC

| Loại (`type`) | Mô tả | Ví dụ JSON |
| :--- | :--- | :--- |
| `TELEMETRY` | Gửi định kỳ mỗi `2 giây` | `{"type":"TELEMETRY","dhtValid":true,"temp":6.4,"humidity":72.5,"fanMode":"AUTO","fanPwm":65,"laserBlocked":false,"servo13CurrentA":0.42,"servo2CurrentA":0.38,"servo13PeakA":1.15,"servo2PeakA":0.95,"uptimeMs":124500}` |
| `DISPENSE_RESULT` | Kết quả lệnh `DISPENSE` (`OK` \| `JAM` \| `ERROR`) | `{"type":"DISPENSE_RESULT","reqId":"d1","status":"OK","elapsedMs":2950}` |
| `ACK` | Phản hồi lệnh cấu hình / test / ping | `{"type":"ACK","reqId":"f1","ok":true,"data":{"laserBlocked":false}}` |
| `ERROR` | Báo lỗi cảm biến/phần cứng từ ESP32 | `{"type":"ERROR","reqId":"t1","code":"DHT_READ_FAIL","message":"Sensor timeout"}` |

> **Firmware PlatformIO thực tế:** Đã được xây dựng sẵn theo cấu trúc module tại `firmware/esp32_vending/` (sử dụng `ArduinoJson` v7, `DHT sensor library`, `Preferences` lưu NVS).

---

## 4. Thiết Kế Cơ Sở Dữ Liệu (SQLite — `data/vending.db`)

```mermaid
erDiagram
    USERS {
        int id PK
        string username UK
        string password_hash
        string salt
        string role
        datetime created_at
    }
    MACHINE_CONFIG {
        string config_key PK
        string config_value
        datetime updated_at
    }
    ORDERS {
        int id PK
        string order_code UK
        int quantity
        int delivered_qty
        int unit_price
        int total_amount
        string payment_provider
        string status
        datetime created_at
        datetime paid_at
        datetime completed_at
        string note
    }
    ENVIRONMENT_LOGS {
        int id PK
        real temperature
        real humidity
        string fan_mode
        int fan_pwm
        datetime recorded_at
    }
    ALERTS {
        int id PK
        string alert_type
        string severity
        string message
        int acknowledged
        datetime created_at
    }
    INVENTORY_LOGS {
        int id PK
        int delta
        int stock_before
        int stock_after
        string reason
        string actor
        datetime created_at
    }
```

---

## 5. Tham Số Mặc Định & Hằng Số (`AppConstants.java`)

Tất cả các hằng số cấu hình mặc định được đặt tập trung ở đầu file `src/main/java/com/fruitvending/config/AppConstants.java` để dễ sửa trực tiếp trong code, **đồng thời** cho phép Admin chỉnh sửa trực tiếp trên giao diện (lưu vào bảng `machine_config`):

| Hằng số trong `AppConstants` | Giá trị mặc định | Ý nghĩa |
| :--- | :--- | :--- |
| `DEFAULT_MAX_CAPACITY` | `3` | Sức chứa tối đa của chồng dĩa (**3 dĩa**) |
| `DEFAULT_INITIAL_STOCK` | `3` | Số dĩa tồn kho ban đầu khi khởi tạo DB |
| `DEFAULT_MAX_ORDER_QUANTITY` | `3` | Số lượng tối đa mỗi đơn hàng |
| `DEFAULT_PRODUCT_NAME` | `"Dĩa trái cây tươi hỗn hợp"` | Tên hiển thị sản phẩm |
| `DEFAULT_UNIT_PRICE_VND` | `25000` | Đơn giá mỗi dĩa (VNĐ) |
| `DEFAULT_LASER_TIMEOUT_MS` | `5000` | Thời gian chờ cảm biến laser xác nhận dĩa rơi (ms) |
| `DEFAULT_DISPENSE_MAX_RETRY` | `1` | Số lần tự động đẩy lại nếu bị kẹt |
| `DEFAULT_PAYMENT_EXPIRE_SECONDS` | `180` | Thời gian hiệu lực mã QR thanh toán (giây) |
| `DEFAULT_AUTO_TEMP_MIN` | `4.0` | Ngưỡng dưới chế độ quạt `AUTO` (°C) |
| `DEFAULT_AUTO_TEMP_MAX` | `8.0` | Ngưỡng trên chế độ quạt `AUTO` (°C) |
| `DEFAULT_FAN_MIN_PWM` | `20` | Tốc độ quạt tối thiểu ở chế độ `AUTO` (%) |
| `DEFAULT_FAN_MAX_PWM` | `100` | Tốc độ quạt tối đa ở chế độ `AUTO` (%) |
| `DEFAULT_ALERT_TEMP_MAX` | `12.0` | Ngưỡng nhiệt độ cảnh báo quá nhiệt (°C) |
| `DEFAULT_ALERT_COOLDOWN_SECONDS` | `300` | Thời gian giãn cách giữa 2 lần cảnh báo quá nhiệt (giây) |
| `DEFAULT_ENV_LOG_INTERVAL_SECONDS` | `60` | Chu kỳ tự động lưu log nhiệt độ/độ ẩm (giây) |
| `DEFAULT_SERVER_PORT` | `8080` | Cổng HTTP & WebSocket Server |
| `DEFAULT_SERIAL_BAUD_RATE` | `115200` | Tốc độ baud giao tiếp USB Serial với ESP32 |
| `DEFAULT_SERVO1_OPEN_ANGLE` / `CLAMP` | `90°` / `135°` | Góc mở / kẹp mặc định Servo 1 (GPIO 15) |
| `DEFAULT_SERVO2_OPEN_ANGLE` / `CLAMP` | `90°` / `45°` | Góc mở / kẹp mặc định Servo 2 (GPIO 16) |
| `DEFAULT_SERVO3_PUSH` / `RETRACT` | `1700 us` / `1300 us` (`1000 ms`) | Xung & thời gian đẩy/rút mặc định Servo 3 360° (GPIO 18) |
| `DEFAULT_LASER_ENABLED` | `false` | Bật/tắt chế độ xác nhận rơi dĩa bằng laser (mặc định tắt khi chưa lắp laser) |
| `DEFAULT_ADMIN_USERNAME` / `PASSWORD` | `admin` / `admin123` | Tài khoản quản trị mặc định (khuyến nghị đổi sau khi chạy) |

---

## 6. REST API & WebSocket Endpoints

### 6.1 Public Kiosk API
- `GET /api/kiosk/status` — Trạng thái máy, tên sản phẩm, giá, tồn kho, đơn đang chờ (nếu có), chế độ PayOS.
- `POST /api/kiosk/orders` — Tạo đơn (`{ "quantity": 1..3 }`) và trả về QR code PNG Base64.
- `POST /api/kiosk/orders/{code}/simulate-paid` — *(Chỉ bật ở chế độ `PAYOS_MOCK`)* Xác nhận đã nhận tiền và chạy chu trình đẩy dĩa.
- `POST /api/kiosk/orders/{code}/cancel` — Hủy đơn đang chờ thanh toán.

### 6.2 Auth & Admin API (`Authorization: Bearer <token>`)
- `POST /api/auth/login`, `POST /api/auth/logout`, `POST /api/auth/change-password`
- `GET /api/admin/dashboard`
- `POST /api/admin/inventory/fill`, `GET /api/admin/inventory/logs`
- `PUT /api/admin/product` *(cập nhật tên, đơn giá, sức chứa tối đa, timeout laser)*
- `PUT /api/admin/cooling` *(chuyển `AUTO`/`MANUAL`, chỉnh PWM thủ công `0–100%`, ngưỡng nhiệt & cảnh báo)*
- `GET/PUT /api/admin/servo` *(đọc & lưu góc kẹp/nhả Servo 1–2 và xung/thời gian đẩy/rút Servo 3, đồng bộ NVS ESP32)*
- `POST /api/admin/hardware/test` *(`DISPENSE_TEST`, `CLAMP_CLOSE`, `CLAMP_OPEN`, `SLIDER_PUSH`, `SLIDER_RETRACT`, `SLIDER_STOP`, `SERVO_1`, `SERVO_2`, `SERVO_BOTH`, `READ_LASER`, `PING` — trả `409` nếu `MACHINE_BUSY`)*
- `POST /api/admin/machine/clear-jam`, `PUT /api/admin/machine/maintenance`
- `GET /api/admin/logs/environment`, `GET /api/admin/logs/environment/export` *(tải file CSV UTF-8)*
- `GET /api/admin/alerts`, `POST /api/admin/alerts/{id}/ack`
- `GET /api/admin/orders`
- `GET /api/admin/system/network`, `GET /api/admin/system/serial-ports`, `PUT /api/admin/system/serial`, `GET/PUT /api/admin/system/payos`

### 6.3 WebSocket (`/ws/events`)
Đẩy JSON `{ "type": "...", "timestamp": "...", "data": ... }` cho mọi client:
- `TELEMETRY_UPDATE`
- `MACHINE_STATE_CHANGED`
- `ORDER_PROGRESS`
- `ALERT_CREATED`
