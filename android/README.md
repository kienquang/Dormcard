# DormCard Android (Kotlin + Jetpack Compose)

Ứng dụng di động dành cho Sinh viên KTX trong hệ thống **Java Card Dormitory**, kết nối trực tiếp tới REST API của `Dormcard/backend` (`origin/main`, cổng `8081`, đường dẫn `/api/`).

## Tính năng chính
- **Đăng nhập JWT + Android Keystore + Auto Refresh Token:** mã hóa `accessToken`/`refreshToken` bằng AES-256-GCM trong `AndroidKeyStore`; tự đẩy về màn Đăng nhập khi phiên hết hạn; hỗ trợ bắt buộc đổi mật khẩu lần đầu và đổi mật khẩu tài khoản chủ động (`POST /api/auth/password`).
- **Giao tiếp chip Java Card 2 lớp (ưu tiên theo thứ tự):**
  1. **NFC thật (`IsoDep`):** chạm thẻ Java Card vật lý cài `DormApplet` (AID `998877665500`, CLA `0xB0`) để đọc `GET_STATUS` (`0x24`), xác thực `VERIFY_PIN` (`0x20`), đổi PIN (`0x21`), mở khóa bằng PUK (`0x22`), đọc số dư/counter (`0x40`) và đọc hồ sơ/ảnh trực tiếp trên chip (`0x31`, `0x33`).
  2. **Thẻ ảo cục bộ (`VirtualCardApplet`):** mô phỏng máy trạng thái `DormApplet` khi chạy trên Emulator không có NFC.
- **Hồ sơ, ảnh thẻ, ví & báo mất thẻ:** xem hồ sơ (`GET /api/me/profile`), ảnh JPEG (`GET /api/me/photo`), danh sách thẻ (`GET /api/me/cards`), giờ giới nghiêm & hạn ra/vào cổng, đối chiếu số dư trên chip NFC, báo mất thẻ khẩn cấp (`POST /api/me/cards/{cardId}/report-lost`), và cho phép vào chế độ chỉ đọc ngay cả khi sinh viên chưa được cấp thẻ.
- **Lịch sử Giao dịch & Ra/Vào cổng có phân trang (`Tải thêm`):** `GET /api/me/transactions`, `GET /api/me/access-logs`.
- **Khoản thu, lệnh nạp tiền & 6 loại yêu cầu hỗ trợ:** khối tóm tắt tổng tiền chưa đóng & so sánh số dư thẻ, chi tiết chỉ số công tơ cũ → mới (`GET /api/me/invoices`), tạo/hủy lệnh nạp tiền kèm mã tham chiếu `KTX{id} {studentCode}` / chuyển từ thẻ cũ (`POST /api/me/topup-orders`), gửi đủ 6 loại yêu cầu (`UPDATE_PROFILE`, `REISSUE_CARD`, `UNLOCK_PIN`, `CHANGE_ROOM`, `EXTEND_CONTRACT`, `OTHER`) với trạng thái Việt hóa.

## Cách mở & chạy bằng Android Studio
1. Chạy `Dormcard/backend` trên máy tính (cổng `8081` theo `Dormcard/backend/application-local.yml`).
2. Mở thư mục `android` bằng **Android Studio** và chờ Gradle Sync hoàn tất.
3. Chọn **Build Variant** phù hợp rồi bấm **Run**:
   - **`emulatorDebug`** (mặc định cho Android Emulator): tự động trỏ `http://10.0.2.2:8081/api/`.
   - **`deviceDebug`** (cho điện thoại Android thật): mặc định trỏ `http://127.0.0.1:8081/api/` (dùng cùng `adb reverse tcp:8081 tcp:8081`), hoặc truyền `-Pdormcard.deviceBaseUrl=http://<IP-LAN>:8081/api/` (hay đặt trong `gradle.properties`) khi chạy qua Wi-Fi.
4. Đăng nhập bằng tài khoản **Sinh viên** (`ROLE_STUDENT`). Tài khoản quản trị/nhân viên sử dụng trên Web.

## Chạy Unit Test & Build
```powershell
.\gradlew.bat testEmulatorDebugUnitTest assembleEmulatorDebug assembleDeviceDebug
```
