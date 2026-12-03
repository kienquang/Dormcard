# Thẻ ký túc xá: Backend và Web quản trị (P3)

Phần của P3 theo tài liệu "Phân chia cv" và "Hợp đồng APDU: Thẻ ký túc xá (v0.1)".

| Đường dẫn | Nội dung |
|---|---|
| `docs/contracts/openapi.yaml` | Hợp đồng API (bản nháp 0.1.0). P4 dựng mock server từ file này |
| `docs/erd.md` | Sơ đồ quan hệ dữ liệu |
| `backend/` | Spring Boot 3.4 (Java 21), Flyway, SQL Server |
| `web/` | Web quản trị Angular, xem `web/README.md` |
| `card/` | Thư viện giao tiếp thẻ (Card Gateway, bên phát hành) và module build applet |
| `DormCard/` | Mã nguồn applet Java Card |

## Cài đặt cho người mới

Cần có: JDK 21, Maven 3.9, Node.js (bản chạy được Angular của `web/`), SQL Server.

Các thư mục `card/`, `DormCard/`, `backend/`, `web/` phải nằm cạnh nhau: module applet trong `card/` biên dịch mã nguồn từ `DormCard/src`.

1. Tạo database trống trong SQL Server, ví dụ `KtxBackend`.
2. Cài thư viện thẻ và applet vào kho Maven trên máy. **Bắt buộc làm trước backend**, và làm lại mỗi khi `card/` hoặc `DormCard/src` thay đổi:
   ```
   cd card
   mvn install
   ```
3. Trong `backend/`, chép `application-local.example.yml` thành `application-local.yml` rồi điền kết nối SQL Server, `jwt-secret` và mật khẩu quản trị ban đầu.
4. Sinh khóa phát hành thẻ, dán khối `keys:` in ra vào `application-local.yml`:
   ```
   cd backend
   mvn -q compile
   java -cp target/classes vn.kma.ktx.crypto.KeyGenTool
   ```
5. Không có đầu đọc thẻ thì đặt `ktx.simulator.enabled: true` trong `application-local.yml` để dùng thẻ giả lập.
6. Chạy backend trong `backend/`: `mvn spring-boot:run`. Flyway tự tạo và cập nhật bảng.
7. Chạy web: `cd web`, `npm install`, `npm start`, rồi mở `http://localhost:4200`.

Không đưa lên git: `application-local.yml` (mật khẩu, khóa) và `backend/data/` (nhật ký thẻ giả lập, có PIN). Cả hai đã nằm trong `.gitignore`. Mỗi máy có database, khóa và thẻ giả lập riêng.

## Chạy backend
1. Tạo database trống riêng trong SQL Server, ví dụ `KtxBackend` (không dùng chung `KtxCard` của bản thử nghiệm cũ).
2. Khai báo kết nối theo một trong hai cách:
   - **File cấu hình (như `appsettings.Development.json`):** sao chép `backend/application-local.example.yml` thành `backend/application-local.yml` rồi điền URL, tài khoản, mật khẩu. File này không được đưa lên git.
   - **Biến môi trường:** `KTX_DB_URL`, `KTX_DB_USER`, `KTX_DB_PASSWORD` (dùng khi triển khai).
3. Trong `backend/`: `mvn spring-boot:run` (hoặc mở thư mục bằng NetBeans rồi Run). Flyway tạo bảng ở lần chạy đầu.
4. Kiểm thử: `mvn test`.

## Đã có
- OpenAPI, schema `V1__init.sql`, khung ứng dụng.
- Xác minh biên nhận theo mục 7 và 8 của hợp đồng (`ReceiptVerifier`), 16 ca kiểm thử.

## Đăng nhập và phân quyền
- `/api/auth/login`, `/refresh`, `/logout`, `/me`, `/password`. Access token JWT 15 phút, token làm mới 7 ngày, chỉ dùng một lần (dùng lại thì thu hồi mọi phiên).
- Mật khẩu BCrypt, 10 đến 72 byte; sai 5 lần thì khóa tên đăng nhập 15 phút (lưu trong bộ nhớ, mất khi khởi động lại).
- Tài khoản còn mật khẩu tạm chỉ gọi được `/api/auth/**`.
- Đổi mật khẩu và tạo quản trị đầu tiên được ghi `audit_log` theo chuỗi hash.
- Giới hạn: khóa tài khoản chỉ có hiệu lực khi access token cũ hết hạn (tối đa 15 phút).
- Cấu hình thêm trong `application-local.yml`: `ktx.security.jwt-secret` (bắt buộc) và `ktx.security.bootstrap-admin` (lần đầu), xem file `.example`.

## Sinh viên và tài khoản
- `/api/students` (tìm, phân trang, thêm, sửa) và `/api/users` (tạo, khóa, mở khóa, đặt lại mật khẩu, đổi vai trò), chỉ `ADMIN`.
- Mật khẩu tạm do máy chủ sinh, trả về một lần. Tài khoản `STUDENT` gắn đúng một hồ sơ và không đổi sang vai trò khác.
- Không tự khóa hay đổi quyền chính mình. Không xếp được vào phòng đã đủ người.
- Thay đổi so với bản hợp đồng đầu, **cần nhóm duyệt**: `GET /api/users?studentId=`, trường `studentCode`/`fullName` trong danh sách tài khoản, `role` khi `PATCH`, `PUT /api/buildings/{id}`, `PUT /api/rooms/{id}`, `buildingCode` của phòng. Tòa, phòng chưa có xóa.

## Thẻ, giao dịch, ra vào, thu phí, báo cáo
Đã có API cho mọi đường dẫn trong `openapi.yaml` (trừ xuất PDF) và màn quản trị tương ứng.

- **Khóa phát hành (bắt buộc cho thẻ và nạp tiền):** trong `backend/` chạy `mvn compile` rồi
  `java -cp target/classes vn.kma.ktx.crypto.KeyGenTool`, dán khối `keys:` vào `application-local.yml` dưới `ktx:`.
  Thiếu khóa thì ứng dụng vẫn chạy, các API cần khóa trả `KEYS_NOT_CONFIGURED`.
- **Giao thức thẻ theo P2** (`card/docs/p2-apdu.md`): RSA-2048, chữ ký `SHA256withRSA`, bố cục biên nhận 30 byte của P2,
  token nạp ký trên `"DCT1" | cardId | counter | amount | service | thời điểm | terminalId` (token chỉ dùng được cho
  đúng quầy và đúng giao dịch), xác thực thiết bị bằng HMAC-SHA256 với khóa riêng từng thiết bị
  (`POST /api/terminals/{id}/key`). Mã loại trong **dữ liệu ký của thẻ** là 1 trả, 2 nạp; API và CSDL vẫn là 1 nạp, 2 trả.
  Migration `V5` nới cột khóa/chữ ký lên 256 byte. **Khóa issuer cũ (RSA-1024) bị từ chối khi khởi động**: chạy lại
  `KeyGenTool` và dán khóa mới vào `application-local.yml`. Thẻ giả lập và biên nhận ký bằng khóa cũ không còn xác minh được.
- Thư viện thẻ của P2 nằm ở `card/` (`card-core`, `card-issuer`) và `card/applet` đóng gói lại mã nguồn applet
  `DormCard/src` (đã ghép lệnh của P2). **Trước khi dựng backend chạy `mvn install` trong `card/`** (xem `card/README.md`).
- Thẻ giả lập của backend (`gateway/SimulatedCard`) chạy **applet DormCard thật trên jCardSim** qua `CardGateway` của P2,
  nên mọi thao tác đi qua đúng APDU: PIN (khóa sau 3 lần sai, mở bằng PUK), đổi PIN, ghi và đọc hồ sơ lên thẻ (mã SV, họ tên,
  ngày sinh, lớp, phòng, hạn hợp đồng; ngày dạng `ddMMyyyy`), xác thực thiết bị, nạp, trả, biên nhận. Số dư và counter "trên
  thẻ" ở màn Bàn thử thẻ ảo được đọc từ thẻ bằng lệnh `BALANCE` qua phiên thu phí (không dùng PIN). Đầu đọc thật chỉ cần đổi
  sang `PcscCardTransport`. Cách gán mã trường hồ sơ (1 mã SV, 2 họ tên, 3 ngày sinh, 4 lớp, 5 phòng, 6 hết hợp đồng) là
  **suy ra từ độ dài trường trong applet**, cần Kiên xác nhận. Lượt vào/ra cổng vẫn do máy chủ ghi, chưa gửi `ENTER/EXIT` xuống thẻ.
- Xuất báo cáo: chỉ `xlsx`. `format=pdf` trả `FORMAT_NOT_SUPPORTED` (cần thêm thư viện).

Quy tắc do P3 tạm chọn, **cần nhóm duyệt**:
- Tiền điện nước = (chỉ số kỳ này - tháng trước) x đơn giá, chia đều cho người đang ở, phần dư mỗi người thêm 1 đồng.
- Cổng coi thẻ hết hạn theo `contract_end` của hồ sơ.
- Chưa giới hạn số tiền mỗi lần nạp (mới có trần số dư 50.000.000). Chưa có gỡ cờ cần đối soát và đóng cảnh báo.
- Thêm so với hợp đồng: `/api/tariffs`, lọc `studentId` cho thẻ, khoản thu, ra vào.

## Chưa có
- Xuất PDF.
- Nối với thẻ thật: chưa có đầu đọc; chưa cài applet P2 lên thẻ và chưa thử RSA-2048/HMAC-SHA256 trên chip thật. Quyết định đầu đọc đặt ở đâu vẫn chờ nhóm.
- Gỡ cờ cần đối soát, đóng cảnh báo, xóa tòa/phòng/sinh viên (hợp đồng chưa có).
- Chưa chạy trọn ứng dụng với SQL Server thật; câu SQL đã được chạy thử riêng trên LocalDB.

## Đề xuất cần nhóm duyệt
- Vai trò `GUARD` (cổng) và `CASHIER` (thu phí): suy ra từ các màn hình của P4.
- API `submitReceipt` yêu cầu đủ mọi trường preimage, nên Card Gateway của P2 phải trả `cardId`, loại, số tiền, mã dịch vụ, thời gian, `terminalId` cùng số dư, counter, chữ ký.
- Quy trình đối soát khi mất biên nhận (`COUNTER_MISSING`): schema đã có cột `needs_reconciliation`, chưa có luật đặt và gỡ.
- Thứ tự `result`/`sequence` của lượt vào ra do cổng gửi lên chưa được thẻ ký, nên backend tin cổng (đúng phạm vi v0.1 của hợp đồng).

## Giả lập thẻ để thử và demo
Backend đang chạy và đã có `ktx.keys`, rồi trong `backend/` chạy `gia-lap-the.cmd`. Công cụ hỏi mật khẩu admin, phát hành
thẻ cho một sinh viên chưa có thẻ, rồi cho nạp, thanh toán, qua cổng và thử các tình huống gian lận. Dữ liệu tạo ra là
dữ liệu thật trong database đang dùng, không xóa được qua web.

Cách khác, ngay trên web: đặt `ktx.simulator.enabled: true` rồi làm theo luồng sau. Mặc định tắt.

1. **Quản lý nội trú > Sinh viên**, mở hồ sơ rồi bấm **Cấp thẻ KTX** (hoặc **Thẻ và thiết bị > Thẻ > Cấp thẻ mới**): chọn sinh viên, đặt PIN, hoàn tất.
2. Mở thẻ vừa cấp (**Thẻ > bấm vào thẻ**): nạp tiền, xem giao dịch, đổi PIN hoặc mở khóa PUK, đọc và ghi hồ sơ trên thẻ, khóa hoặc hủy thẻ.
3. **Thẻ và thiết bị > Quẹt thẻ** (cổng, quầy thu phí, kiểm tra phòng): chọn thẻ, nhập PIN; màn hình báo hợp lệ hay từ chối, hiện ảnh và hồ sơ đọc từ chip, cho vào/ra cổng và thu khoản nợ.
4. Tự phục vụ: sinh viên đăng nhập cổng sinh viên để báo mất thẻ, gửi yêu cầu hỗ trợ và tạo lệnh nạp tiền. Quản trị xử lý ở **Quản lý nội trú > Yêu cầu của sinh viên** (xác nhận đã nhận tiền, duyệt yêu cầu). Lệnh nạp đã xác nhận được ghi vào chip một lần ở lần quẹt thẻ hợp lệ tiếp theo. Cần migration `V6__self_service.sql` (Flyway tự chạy khi khởi động).
Cấp lại thẻ khi mất: báo mất, hủy hẳn thẻ cũ, ở chi tiết thẻ cũ bấm **Chuyển số dư sang thẻ mới**, cấp thẻ mới (hồ sơ và ảnh được ghi tự động), đặt PIN, rồi quẹt thẻ mới để nhận tiền. Số dư chuyển là số máy chủ đang ghi nhận; `ktx.transfer.hold-hours` (mặc định 0) là thời gian giữ lại chờ các quầy gửi hết biên nhận. Báo cáo tháng tách dòng chuyển số dư khỏi tiền nạp; bảng Giao dịch, biểu đồ Tổng quan và file Excel vẫn hiện nó như một lần nạp.

5. Sang **Công cụ phát triển > Bàn thử thẻ ảo** để thử thanh toán, qua cổng, báo mất và các tình huống gian lận.

Màn Thẻ làm việc với chip qua API đầu đọc `/api/reader` (thay được bằng đầu đọc thật). `/api/simulator` chỉ phục vụ bàn thử.
Cả hai API chỉ để thử nên không nằm trong `openapi.yaml`.

## Ảnh và in thẻ
Hồ sơ sinh viên > **In thẻ**: tải ảnh (tự cắt 3:4, 300x400) và in hai mặt đúng cỡ 85,6 x 54 mm. Ảnh lưu ở bảng
`student_photo` (migration `V2`). Ảnh ghi vào chip (tối đa 4096 byte) là việc của màn phát hành.

## Tiền phòng, nội trú, cảnh báo, bản in, dữ liệu demo
- **Giá phòng** (Tài chính): giá theo người mỗi tháng, nút tạo khoản `ROOM` theo kỳ. Chưa tính theo số ngày ở.
- **Nội trú** (trong hồ sơ sinh viên): nhận, chuyển, trả phòng, gia hạn, có lịch sử. Sửa hồ sơ trực tiếp không ghi lịch sử.
- **Cảnh báo**: đóng kèm ghi chú; gỡ cờ đối soát khi thẻ không còn cảnh báo mở.
- **In / lưu PDF** qua trình duyệt: biên lai giao dịch, phiếu thu và phiếu báo thu, báo cáo tháng.
- **Dữ liệu demo**: tạo database trống riêng, trỏ `spring.datasource.url` sang đó, đặt `ktx.demo.seed: true` (cần
  `ktx.keys`). Chạy một lần, tạo sinh viên mã `DM....`. Không tạo tài khoản đăng nhập.

## Cách tính khoản thu và thông báo đóng tiền

Lúc tạo khoản thu, backend lưu cách tính vào `invoice_detail` (migration `V4`): điện nước là
`(chỉ số mới - chỉ số cũ) × đơn giá`, chia cho số người trong phòng; tiền phòng là `1 tháng × giá phòng`. Đổi đơn giá
hay chuyển phòng sau đó không làm đổi phiếu cũ. Khoản tạo trước `V4` chỉ được bổ sung cách tính khi tính lại ra đúng số
tiền; khoản tiền phòng cũ không được bổ sung.

Cổng sinh viên hiện thông báo các khoản chưa đóng kèm phiếu báo thu. Web không có nút trừ tiền vì ví nằm trên chip:
thanh toán phải quẹt thẻ tại quầy thu phí.
