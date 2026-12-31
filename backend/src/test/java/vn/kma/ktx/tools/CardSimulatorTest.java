package vn.kma.ktx.tools;

import org.springframework.beans.factory.annotation.Autowired;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import vn.kma.ktx.access.AccessRepository;
import vn.kma.ktx.auth.InMemoryAuthStores;
import vn.kma.ktx.billing.BillingRepository;
import vn.kma.ktx.card.BlacklistRepository;
import vn.kma.ktx.card.Card;
import vn.kma.ktx.card.CardRepository;
import vn.kma.ktx.card.TerminalRepository;
import vn.kma.ktx.receipt.Receipt;
import vn.kma.ktx.student.InMemoryStudents;
import vn.kma.ktx.student.StudentInput;
import vn.kma.ktx.wallet.LedgerRepository;
import vn.kma.ktx.web.Hex;
import vn.kma.ktx.web.PageResult;

/** Cong cu gia lap goi qua HTTP vao ung dung that (bao mat, nghiep vu, khoa), chi thay CSDL bang bo nho. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties =
        "spring.autoconfigure.exclude="
        + "org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration,"
        + "org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration,"
        + "org.springframework.boot.autoconfigure.jdbc.JdbcClientAutoConfiguration,"
        + "org.springframework.boot.autoconfigure.jdbc.JdbcTemplateAutoConfiguration,"
        + "org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration")
@Import(CardSimulatorTest.Stores.class)
class CardSimulatorTest {
    private static final java.nio.file.Path JOURNAL = newJournal();
    private static final String TEMPORARY = "mat-khau-tam-123";
    private static final String PASSWORD = "mat-khau-quan-tri-moi";

    private static java.nio.file.Path newJournal() {
        try {
            java.nio.file.Path file = java.nio.file.Files.createTempFile("ktx-sim", ".jsonl");
            file.toFile().deleteOnExit();
            return file;
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    @DynamicPropertySource
    static void settings(DynamicPropertyRegistry registry) throws NoSuchAlgorithmException {
        KeyPairGenerator rsa = KeyPairGenerator.getInstance("RSA");
        rsa.initialize(2048);
        String issuer = Base64.getEncoder().encodeToString(rsa.generateKeyPair().getPrivate().getEncoded());
        registry.add("ktx.keys.issuer-private-key", () -> issuer);
        registry.add("ktx.keys.admin-master", () -> "000102030405060708090A0B0C0D0E0F");
        registry.add("ktx.keys.terminal-master", () -> "0F0E0D0C0B0A09080706050403020100");
        registry.add("ktx.simulator.enabled", () -> "true");
        registry.add("ktx.demo.seed", () -> "false");
        registry.add("ktx.simulator.journal-file", () -> JOURNAL.toString());
        registry.add("ktx.security.jwt-secret", () -> "khoa-kiem-thu-du-dai-hon-ba-muoi-hai-byte");
        registry.add("ktx.security.bootstrap-admin.username", () -> "admin");
        registry.add("ktx.security.bootstrap-admin.password", () -> TEMPORARY);
    }

    static final class Blacklist implements BlacklistRepository {
        final Map<String, Entry> entries = new LinkedHashMap<>();

        @Override
        public List<Entry> active() {
            return List.copyOf(entries.values());
        }

        @Override
        public boolean isListed(byte[] cardId) {
            return entries.containsKey(Hex.of(cardId));
        }

        @Override
        public void add(byte[] cardId, String reason, long userId) {
            entries.put(Hex.of(cardId), new Entry(Hex.of(cardId), reason, Instant.now()));
        }

        @Override
        public boolean remove(byte[] cardId) {
            return entries.remove(Hex.of(cardId)) != null;
        }
    }

    static final class Cards implements CardRepository {
        private final Map<String, Card> rows = new LinkedHashMap<>();
        private final Blacklist blacklist;

        Cards(Blacklist blacklist) {
            this.blacklist = blacklist;
        }

        private Card view(Card card) {
            return new Card(card.cardId(), card.studentId(), card.studentCode(), card.fullName(), card.state(),
                    card.balance(), card.lastCounter(), card.lastTimestamp(), null, null, null,
                    blacklist.entries.containsKey(card.cardId()), card.needsReconciliation(), card.modulus(),
                    card.exponent(), card.contractEnd());
        }

        @Override
        public List<Card> list(Long studentId) {
            return rows.values().stream().filter(card -> studentId == null || card.studentId() == studentId)
                    .map(this::view).toList();
        }

        @Override
        public Optional<Card> find(byte[] cardId) {
            return Optional.ofNullable(rows.get(Hex.of(cardId))).map(this::view);
        }

        @Override
        public Optional<Card> findForUpdate(byte[] cardId) {
            return find(cardId);
        }

        @Override
        public boolean hasLiveCard(long studentId) {
            return rows.values().stream().anyMatch(card -> card.studentId() == studentId && card.state() != 3);
        }

        @Override
        public void insert(byte[] cardId, long studentId) {
            rows.put(Hex.of(cardId), new Card(Hex.of(cardId), studentId, "SV1", "A", 0, 0, 0, 0, null, null, null,
                    false, false, null, null, LocalDate.now().plusYears(1)));
        }

        private void change(byte[] cardId, int state, long balance, long counter, long timestamp, boolean reconcile,
                byte[] modulus, byte[] exponent) {
            Card old = rows.get(Hex.of(cardId));
            rows.put(old.cardId(), new Card(old.cardId(), old.studentId(), old.studentCode(), old.fullName(), state,
                    balance, counter, timestamp, null, null, null, false, reconcile, modulus, exponent,
                    old.contractEnd()));
        }

        private Card row(byte[] cardId) {
            return rows.get(Hex.of(cardId));
        }

        @Override
        public void setPublicKey(byte[] cardId, byte[] modulus, byte[] exponent, byte[] certificate) {
            Card c = row(cardId);
            change(cardId, c.state(), c.balance(), c.lastCounter(), c.lastTimestamp(), c.needsReconciliation(),
                    modulus, exponent);
        }

        @Override
        public void setState(byte[] cardId, int state) {
            Card c = row(cardId);
            change(cardId, state, c.balance(), c.lastCounter(), c.lastTimestamp(), c.needsReconciliation(),
                    c.modulus(), c.exponent());
        }

        @Override
        public void updateLedger(byte[] cardId, long balance, long counter, long timestamp) {
            Card c = row(cardId);
            change(cardId, c.state(), balance, counter, timestamp, c.needsReconciliation(), c.modulus(), c.exponent());
        }

        @Override
        public void markNeedsReconciliation(byte[] cardId) {
            Card c = row(cardId);
            change(cardId, c.state(), c.balance(), c.lastCounter(), c.lastTimestamp(), true, c.modulus(),
                    c.exponent());
        }
    }

    @TestConfiguration
    static class Stores {
        @Bean
        vn.kma.ktx.gateway.TestReader testReader() {
            return new vn.kma.ktx.gateway.TestReader();
        }

        @Bean
        @Primary
        vn.kma.ktx.gateway.PcscHost testCardHost(vn.kma.ktx.gateway.TestReader reader) {
            return reader.host();
        }

        @Bean
        @Primary
        InMemoryAuthStores.Users userStore() {
            return new InMemoryAuthStores.Users();
        }

        @Bean
        @Primary
        InMemoryAuthStores.RefreshTokens tokenStore() {
            return new InMemoryAuthStores.RefreshTokens();
        }

        @Bean
        @Primary
        InMemoryAuthStores.Audit auditStore() {
            return new InMemoryAuthStores.Audit();
        }

        @Bean
        @Primary
        vn.kma.ktx.selfservice.InMemorySelfService.Requests supportRequestStore() {
            return new vn.kma.ktx.selfservice.InMemorySelfService.Requests();
        }

        @Bean
        @Primary
        vn.kma.ktx.selfservice.InMemorySelfService.Orders topupOrderStore() {
            return new vn.kma.ktx.selfservice.InMemorySelfService.Orders();
        }

        @Bean
        @Primary
        InMemoryStudents studentStore() {
            InMemoryStudents students = new InMemoryStudents();
            students.insert(new StudentInput("SV1", "A", LocalDate.of(2004, 1, 1), null, null,
                    LocalDate.now().plusYears(1)));
            return students;
        }

        @Bean
        @Primary
        Blacklist blacklistStore() {
            return new Blacklist();
        }

        @Bean
        @Primary
        Cards cardStore(Blacklist blacklist) {
            return new Cards(blacklist);
        }

        @Bean
        @Primary
        TerminalRepository terminalStore() {
            Map<Long, TerminalRepository.Terminal> rows = new LinkedHashMap<>();
            return new TerminalRepository() {
                @Override
                public List<Terminal> list() {
                    return List.copyOf(rows.values());
                }

                @Override
                public Optional<Terminal> find(long terminalId) {
                    return Optional.ofNullable(rows.get(terminalId));
                }

                @Override
                public void insert(Terminal terminal) {
                    rows.put(terminal.terminalId(), terminal);
                }
            };
        }

        @Bean
        @Primary
        LedgerRepository ledgerStore() {
            List<Receipt> receipts = new ArrayList<>();
            LedgerRepository ledger = mock(LedgerRepository.class);
            when(ledger.insert(any(), anyLong())).thenAnswer(call -> {
                receipts.add(call.getArgument(0));
                return (long) receipts.size();
            });
            return ledger;
        }

        @Bean
        @Primary
        BillingRepository billingStore() {
            BillingRepository billing = mock(BillingRepository.class);
            when(billing.invoices(any(), anyBoolean(), any())).thenReturn(List.of());
            return billing;
        }

        @Bean
        @Primary
        AccessRepository accessStore() {
            AccessRepository access = mock(AccessRepository.class);
            when(access.page(any(), any(), anyBoolean(), org.mockito.ArgumentMatchers.anyInt(),
                    org.mockito.ArgumentMatchers.anyInt())).thenReturn(new PageResult<>(List.of(), 0));
            return access;
        }
    }

    @MockitoBean
    private JdbcClient jdbc;
    @MockitoBean
    private vn.kma.ktx.student.PhotoRepository photoStore;
    @MockitoBean
    private vn.kma.ktx.billing.InvoiceDetailRepository invoiceDetailStore;
    @LocalServerPort
    private int port;

    private String post(String path, String body, String token) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.ofString()).body();
    }

    private String postPhoto(String base, byte[] jpeg, String token) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + base + "/photo"))
                .header("Content-Type", "image/jpeg").header("Authorization", "Bearer " + token)
                .POST(HttpRequest.BodyPublishers.ofByteArray(jpeg)).build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString()).body();
    }

    private HttpResponse<byte[]> getPhoto(String base, String token) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + base + "/photo"))
                .header("Authorization", "Bearer " + token).build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofByteArray());
    }

    private static String rejectedCode(Runnable action) {
        return assertThrows(CardSimulator.Rejected.class, action::run).code();
    }

    private String login(String password) throws Exception {
        Matcher token = Pattern.compile("\"accessToken\":\"([^\"]+)\"")
                .matcher(post("/api/auth/login", "{\"username\":\"admin\",\"password\":\"" + password + "\"}", null));
        return token.find() ? token.group(1) : null;
    }

    /** Doi mat khau tam o lan dau; cac ca kiem thu chay theo thu tu bat ky. */
    private String adminToken() throws Exception {
        String temporary = login(TEMPORARY);
        if (temporary != null) {
            post("/api/auth/password",
                    "{\"oldPassword\":\"" + TEMPORARY + "\",\"newPassword\":\"" + PASSWORD + "\"}", temporary);
        }
        return login(PASSWORD);
    }

    private String act(String token, String action) throws Exception {
        return post("/api/simulator/actions",
                "{\"action\":\"" + action + "\",\"studentId\":1,\"amount\":5000,\"serviceCode\":3}", token);
    }

    @Autowired
    private vn.kma.ktx.simulator.SimulatorService simulatorService;

    @Autowired
    private vn.kma.ktx.gateway.TestReader reader;

    @org.junit.jupiter.api.BeforeEach
    void insertBlankCard() {
        reader.insertBlankCard();
    }

    @Test
    void should_restore_simulated_cards_with_balance_pin_and_profile_after_a_restart() throws Exception {
        String token = adminToken();
        assertTrue(act(token, "ISSUE").startsWith("{\"ok\":true"));
        assertTrue(act(token, "TOPUP").startsWith("{\"ok\":true"));
        assertTrue(act(token, "TOPUP").startsWith("{\"ok\":true"));
        assertTrue(act(token, "PAY").startsWith("{\"ok\":true"));
        assertTrue(post("/api/simulator/actions", "{\"action\":\"CHANGE_PIN\",\"newPin\":\"654321\"}", token)
                .startsWith("{\"ok\":true"));
        assertTrue(act(token, "WRONG_PIN").startsWith("{\"ok\":true"));
        var before = simulatorService.states();

        simulatorService.reload();

        assertEquals(before, simulatorService.states());
        assertEquals(1, before.size());
        assertEquals(2, before.get(0).pinTries());
        assertTrue(act(token, "PAY").startsWith("{\"ok\":true"));
        assertTrue(act(token, "READ_PROFILE").contains("\"studentCode\":\"SV1\""));
        assertTrue(act(token, "DESTROY").contains("\"state\":null"));
        simulatorService.reload();
        assertTrue(simulatorService.states().isEmpty());
    }

    @Test
    void should_serve_the_card_screen_through_the_reader_api() throws Exception {
        String token = adminToken();
        assertTrue(post("/api/reader/issue", "{\"studentId\":1}", token).startsWith("{\"ok\":true"));
        String id = simulatorService.states().get(0).cardId();
        String base = "/api/reader/cards/" + id;

        assertTrue(post(base + "/topup", "{\"amount\":70000}", token).contains("\"serverBalance\":70000"));
        assertTrue(post(base + "/pin", "{\"newPin\":\"111111\"}", token).startsWith("{\"ok\":true"));
        assertTrue(post(base + "/pin", "{\"newPin\":\"abc\"}", token).contains("VALIDATION"));
        assertTrue(post(base + "/profile/write", "{}", token).startsWith("{\"ok\":true"));
        assertEquals("SV1", simulatorService.readProfile(id).studentCode());
        assertTrue(post("/api/reader/cards/ZZ/topup", "{\"amount\":1}", token).contains("VALIDATION"));
        assertFalse(post(base + "/topup", "{\"amount\":1}", null).contains("\"ok\""));

        byte[] photo = new byte[1000];
        new java.util.Random(7).nextBytes(photo);
        photo[0] = (byte) 0xFF;
        photo[1] = (byte) 0xD8;
        photo[2] = (byte) 0xFF;
        assertEquals(404, getPhoto(base, token).statusCode());
        assertTrue(postPhoto(base, photo, token).startsWith("{\"ok\":true"));
        assertArrayEquals(photo, getPhoto(base, token).body());
        simulatorService.reload();
        assertArrayEquals(photo, getPhoto(base, token).body());
        assertTrue(postPhoto(base, new byte[4097], token).contains("INVALID_PHOTO"));
        String terminated = post(base + "/terminate", "{}", token);
        assertTrue(terminated.contains("\"state\":null") && terminated.contains("ghi trạng thái hủy"), terminated);
        assertTrue(simulatorService.states().isEmpty());
        // Chip da biet minh bi huy, khong chi may chu.
        String again = post("/api/reader/issue", "{\"studentId\":1}", token);
        assertTrue(again.contains("READER_CARD_NOT_BLANK") && again.contains("thẻ đã hủy"), again);
    }

    @Test
    void should_verify_the_holder_when_a_card_is_scanned() throws Exception {
        String token = adminToken();
        assertTrue(post("/api/reader/issue", "{\"studentId\":1}", token).startsWith("{\"ok\":true"));
        String base = "/api/reader/cards/" + simulatorService.states().get(0).cardId();

        String wrong = post(base + "/scan", "{\"pin\":\"000000\"}", token);
        assertTrue(wrong.contains("\"ok\":false") && wrong.contains("SW_63C2"), wrong);
        assertEquals(2, simulatorService.states().get(0).pinTries());
        simulatorService.reload();
        assertEquals(2, simulatorService.states().get(0).pinTries());

        String good = post(base + "/scan", "{\"pin\":\"123456\"}", token);
        assertTrue(good.contains("\"allowed\":true") && good.contains("\"warnings\":[]"), good);
        assertTrue(good.contains("\"studentCode\":\"SV1\""), good);
        simulatorService.reload();
        assertEquals(3, simulatorService.states().get(0).pinTries());
        assertTrue(post(base + "/gate", "{\"direction\":1}", token).startsWith("{\"ok\":true"));
        assertTrue(post(base + "/pay-invoice", "{}", token).contains("SIM_NO_INVOICE"));
        assertTrue(post(base + "/terminate", "{}", token).contains("\"state\":null"));
    }

    private String get(String path, String token) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Authorization", "Bearer " + token).GET().build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString()).body();
    }

    @Autowired
    private vn.kma.ktx.selfservice.SelfServiceService selfService;

    @Test
    void should_write_a_paid_online_topup_to_the_card_exactly_once() throws Exception {
        String token = adminToken();
        assertTrue(post("/api/reader/issue", "{\"studentId\":1}", token).startsWith("{\"ok\":true"));
        String base = "/api/reader/cards/" + simulatorService.states().get(0).cardId();
        long order = selfService.createOrder("sv1", 1, 50_000);

        assertTrue(post(base + "/scan", "{\"pin\":\"123456\"}", token).contains("\"appliedTopup\":0"));
        selfService.confirmPayment("admin", order);
        String first = post(base + "/scan", "{\"pin\":\"123456\"}", token);
        String second = post(base + "/scan", "{\"pin\":\"123456\"}", token);

        assertTrue(first.contains("\"appliedTopup\":50000"), first);
        assertTrue(second.contains("\"appliedTopup\":0") && second.contains("\"chipBalance\":50000"), second);
        assertTrue(post(base + "/terminate", "{}", token).contains("\"state\":null"));
    }

    @Test
    void should_move_the_balance_of_a_terminated_card_to_the_new_card_exactly_once() throws Exception {
        String token = adminToken();
        assertTrue(post("/api/reader/issue", "{\"studentId\":1}", token).startsWith("{\"ok\":true"));
        String oldId = simulatorService.states().get(0).cardId();
        assertTrue(post("/api/reader/cards/" + oldId + "/topup", "{\"amount\":70000}", token).startsWith("{\"ok\":true"));
        assertTrue(post("/api/cards/" + oldId + "/balance-transfer", "{}", token).contains("CARD_NOT_TERMINATED"));
        post("/api/reader/cards/" + oldId + "/terminate", "{}", token);

        assertEquals("", post("/api/cards/" + oldId + "/balance-transfer", "{}", token));
        assertTrue(post("/api/cards/" + oldId + "/balance-transfer", "{}", token).contains("ALREADY_TRANSFERRED"));
        // Thẻ cũ đã được cá thể hóa nên không phát hành đè được; phải đổi sang thẻ trắng.
        assertTrue(post("/api/reader/issue", "{\"studentId\":1}", token).contains("READER_CARD_NOT_BLANK"));
        reader.insertBlankCard();
        assertTrue(post("/api/reader/issue", "{\"studentId\":1}", token).startsWith("{\"ok\":true"));
        String newId = simulatorService.states().get(0).cardId();
        // Cung sinh vien thi giu phan dau cua ma, chi tang lan cap.
        assertEquals(oldId.substring(0, 12), newId.substring(0, 12));
        assertEquals(Integer.parseInt(oldId.substring(12), 16) + 1, Integer.parseInt(newId.substring(12), 16));
        String base = "/api/reader/cards/" + newId;
        String scanned = post(base + "/scan", "{\"pin\":\"123456\"}", token);

        assertTrue(scanned.contains("\"appliedTopup\":70000") && scanned.contains("\"chipBalance\":70000"), scanned);
        assertTrue(post(base + "/terminate", "{}", token).contains("\"state\":null"));
    }

    @Test
    void should_run_every_web_simulator_action() throws Exception {
        String token = adminToken();

        for (String action : new String[] {"ISSUE", "TOPUP", "TOPUP", "TOPUP", "TOPUP", "PAY", "GATE_IN", "GATE_OUT", "BLOCK", "UNBLOCK"}) {
            assertTrue(act(token, action).startsWith("{\"ok\":true"), action);
        }
        assertTrue(act(token, "REPLAY").contains("COUNTER_REPLAY"));
        assertTrue(act(token, "TAMPER").contains("BAD_SIGNATURE"));
        assertTrue(act(token, "PAY_INVOICE").contains("SIM_NO_INVOICE"));
        assertTrue(act(token, "HOLD").startsWith("{\"ok\":true"));
        assertTrue(act(token, "SKIP_AHEAD").contains("COUNTER_MISSING"));
        assertTrue(act(token, "SEND_HELD").contains("\"heldReceipts\":0"));
        assertTrue(act(token, "DESTROY").contains("\"state\":null"));
        assertTrue(act(token, "TOPUP").contains("SIM_NO_CARD"));
    }

    @Test
    void should_drive_the_whole_card_lifecycle_against_the_real_application() throws Exception {
        adminToken();

        CardSimulator simulator = new CardSimulator("http://localhost:" + port, "admin", PASSWORD);
        simulator.prepare();
        assertTrue(simulator.issueCard().contains("SV1"));

        assertTrue(simulator.topup(100_000).contains("100000"));
        simulator.pay(3, 7_000);
        assertEquals("Đã VÀO", simulator.gate(1, false));
        assertEquals("COUNTER_REPLAY", rejectedCode(simulator::replayLast));
        assertEquals("BAD_SIGNATURE", rejectedCode(simulator::tamperLast));

        simulator.holdPayment(5_000);
        assertEquals("COUNTER_MISSING", rejectedCode(() -> simulator.skipAheadPayment(1_000)));
        assertTrue(simulator.sendHeld().contains("2"));
        assertTrue(simulator.status().contains("số dư 87000"));
        assertTrue(simulator.status().contains("counter 4"));

        simulator.blacklist();
        assertTrue(simulator.gate(2, false).contains("CARD_BLACKLISTED"));
        assertEquals("CARD_BLACKLISTED", rejectedCode(() -> simulator.topup(1_000)));
        simulator.unblacklist();
        assertEquals("Đã RA (vi phạm giới nghiêm)", simulator.gate(2, true));
        assertTrue(simulator.payInvoice().contains("không còn khoản thu"));

        simulator.finish(true);
    }

    @Test
    void should_refuse_to_target_a_remote_server() {
        assertThrows(IllegalArgumentException.class,
                () -> new CardSimulator("http://example.com:8080", "admin", "x"));
    }
}
