package vn.kma.ktx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import vn.kma.ktx.access.AccessRepository;
import vn.kma.ktx.access.AccessService;
import vn.kma.ktx.audit.AuditChain;
import vn.kma.ktx.audit.AuditReader;
import vn.kma.ktx.audit.AuditTrail;
import vn.kma.ktx.auth.AuthService;
import vn.kma.ktx.auth.Role;
import vn.kma.ktx.auth.UserAdminService;
import vn.kma.ktx.billing.BillingRepository;
import vn.kma.ktx.billing.BillingService;
import vn.kma.ktx.card.BlacklistService;
import vn.kma.ktx.card.CardService;
import vn.kma.ktx.card.TerminalRepository;
import vn.kma.ktx.crypto.CardKeys;
import vn.kma.ktx.dormitory.DormitoryService;
import vn.kma.ktx.security.SecurityConfig;
import vn.kma.ktx.student.StudentService;
import vn.kma.ktx.wallet.LedgerRepository;
import vn.kma.ktx.wallet.LedgerService;

/** Moi endpoint: vai tro khong duoc phep nhan 403, chua dang nhap nhan 401, vai tro duoc phep qua duoc lop bao mat. */
@WebMvcTest
@Import(SecurityConfig.class)
// Khong phu thuoc application-local.yml cua may: man gia lap (chi de thu) luon tat khi kiem bang phan quyen.
@TestPropertySource(properties = {"ktx.security.jwt-secret=khoa-kiem-thu-du-dai-hon-ba-muoi-hai-byte",
        "ktx.simulator.enabled=false", "ktx.demo.seed=false"})
class AuthorizationMatrixTest {
    private static final String CARD = "0000000000000001";
    private static final String SIGNATURE = "00".repeat(256);

    @Autowired
    private MockMvc mvc;

    @MockitoBean private AuthService auth;
    @MockitoBean private UserAdminService users;
    @MockitoBean private StudentService students;
    @MockitoBean private vn.kma.ktx.student.PhotoService photos;
    @MockitoBean private DormitoryService dormitory;
    @MockitoBean private CardService cards;
    @MockitoBean private vn.kma.ktx.card.CardStockService cardStock;
    @MockitoBean private BlacklistService blacklist;
    @MockitoBean private TerminalRepository terminals;
    @MockitoBean private CardKeys keys;
    @MockitoBean private LedgerService ledgerService;
    @MockitoBean private LedgerRepository ledger;
    @MockitoBean private AccessService accessService;
    @MockitoBean private AccessRepository access;
    @MockitoBean private BillingService billingService;
    @MockitoBean private BillingRepository billing;
    @MockitoBean private AuditTrail auditTrail;
    @MockitoBean private vn.kma.ktx.selfservice.SelfServiceService selfService;
    @MockitoBean private vn.kma.ktx.selfservice.SupportRequestRepository supportRequests;
    @MockitoBean private vn.kma.ktx.selfservice.TopupOrderRepository topupOrders;
    @MockitoBean private AuditReader auditReader;
    @MockitoBean private AuditChain auditChain;
    @MockitoBean private vn.kma.ktx.billing.RoomFeeService roomFees;
    @MockitoBean private vn.kma.ktx.billing.PeriodBillingService periodBilling;
    @MockitoBean private vn.kma.ktx.billing.NoticeService noticeService;
    @MockitoBean private vn.kma.ktx.billing.NoticeRepository noticeStore;
    @MockitoBean private vn.kma.ktx.billing.InvoiceDetailRepository invoiceDetails;
    @MockitoBean private vn.kma.ktx.residency.ResidencyService residency;
    @MockitoBean private vn.kma.ktx.wallet.AlertService alerts;
    @MockitoBean private vn.kma.ktx.report.MonthlyReportRepository monthlyReports;
    @MockitoBean private vn.kma.ktx.report.SummaryRepository summaries;

    private static Arguments endpoint(String method, String path, String body, Role... allowed) {
        return Arguments.of(method, path, body, List.of(allowed));
    }

    static Stream<Arguments> endpoints() {
        Role admin = Role.ADMIN;
        Role student = Role.STUDENT;
        Role manager = Role.MANAGER;
        Role cashier = Role.CASHIER;
        String studentBody = "{\"studentCode\":\"SV1\",\"fullName\":\"A\",\"dateOfBirth\":\"2004-01-01\","
                + "\"contractEnd\":\"2027-01-01\"}";
        String room = "{\"buildingId\":1,\"code\":\"101\",\"capacity\":4}";
        String building = "{\"code\":\"A1\",\"name\":\"A\"}";
        String challenge = "{\"challenge\":\"" + CARD + "\"}";
        String receipt = "{\"type\":1,\"cardId\":\"" + CARD + "\",\"counter\":1,\"amount\":1,\"serviceCode\":0,"
                + "\"timestamp\":1,\"terminalId\":1,\"balanceAfter\":1,\"signature\":\"" + SIGNATURE + "\"}";
        String event = "{\"cardId\":\"" + CARD + "\",\"direction\":1,\"result\":0,\"sequence\":1,\"timestamp\":1,"
                + "\"gateId\":1}";
        return Stream.of(
                endpoint("POST", "/api/cards/" + CARD.substring(0, 16) + "/balance-transfer", "{}", admin),
                endpoint("GET", "/api/support-requests", null, admin, manager),
                endpoint("GET", "/api/topup-orders", null, admin, manager),
                endpoint("POST", "/api/topup-orders/1/confirm", "{}", admin),
                endpoint("POST", "/api/support-requests/1/decision", "{\"approve\":true}", admin, manager),
                endpoint("GET", "/api/me/topup-orders", null, student),
                endpoint("POST", "/api/me/requests", "{\"type\":\"OTHER\",\"note\":\"x\"}", student),
                endpoint("GET", "/api/users", null, admin),
                endpoint("POST", "/api/users", "{\"username\":\"abc\",\"role\":\"MANAGER\"}", admin),
                endpoint("PATCH", "/api/users/2", "{\"disabled\":true}", admin),
                endpoint("GET", "/api/students", null, admin, manager),
                endpoint("GET", "/api/students/1", null, admin, manager),
                endpoint("POST", "/api/students", studentBody, admin, manager),
                endpoint("PUT", "/api/students/1", studentBody, admin, manager),
                endpoint("GET", "/api/students/1/photo", null, admin, manager),
                endpoint("GET", "/api/me/photo", null, student),
                endpoint("GET", "/api/buildings", null, admin, manager),
                endpoint("POST", "/api/buildings", building, admin, manager),
                endpoint("PUT", "/api/buildings/1", building, admin, manager),
                endpoint("GET", "/api/rooms", null, admin, manager, cashier),
                endpoint("POST", "/api/rooms", room, admin, manager),
                endpoint("PUT", "/api/rooms/1", room, admin, manager),
                endpoint("GET", "/api/cards", null, admin, manager, cashier),
                endpoint("GET", "/api/card-stock", null, admin),
                endpoint("POST", "/api/card-stock/assign", "{\"studentIds\":[1]}", admin),
                endpoint("GET", "/api/cards/" + CARD, null, admin, manager, cashier),
                endpoint("POST", "/api/cards/issuance", "{\"studentId\":1,\"cardId\":\"" + CARD + "\"}", admin),
                endpoint("POST", "/api/cards/" + CARD + "/certificate",
                        "{\"modulus\":\"" + SIGNATURE + "\",\"exponent\":\"010001\"}", admin),
                endpoint("PUT", "/api/cards/" + CARD + "/state", "{\"state\":2}", admin),
                endpoint("POST", "/api/cards/" + CARD + "/admin-auth", challenge, admin),
                endpoint("GET", "/api/terminals", null, admin, manager, cashier),
                endpoint("POST", "/api/terminals", "{\"terminalId\":1,\"type\":1,\"name\":\"c\"}", admin),
                endpoint("POST", "/api/terminals/1/key", null, manager, cashier),
                endpoint("POST", "/api/cards/" + CARD + "/topup-tokens", "{\"amount\":1000,\"terminalId\":1}", cashier),
                endpoint("POST", "/api/transactions", receipt, cashier),
                endpoint("GET", "/api/transactions", null, admin, manager, cashier),
                endpoint("GET", "/api/security-alerts", null, admin, manager),
                endpoint("GET", "/api/gate/cards/" + CARD, null, manager),
                endpoint("POST", "/api/access-logs", event, manager),
                endpoint("GET", "/api/access-logs", null, admin, manager),
                endpoint("GET", "/api/access-logs/presence", null, admin, manager),
                endpoint("GET", "/api/meter-readings", null, admin, cashier),
                endpoint("POST", "/api/meter-readings",
                        "{\"roomId\":1,\"kind\":\"WATER\",\"period\":\"2026-11\",\"reading\":1}", admin, cashier),
                endpoint("GET", "/api/tariffs", null, admin, cashier),
                endpoint("POST", "/api/tariffs",
                        "{\"kind\":\"WATER\",\"unitPrice\":1,\"validFrom\":\"2026-11\"}", admin),
                endpoint("GET", "/api/invoices", null, admin, manager, cashier),
                endpoint("POST", "/api/invoices/generate", "{\"period\":\"2026-11\"}", admin),
                endpoint("GET", "/api/blacklist", null, admin),
                endpoint("POST", "/api/blacklist", "{\"cardId\":\"" + CARD + "\",\"reason\":\"x\"}", admin),
                endpoint("DELETE", "/api/blacklist/" + CARD, null, admin),
                endpoint("GET", "/api/billing-periods/preview?period=2026-12", null, admin),
                endpoint("POST", "/api/billing-periods/generate", "{\"period\":\"2026-12\"}", admin),
                endpoint("GET", "/api/billing-periods/notices?period=2026-12", null, admin),
                endpoint("POST", "/api/billing-periods/notices", "{\"period\":\"2026-12\",\"studentIds\":[1]}", admin),
                endpoint("GET", "/api/me/notices", null, student),
                endpoint("GET", "/api/room-fees", null, admin),
                endpoint("PUT", "/api/room-fees/1", "{\"monthlyFee\":1000}", admin),
                endpoint("POST", "/api/room-fees/generate", "{\"period\":\"2026-12\"}", admin),
                endpoint("GET", "/api/students/1/residency", null, admin, manager),
                endpoint("POST", "/api/students/1/residency", "{\"type\":\"CHECK_OUT\"}", admin, manager),
                endpoint("POST", "/api/security-alerts/1/resolve", "{\"note\":\"x\"}", admin, manager),
                endpoint("GET", "/api/reports/monthly?period=2026-12", null, admin),
                endpoint("GET", "/api/audit-logs", null, admin),
                endpoint("GET", "/api/audit-logs/verification", null, admin),
                endpoint("GET", "/api/reports/summary", null, admin, manager),
                endpoint("GET", "/api/reports/transactions?from=2026-11-01&to=2026-11-30&format=xlsx", null, admin),
                endpoint("GET", "/api/me/profile", null, student),
                endpoint("GET", "/api/me/cards", null, student),
                endpoint("GET", "/api/me/transactions", null, student),
                endpoint("GET", "/api/me/access-logs", null, student),
                endpoint("GET", "/api/me/invoices", null, student),
                endpoint("POST", "/api/me/cards/" + CARD + "/report-lost", null, student));
    }

    private int status(String method, String path, String body, Role role) {
        MockHttpServletRequestBuilder builder = request(HttpMethod.valueOf(method), path);
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        if (role != null) {
            builder.with(jwt().jwt(token -> token.subject("u").claim("role", role.name()))
                    .authorities(new SimpleGrantedAuthority("ROLE_" + role.name())));
        }
        try {
            return mvc.perform(builder).andReturn().getResponse().getStatus();
        } catch (Exception e) {
            // Dich vu gia tra null co the gay loi sau khi da qua lop bao mat.
            return 500;
        }
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("endpoints")
    void should_enforce_roles(String method, String path, String body, List<Role> allowed) {
        assertEquals(401, status(method, path, body, null), "an danh");
        Arrays.stream(Role.values()).forEach(role -> {
            int result = status(method, path, body, role);
            if (allowed.contains(role)) {
                assertNotEquals(403, result, role + " phai duoc phep");
                assertNotEquals(401, result, role + " phai duoc phep");
            } else {
                assertEquals(403, result, role + " phai bi chan");
            }
        });
    }
}
