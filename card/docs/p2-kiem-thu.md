# Kiểm thử giao dịch và Card Gateway

Chạy từ thư mục gốc Dormcard, dùng JDK 17 hoặc 21 và Maven 3.9. Máy chạy thử dùng JDK 21, Maven 3.9.16 và jCardSim 3.0.6.0. Các bài thử tạo dữ liệu tạm trong JVM, không kết nối thẻ thật hay cơ sở dữ liệu.

```powershell
mvn -f card/pom.xml clean test
```

Trên Windows có thể nhấp đúp `card\test-p2.cmd`. Tệp dùng Maven trong thư mục .tools cạnh bản clone nếu có, sau đó mới dùng PATH. Để chạy không dừng chờ, dùng `.\card\test-p2.cmd --no-pause`. Kiểm tra dòng BUILD SUCCESS và tổng theo mô-đun, tránh cộng trùng dòng theo lớp. Kết quả mong đợi là 4 ca ở card-core, 4 ở card-issuer và 14 ở dorm-applet, không bỏ qua ca nào. Surefire lưu kết quả trong `target/surefire-reports` của từng mô-đun.

## Chạy từng nhóm

```powershell
mvn -f card/pom.xml -pl card-core "-Dtest=GatewayTest,P2MutexTest" test
mvn -f card/pom.xml -pl card-issuer -am "-Dtest=IssuerServiceTest" "-Dsurefire.failIfNoSpecifiedTests=false" test
mvn -f card/pom.xml -pl applet -am "-Dtest=CardIntegrationTest,TerminalSessionTest" "-Dsurefire.failIfNoSpecifiedTests=false" test
mvn -f card/pom.xml -pl applet -am "-Dtest=WalletCounterTest,WalletLimitsTest,P2AtomicTest" "-Dsurefire.failIfNoSpecifiedTests=false" test
mvn -f card/pom.xml -pl applet -am "-Dtest=P2RejectionTest" "-Dsurefire.failIfNoSpecifiedTests=false" test
```

Khi chọn từng phương thức trong bảng dưới, thay `P2RejectionTest` ở lệnh cuối bằng `P2RejectionTest#tênPhươngThức`. Đối chiếu tên lớp và số ca trong log. Tùy chọn Surefire cho phép mô-đun phụ thuộc không chứa lớp được chọn.

## Dùng chung khung kiểm thử

Đặt bài thử trong `card/applet/src/test/java/dorm/p2`, khai báo `package dorm.p2`. Mỗi `new CardFixture()` nạp DormApplet trên CardSimulator riêng, giao thức T=1, AID 998877665500, cá thể hóa thẻ và cấp khóa thử. Dữ liệu mẫu chỉ dùng trong test. Dùng `f.cashier(s)`, `f.gate(s)` và `f.token(...)` trong luồng qua Gateway. Muốn thử APDU trực tiếp, xem TerminalSessionTest và gọi `f.send(ApduBuilder.select())` trước lệnh nghiệp vụ. Trong ca T2, phiên Gateway đã chọn applet nên bộ thử gửi trực tiếp yêu cầu thiếu token mà không chọn lại thẻ.

```java
@Test
void initialBalance() throws Exception {
    CardFixture f = new CardFixture();
    var balance = f.gateway.withSession(CardFixture.ENDPOINT, s -> {
        f.cashier(s);
        return s.balance();
    });
    assertEquals(0L, balance.amount());
    assertEquals(0L, balance.counter());
}
```

## Tình huống và biện pháp kiểm soát

| Mã | Nguy cơ | Điều kiện chấp nhận hoặc cách khôi phục | Kiểm thử |
|---|---|---|---|
| T1 | Phát lại biên nhận, lặp giao dịch | Kiểm chữ ký và counter kế tiếp tại bên nhận. Thẻ cũng kiểm counter trước ghi. | staleReceiptAndRepeatedTopUpAreRejected |
| T2 | Nạp thiếu token hoặc token sai số tiền | Khớp chữ ký của Issuer trên DCT1 và dữ liệu yêu cầu. | absentTokenAndTokenForAnotherAmountCannotCreditWallet |
| T3 | Sửa số tiền hoặc số dư | Xác minh toàn bộ 30 byte bằng khóa của thẻ đã xác thực. | signatureCoversAmountAndBalanceIndependently |
| T4 | Chứng thư không tin cậy hoặc sai thẻ | Kiểm chữ ký của Issuer được tin cậy và cardId. | untrustedCertificateAndWrongTerminalKeyAreRejected |
| T4 | Thiết bị sai khóa hoặc sai quyền | Xác thực HMAC một lần theo vai trò và mã thiết bị. | Cùng phương thức T4 và TerminalSessionTest |
| T5 | Thời gian cổng lùi | So với bản ghi mới nhất, trả 6987 và không ghi thêm. | olderGateTimestampDoesNotChangeHistory |
| Gián đoạn | Dừng trước commit hoặc mất phản hồi sau commit | Ghi theo hai vùng, công bố trong giao dịch. Xác thực lại, đọc biên nhận và đối chiếu trước khi xử lý tiếp. | P2AtomicTest, WalletLimitsTest |
| Đồng thời | Hai yêu cầu cùng thẻ | Hai Gateway dùng chung sessionKey trong một JVM. | P2MutexTest |

CardIntegrationTest đối chiếu nội dung biên nhận và nhật ký giữa Fake và jCardSim. Chữ ký của mỗi thẻ được xác minh riêng. WalletCounterTest đặt trạng thái sát giới hạn bằng lời gọi nội bộ trong kiểm thử đơn vị, không bổ sung lệnh APDU. TerminalSessionTest chỉ in tiêu đề APDU, độ dài và SW.

## Giới hạn thực nghiệm

- Kiểm tra biên nhận, chứng thư và counter phía nhận dùng bộ kiểm tra trong P2RejectionTest. Không thay cho kiểm thử sổ giao dịch của backend.
- jCardSim 3.0.6.0 không tự phục hồi các trường đã thay đổi khi abort. TearRuntime lưu và phục hồi số dư, counter và chỉ mục biên nhận khi applet gọi abort. Mã 6400 là tín hiệu giả lập trong ca thử. Hai vùng nội dung và chữ ký không được bộ thử khôi phục. Ca này kiểm tra ranh giới giao dịch và đường xử lý lỗi. Cần rút thẻ thật để kiểm chứng phần cứng.
- Mất phản hồi sau commit được tạo ở lớp kết nối, không dùng TearRuntime. Gửi đúng một yêu cầu thay đổi số dư và mở lại phiên để đối chiếu.
- PC/SC mới được biên dịch. Chưa kiểm thử đầu đọc thật, nhiều JVM, CAP trên chip hoặc quản lý khóa vận hành. Xem thêm [giao thức APDU](p2-apdu.md).
