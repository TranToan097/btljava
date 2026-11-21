# Hệ Thống Máy Bán Trái Cây Tự Động (Java PC Kiosk + Mobile Admin PWA)

Đồ án môn học Lập trình Java: **1 bộ source code Java duy nhất** điều khiển máy bán trái cây tự động (sức chứa mặc định **3 dĩa**), kết nối **ESP32-S3 N16R8** qua USB Serial (hiển thị **"Không có"** khi chưa gắn cảm biến/ESP32), hỗ trợ thanh toán QR **PayOS** (kèm nút **Giả lập: Đã nhận được tiền**), và cung cấp **Mobile Admin PWA** chạy trên cả Android & iPhone qua Wi-Fi LAN.

> Xem chi tiết kiến trúc, sơ đồ trạng thái, sơ đồ tuần tự, ER Database và giao thức JSON với ESP32 tại [docs/SPECIFICATION.md](docs/SPECIFICATION.md).

---

## Tính năng chính
- **PC App (`/kiosk`):**
  - Cửa sổ **Swing Launcher** nhỏ gọn hiển thị trạng thái server, IP LAN và **mã QR kết nối Mobile**.
  - Giao diện **Người mua hàng cảm ứng**: chọn số lượng, tạo mã QR thanh toán, đếm ngược `180s`, nút giả lập nhận tiền (khi ở chế độ Mock PayOS), hiển thị tiến trình đẩy từng dĩa & xử lý tự thử lại 1 lần nếu kẹt dĩa.
  - Lối vào **Quản trị ẩn** trên PC: **nhấn giữ logo ở góc trên bên trái trong 3 giây** (hoặc nhấn `Ctrl + Shift + A`).
- **Mobile App (`/mobile` - PWA):**
  - Mở bằng trình duyệt điện thoại (quét mã QR từ PC hoặc nhập `http://<IP_LAN>:8080/mobile`), có thể chọn **Thêm vào màn hình chính (Add to Home Screen)** trên Android / iOS.
  - Đầy đủ chức năng quản trị: theo dõi nhiệt độ/độ ẩm DHT22, dòng điện Servo qua Rshunt + LM358, laser realtime, nhận cảnh báo quá nhiệt & kẹt dĩa, chỉnh góc kẹp/nhả (Servo 1–2) & xung đẩy/rút (Servo 3), chuyển quạt **Tự động / Thủ công (0–100% PWM)**, test từng bộ phận, nạp tồn kho, xem lịch sử đơn hàng & xuất log môi trường CSV.
- **Tùy chỉnh nhanh hằng số:** Các tham số mặc định (sức chứa tối đa `3` dĩa, timeout laser `5000ms`, giá bán, ngưỡng nhiệt độ...) được khai báo tập trung ngay đầu file `src/main/java/com/fruitvending/config/AppConstants.java` và cũng có thể chỉnh trực tiếp trong giao diện Quản trị.

---

## Hướng dẫn cài đặt & chạy

### Yêu cầu
- **Java 17** trở lên (ví dụ JDK 17 / JDK 21)
- **Apache Maven 3.8+** (hoặc mở trực tiếp thư mục này bằng **IntelliJ IDEA**, IDE sẽ tự nhận Maven)

### Cách 1: Chạy bằng Maven / IntelliJ IDEA
1. Mở project trong IntelliJ IDEA (chọn file `pom.xml`) hoặc mở terminal tại thư mục gốc dự án.
2. Build & chạy test:
   ```bash
   mvn clean test package
   ```
3. Chạy ứng dụng:
   - Trong IntelliJ: chạy `com.fruitvending.AppMain`
   - Hoặc chạy trực tiếp file JAR đã đóng gói (hoặc double-click `run.bat` trên Windows):
     ```bash
     java -jar target/fruit-vending-machine.jar
     ```
   - Tùy chọn dòng lệnh nếu cần chạy server không cần cửa sổ Swing:
     ```bash
     java -jar target/fruit-vending-machine.jar --headless --port=8081
     ```

### Tài khoản Quản trị mặc định
- **Tên đăng nhập:** `admin`
- **Mật khẩu:** `admin123`
*(Có thể đổi mật khẩu trong tab **Hệ thống** của trang Quản trị).*

---

## Hướng dẫn kết nối Mobile & Phần cứng thật

### 1. Kết nối Mobile Admin qua Wi-Fi
1. Cho Laptop và Điện thoại kết nối cùng **1 mạng Wi-Fi** (hoặc bật **Điểm phát sóng cá nhân / Hotspot** trên điện thoại rồi cho Laptop bắt vào).
2. Mở cửa sổ **PC Launcher** (hoặc vào tab **Hệ thống** trong trang Admin) để thấy **Mã QR Mobile**.
3. Dùng camera điện thoại quét mã QR để mở trang Quản trị Mobile.
   *(Nếu Windows Firewall hỏi quyền mạng khi chạy lần đầu, chọn **Allow access** cho Private/Public network).*

### 2. Nạp Firmware & Kết nối ESP32-S3 qua USB Serial
1. Mở thư mục `firmware/esp32_vending/` bằng **VS Code (PlatformIO)** hoặc chạy lệnh:
   ```bash
   pio run -d firmware/esp32_vending -t upload
   ```
   *(Tất cả chân GPIO, hệ số `Rshunt = 0.12Ω`, `LM358 Gain = 11x` và thông số mặc định nằm trong `firmware/esp32_vending/include/config.h`).*
2. Cắm ESP32-S3 N16R8 vào cổng USB của Laptop.
3. Vào **Admin trên PC → tab Hệ thống → Kết nối Phần cứng ESP32-S3 (USB Serial)**, chọn đúng cổng `COMx` và bấm **Kết nối USB Serial**.
4. Vào tab **Làm lạnh & Test** để tinh chỉnh **góc kẹp/mở của Servo 1–2 (GPIO 15, 16)**, **xung/thời gian đẩy/rút của Servo 3 360° (GPIO 18)** và **bật/tắt chế độ phát hiện bằng Laser** (mặc định tắt để chạy được ngay khi chưa lắp cảm biến laser).

### 3. Chuyển từ Mock PayOS sang PayOS thật
1. Vào **Admin trên PC → tab Hệ thống → Cổng thanh toán PayOS**.
2. Chuyển sang **PayOS Live**, nhập `Client ID`, `API Key`, `Checksum Key` và lưu lại.
