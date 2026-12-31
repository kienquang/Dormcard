package vn.kma.ktx.tools;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.SecureRandom;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import vn.kma.ktx.crypto.CardKeys;
import vn.kma.ktx.gateway.CardException;
import vn.kma.ktx.gateway.SimulatedCard;
import vn.kma.ktx.receipt.Receipt;

/**
 * Cong cu thu nghiem: dong vai the (FakeCardGateway), quay thu phi va cong, goi API cua backend dang chay tren may
 * nay. Tao tai khoan thu ngan, bao ve tam va khoa chung khi ket thuc. Du lieu tao ra la du lieu that trong database.
 */
public class CardSimulator {
    private static final String PIN = "123456";
    private static final long GATE_ID = 900001;
    private static final long CASHIER_ID = 900002;
    private static final Set<String> LOCAL_HOSTS = Set.of("localhost", "127.0.0.1", "[::1]");
    private static final HexFormat HEX = HexFormat.of().withUpperCase();

    /** Loi API tra ve: giu ma loi de hien va kiem thu. */
    public static class Rejected extends RuntimeException {
        private final String code;

        Rejected(int status, String code) {
            super("Máy chủ từ chối: " + status + " " + code);
            this.code = code;
        }

        public String code() {
            return code;
        }
    }

    private record Account(String username, String password) {
        @Override
        public String toString() {
            return username;
        }
    }

    private final HttpClient http = HttpClient.newHttpClient();
    private final ObjectMapper json = new ObjectMapper();
    private final SecureRandom random = new SecureRandom();
    private final Map<Account, String> tokens = new HashMap<>();
    private final URI base;
    private final Account admin;

    private Account cashier;
    private Account guard;
    private long cashierUserId;
    private long guardUserId;
    private long gateId;
    private long cashierTerminalId;
    private SimulatedCard card;
    private String cardId;
    private long studentId;
    private int gateSequence;
    private Map<String, Object> lastReceipt;
    /** Bien nhan the da ky nhung chua gui len. */
    private final Deque<Map<String, Object>> held = new ArrayDeque<>();

    public CardSimulator(String baseUrl, String adminUsername, String adminPassword) {
        this.base = URI.create(baseUrl);
        if (!LOCAL_HOSTS.contains(base.getHost())) {
            throw new IllegalArgumentException("Công cụ giả lập chỉ chạy với máy chủ trên máy này");
        }
        this.admin = new Account(adminUsername.trim().toLowerCase(), adminPassword);
    }

    /** Dang nhap admin, tao thu ngan va bao ve tam, bao dam co thiet bi cong va thu phi. */
    public void prepare() {
        JsonNode me = call(admin, "GET", "/api/auth/me", null);
        if (!"ADMIN".equals(me.path("role").asText()) || me.path("mustChangePassword").asBoolean()) {
            throw new IllegalStateException("Cần tài khoản quản trị đã đổi mật khẩu tạm");
        }
        String suffix = HEX.formatHex(randomBytes(3)).toLowerCase();
        JsonNode cashierUser = createStaff("sim-thu-" + suffix, "CASHIER");
        cashierUserId = cashierUser.path("user").path("id").asLong();
        cashier = activate(cashierUser);
        JsonNode guardUser = createStaff("sim-cong-" + suffix, "MANAGER");
        guardUserId = guardUser.path("user").path("id").asLong();
        guard = activate(guardUser);
        gateId = terminal(1, GATE_ID, "Cổng giả lập");
        cashierTerminalId = terminal(2, CASHIER_ID, "Quầy giả lập");
    }

    /** Phat hanh the cho sinh vien dau tien chua co the. */
    public String issueCard() {
        Set<Long> holders = new HashSet<>();
        call(admin, "GET", "/api/cards", null).forEach(item -> {
            if (item.path("state").asInt() != 3) {
                holders.add(item.path("studentId").asLong());
            }
        });
        JsonNode student = null;
        for (JsonNode item : call(admin, "GET", "/api/students?size=100", null).path("items")) {
            if (!holders.contains(item.path("id").asLong())) {
                student = item;
                break;
            }
        }
        if (student == null) {
            throw new IllegalStateException("Không còn sinh viên nào chưa có thẻ. Thêm sinh viên trên web rồi chạy lại.");
        }
        studentId = student.path("id").asLong();
        byte[] id = randomBytes(8);
        cardId = HEX.formatHex(id);
        JsonNode keys = call(admin, "POST", "/api/cards/issuance", Map.of("studentId", studentId, "cardId", cardId));
        card = new SimulatedCard(id, PIN, (RSAPublicKey) CardKeys.publicKey(
                HEX.parseHex(keys.path("issuerModulus").asText()), HEX.parseHex(keys.path("issuerExponent").asText())),
                HEX.parseHex(keys.path("adminCardKey").asText()), HEX.parseHex(keys.path("terminalMasterKey").asText()));
        call(admin, "POST", "/api/cards/" + cardId + "/certificate", Map.of(
                "modulus", HEX.formatHex(card.publicKeyModulus()), "exponent", HEX.formatHex(card.publicKeyExponent())));
        call(admin, "PUT", "/api/cards/" + cardId + "/state", Map.of("state", 1, "reason", "Giả lập phát hành"));
        return "Đã phát hành thẻ " + cardId + " cho " + student.path("studentCode").asText() + " "
                + student.path("fullName").asText();
    }

    public String topup(long amount) {
        JsonNode token = call(cashier, "POST", "/api/cards/" + cardId + "/topup-tokens",
                Map.of("amount", amount, "terminalId", cashierTerminalId));
        Receipt signed = card.topup(amount, token.path("timestamp").asLong(), HEX.parseHex(token.path("token").asText()),
                cashierTerminalId, cashierKey());
        submit(receipt(signed, null));
        return "Đã nạp " + amount + " đ, số dư " + signed.balanceAfter() + " đ";
    }

    public String pay(int serviceCode, long amount) {
        submit(sign(serviceCode, amount, null));
        return "Đã thanh toán " + amount + " đ";
    }

    /** Tra khoan thu chua thanh toan dau tien cua chu the. */
    public String payInvoice() {
        JsonNode unpaid = call(admin, "GET", "/api/invoices?unpaidOnly=true&studentId=" + studentId, null);
        if (unpaid.isEmpty()) {
            return "Sinh viên này không còn khoản thu nào (tạo ở màn Khoản thu).";
        }
        JsonNode invoice = unpaid.get(0);
        long amount = invoice.path("amount").asLong();
        int service = switch (invoice.path("kind").asText()) {
            case "ELECTRIC" -> 1;
            case "WATER" -> 2;
            default -> 5;
        };
        submit(sign(service, amount, invoice.path("id").asLong()));
        return "Đã trả khoản thu " + invoice.path("kind").asText() + " kỳ " + invoice.path("period").asText() + ": "
                + amount + " đ";
    }

    public String gate(int direction, boolean curfewViolation) {
        JsonNode check = call(guard, "GET", "/api/gate/cards/" + cardId, null);
        if (!check.path("allowed").asBoolean()) {
            return "Cổng KHÔNG cho qua: " + check.path("reason").asText();
        }
        call(guard, "POST", "/api/access-logs", Map.of("cardId", cardId, "direction", direction,
                "result", curfewViolation ? 1 : 0, "sequence", ++gateSequence, "timestamp", now(), "gateId", gateId));
        return (direction == 1 ? "Đã VÀO" : "Đã RA") + (curfewViolation ? " (vi phạm giới nghiêm)" : "");
    }

    /** The da tru tien va ky nhung bien nhan bi giu lai, mo phong mat mang o quay. */
    public String holdPayment(long amount) {
        held.add(sign(5, amount, null));
        return "Thẻ đã trừ " + amount + " đ nhưng CHƯA gửi biên nhận (đang giữ " + held.size() + ")";
    }

    /** Gui bien nhan dang giu theo thu tu. */
    public String sendHeld() {
        int sent = 0;
        while (!held.isEmpty()) {
            submit(held.peek());
            held.remove();
            sent++;
        }
        return "Đã gửi " + sent + " biên nhận đang giữ";
    }

    /** Gui bien nhan MOI NHAT trong khi bien nhan cu con bi giu: may chu phai bao COUNTER_MISSING. */
    public String skipAheadPayment(long amount) {
        if (held.isEmpty()) {
            return "Hãy giữ lại một biên nhận trước (chức năng 6).";
        }
        Map<String, Object> newest = sign(5, amount, null);
        held.add(newest);
        submit(newest);
        return "Không mong đợi: máy chủ đã nhận biên nhận nhảy cóc";
    }

    public String replayLast() {
        if (lastReceipt == null) {
            return "Chưa có giao dịch nào để gửi lại.";
        }
        call(cashier, "POST", "/api/transactions", lastReceipt);
        return "Không mong đợi: máy chủ đã nhận biên nhận gửi lại";
    }

    public String tamperLast() {
        if (lastReceipt == null) {
            return "Chưa có giao dịch nào để sửa.";
        }
        Map<String, Object> forged = new LinkedHashMap<>(lastReceipt);
        forged.put("amount", (long) forged.get("amount") + 100_000);
        call(cashier, "POST", "/api/transactions", forged);
        return "Không mong đợi: máy chủ đã nhận biên nhận bị sửa";
    }

    public String blacklist() {
        call(admin, "POST", "/api/blacklist", Map.of("cardId", cardId, "reason", "Giả lập báo mất"));
        return "Đã đưa thẻ vào blacklist. Thử qua cổng hoặc nạp tiền để thấy bị chặn.";
    }

    public String unblacklist() {
        call(admin, "DELETE", "/api/blacklist/" + cardId, null);
        return "Đã gỡ thẻ khỏi blacklist";
    }

    public String status() {
        JsonNode server = call(admin, "GET", "/api/cards/" + cardId, null);
        return "Thẻ " + cardId + " | máy chủ: số dư " + server.path("balance").asLong() + " đ, counter "
                + server.path("lastCounter").asLong() + (server.path("blacklisted").asBoolean() ? ", ĐANG BỊ CHẶN" : "")
                + (server.path("needsReconciliation").asBoolean() ? ", cần đối soát" : "")
                + " | biên nhận đang giữ: " + held.size();
    }

    /** Khoa hai tai khoan tam; destroyCard thi huy the de sinh vien co the nhan the khac o lan chay sau. */
    public void finish(boolean destroyCard) {
        if (destroyCard && cardId != null) {
            call(admin, "PUT", "/api/cards/" + cardId + "/state", Map.of("state", 3, "reason", "Kết thúc giả lập"));
        }
        for (long userId : new long[] {cashierUserId, guardUserId}) {
            if (userId != 0) {
                call(admin, "PATCH", "/api/users/" + userId, Map.of("disabled", true));
            }
        }
    }

    private Map<String, Object> sign(int serviceCode, long amount, Long invoiceId) {
        return receipt(card.pay(serviceCode, amount, now(), cashierTerminalId, cashierKey()), invoiceId);
    }

    /** Xin khoa cua thiet bi thu phi tu may chu (giao thuc P2): thiet bi tu tinh chung xac thuc cho tung the. */
    private byte[] cashierKey() {
        JsonNode answer = call(cashier, "POST", "/api/terminals/" + cashierTerminalId + "/key", null);
        return HEX.parseHex(answer.path("key").asText());
    }

    private Map<String, Object> receipt(Receipt signed, Long invoiceId) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", signed.type() == vn.kma.ktx.receipt.ReceiptType.TOPUP ? 1 : 2);
        body.put("cardId", cardId);
        body.put("counter", signed.counter());
        body.put("amount", signed.amount());
        body.put("serviceCode", signed.serviceCode());
        body.put("timestamp", signed.timestamp());
        body.put("terminalId", signed.terminalId());
        body.put("balanceAfter", signed.balanceAfter());
        body.put("signature", HEX.formatHex(signed.signature()));
        body.put("invoiceId", invoiceId);
        return body;
    }

    private void submit(Map<String, Object> receipt) {
        call(cashier, "POST", "/api/transactions", receipt);
        lastReceipt = receipt;
    }

    private JsonNode createStaff(String username, String role) {
        return call(admin, "POST", "/api/users", Map.of("username", username, "role", role));
    }

    /** Doi mat khau tam thanh mat khau ngau nhien chi giu trong bo nho. */
    private Account activate(JsonNode created) {
        String username = created.path("user").path("username").asText();
        Account temporary = new Account(username, created.path("temporaryPassword").asText());
        String password = HEX.formatHex(randomBytes(16));
        call(temporary, "POST", "/api/auth/password",
                Map.of("oldPassword", temporary.password(), "newPassword", password));
        tokens.remove(temporary);
        return new Account(username, password);
    }

    private long terminal(int type, long defaultId, String name) {
        for (JsonNode item : call(admin, "GET", "/api/terminals", null)) {
            if (item.path("type").asInt() == type && item.path("active").asBoolean()) {
                return item.path("terminalId").asLong();
            }
        }
        call(admin, "POST", "/api/terminals", Map.of("terminalId", defaultId, "type", type, "name", name));
        return defaultId;
    }

    private JsonNode call(Account account, String method, String path, Object body) {
        String token = tokens.computeIfAbsent(account, this::login);
        HttpResponse<String> response = send(method, path, body, token);
        if (response.statusCode() == 401) {
            // Access token het han sau 15 phut.
            token = login(account);
            tokens.put(account, token);
            response = send(method, path, body, token);
        }
        return read(response);
    }

    private String login(Account account) {
        return read(send("POST", "/api/auth/login",
                Map.of("username", account.username(), "password", account.password()), null))
                .path("accessToken").asText();
    }

    private HttpResponse<String> send(String method, String path, Object body, String token) {
        try {
            HttpRequest.Builder request = HttpRequest.newBuilder(base.resolve(path))
                    .method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                            : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
            if (body != null) {
                request.header("Content-Type", "application/json");
            }
            if (token != null) {
                request.header("Authorization", "Bearer " + token);
            }
            return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new UncheckedIOException("Không kết nối được " + base + ", backend đã chạy chưa?", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private JsonNode read(HttpResponse<String> response) {
        try {
            JsonNode body = response.body().isEmpty() ? json.nullNode() : json.readTree(response.body());
            if (response.statusCode() >= 300) {
                throw new Rejected(response.statusCode(), body.path("code").asText("?"));
            }
            return body;
        } catch (JsonProcessingException e) {
            throw new Rejected(response.statusCode(), "NOT_JSON");
        }
    }

    private byte[] randomBytes(int length) {
        byte[] bytes = new byte[length];
        random.nextBytes(bytes);
        return bytes;
    }

    private static long now() {
        return Instant.now().getEpochSecond();
    }

    /** Dien giai loi the hoac loi may chu thanh mot dong. */
    static String explain(RuntimeException error) {
        if (error instanceof CardException card) {
            String meaning = switch (card.statusWord()) {
                case 0x6985 -> "token nạp không khớp counter của thẻ (còn biên nhận chưa gửi?)";
                case 0x6A84 -> "không đủ số dư";
                case 0x6A80 -> "số tiền không hợp lệ";
                case 0x6982 -> "chưa đủ quyền";
                default -> "lỗi thẻ";
            };
            return card.getMessage() + ": " + meaning;
        }
        return error.getMessage();
    }
}
