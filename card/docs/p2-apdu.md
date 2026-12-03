# Dormcard P2

Thiết lập dùng CLA `B0`, AID applet `998877665500` và APDU ngắn. Số trong dữ liệu là big-endian không dấu. Thời điểm là Unix giây. `service` là mã dịch vụ 1 byte, còn `amount` và số dư dùng chung đơn vị nguyên mà hệ thống chọn.

## APDU

| INS | Lệnh | P1, P2 và dữ liệu | Trả về |
|---|---|---|---|
| `40` | `BALANCE` | `00 00`, không dữ liệu. PIN còn hợp lệ hoặc phiên thu phí. | `balance[4] \| counter[4]` |
| `41` | `PAY` | `00 00`, `nextCounter[4] \| amount[4] \| service[1] \| unixSeconds[4]`. Cần PIN còn hợp lệ và phiên thu phí. | Nội dung biên nhận 30 byte |
| `42` | `TOPUP` | Cùng định dạng với `PAY`. Cần phiên thu phí và token issuer đã nạp đủ hai nửa. | Nội dung biên nhận 30 byte |
| `50`, `51` | `ENTER`, `EXIT` | `00 00`, `unixSeconds[4]`. Cần phiên cổng. | `9000` nếu ghi được |
| `52` | `GET_ACCESS_LOG` | P1 là chỉ mục `0` đến `19` từ mới nhất, P2 `00`. Cần phiên cổng. | `unixSeconds[4] \| type[1] \| terminalId[4]`, `type` là `1` vào hoặc `2` ra |
| `53` | `GET_PUBKEY` | P1 là số nửa `0` hoặc `1`, P2 `00`. | 128 byte đầu hoặc cuối modulus RSA-2048. Exponent là `65537`. |
| `54` | `STAGE_TOPUP` | P1 là `0` rồi `1`, P2 `00`, 128 byte chữ ký mỗi lệnh. Cần phiên thu phí. | `9000` |
| `55` | `GET_RECEIPT` | P1 `0` hoặc `1` đọc nửa chữ ký, `2` đọc nội dung, P2 `00`. Cần phiên thu phí có đúng `terminalId` của giao dịch mới nhất. | 128 byte mỗi nửa chữ ký hoặc nội dung 30 byte |
| `61` | `GET_CHALLENGE` | `01 00` cho terminal. | Nonce terminal 16 byte |
| `62` | `AUTH_TERMINAL` | `00 00`, `role[1] \| terminalId[4] \| mac[32]`. `role` là `1` cho cổng hoặc `2` cho thu phí. | `9000` khi xác thực thành công |
| `70` | `PERSONALIZE` | P1 `03`, P2 `0` rồi `1`, 128 byte mỗi nửa modulus issuer RSA-2048. Hoặc P1 `04`, P2 `00`, `expiresUnix[4] \| startMinute[2] \| endMinute[2]`. | `9000` |

Nạp khóa issuer ở bước 03 và cấu hình ra/vào ở bước 04 trước khi kích hoạt thẻ. Đọc GET_STATUS để xác nhận trạng thái nếu bước kích hoạt mất phản hồi.

## Định dạng dữ liệu ký

```text
terminalKey = HMAC-SHA256(termMaster, "DCK1" | role[1] | terminalId[4])
terminalMac = HMAC-SHA256(terminalKey, "DCA1" | cardId[8] | role[1] | terminalId[4] | nonce[16])
topupBody   = "DCT1" | cardId[8] | nextCounter[4] | amount[4] | service[1] | unixSeconds[4] | terminalId[4]
receiptBody = cardId[8] | counter[4] | type[1] | amount[4] | service[1] | unixSeconds[4] | terminalId[4] | balance[4]
```

Các chuỗi có dấu ngoặc kép dùng ASCII. `termMaster` là 16 byte được phát hành cho thẻ. `type` trong biên nhận là `1` cho thanh toán hoặc `2` cho nạp tiền. Issuer ký `topupBody`, còn thẻ ký `receiptBody` bằng `SHA256withRSA` với khóa riêng tương ứng. Chữ ký dài 256 byte. `IssuerService` ký chứng thư đồ án `DCC1 | cardId[8] | modulus[256] | signature[256]`. Để xác minh biên nhận, kiểm tra chứng thư với khóa công khai issuer đã tin cậy và đối chiếu `cardId` trước khi dùng khóa chứng thư để xác minh biên nhận.

## Kiểm tra trạng thái và đồng bộ khi lỗi

- `6982` báo thiếu quyền, khóa terminal sai hoặc token không khớp. `6985` báo sai counter, thiếu cấu hình, vi phạm giờ giới nghiêm hoặc sai thứ tự phiên. `6A84` báo thiếu tiền. `6A80` báo dữ liệu hay số tiền ngoài miền hợp lệ. `6984` báo hết hạn, `6987` báo thời gian lùi và `6A83` báo hết bản ghi.
- Mỗi giao dịch yêu cầu `nextCounter` bằng bộ đếm hiện tại cộng 1. Applet công bố đồng thời bộ đếm, số dư và biên nhận mới nhất. Nếu giao dịch mất phản hồi, xác thực lại với cùng thiết bị rồi đọc `lastReceipt()` và đối chiếu nội dung đã gửi trước khi quyết định xử lý tiếp. `CardGateway` không tự gửi lại lệnh đổi số dư.
- Giới nghiêm dùng phút trong ngày theo UTC+7, đầu khoảng tính vào và cuối khoảng loại ra. Hai mốc giống nhau tắt giới nghiêm. Vào trong giờ giới nghiêm bị từ chối, ra vẫn được ghi khi thẻ còn hạn. Hạn dùng là mốc loại trừ cho cả vào và ra. Applet dùng thời gian do thiết bị cổng đã xác thực gửi.
- Xác minh biên nhận theo chuỗi issuer → chứng thư thẻ → chữ ký biên nhận. Đối chiếu cardId và bộ đếm khi dùng biên nhận.

Bộ test Maven chạy trên jCardSim và Fake. Bộ chuyển đổi và trình xác minh SDK 2.2.2 kiểm tra tệp CAP. Với đầu đọc thật, còn cần xác minh thẻ hỗ trợ RSA-2048, SHA-256, HMAC-SHA256, bộ nhớ và APDU qua PC/SC, gồm cả khi rút thẻ giữa giao dịch.
