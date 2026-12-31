package vn.kma.ktx.billing;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.kma.ktx.audit.AuditTrail;
import vn.kma.ktx.auth.AuthService;
import vn.kma.ktx.web.ApiException;

/**
 * Cong to va tien dien nuoc. Quy tac tam (nhom chua chot): tieu thu = chi so ky nay - chi so thang truoc; tien phong
 * chia deu cho nguoi dang o, phan du moi nguoi them 1 dong tu nguoi dau.
 */
@Service
public class BillingService {
    private static final Logger LOG = LoggerFactory.getLogger(BillingService.class);
    private static final long MAX_AMOUNT = 50_000_000L;
    private static final List<String> KINDS = List.of("ELECTRIC", "WATER");

    /** skippedRooms: so phong co chi so ky nay nhung thieu thang truoc hoac khong co nguoi o. */
    public record Generated(int created, int skippedRooms) {
    }

    private final BillingRepository billing;
    private final InvoiceDetailRepository details;
    private final AuthService auth;
    private final AuditTrail audit;

    public BillingService(BillingRepository billing, InvoiceDetailRepository details, AuthService auth,
            AuditTrail audit) {
        this.billing = billing;
        this.details = details;
        this.auth = auth;
        this.audit = audit;
    }

    @Transactional
    public void addReading(String actor, long roomId, String kind, String period, long reading) {
        if (!billing.roomExists(roomId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ROOM_NOT_FOUND", "Không tìm thấy phòng");
        }
        if (billing.readingAt(roomId, kind, period).isPresent()) {
            throw rejected("READING_EXISTS", "Phòng đã có chỉ số của kỳ này");
        }
        OptionalLong before = billing.readingBefore(roomId, kind, period);
        OptionalLong after = billing.readingAfter(roomId, kind, period);
        // Chi so cong don chi tang.
        if (before.isPresent() && reading < before.getAsLong() || after.isPresent() && reading > after.getAsLong()) {
            throw rejected("READING_OUT_OF_ORDER", "Chỉ số không khớp với kỳ trước hoặc kỳ sau");
        }
        billing.insertReading(roomId, kind, period, reading, auth.requireUser(actor).id());
        audit.record(actor, "ADD_METER_READING", "ROOM", String.valueOf(roomId),
                "Nhập chỉ số " + kind + " kỳ " + period + ": " + reading);
        LOG.info("Da nhap chi so, roomId={}, kind={}, period={}, actor={}", roomId, kind, period, actor);
    }

    @Transactional
    public void addTariff(String actor, BillingRepository.Tariff tariff) {
        if (billing.tariffExists(tariff.kind(), tariff.validFrom())) {
            throw rejected("TARIFF_EXISTS", "Đã có đơn giá từ kỳ này");
        }
        billing.insertTariff(tariff);
        audit.record(actor, "ADD_TARIFF", "TARIFF", tariff.kind() + "-" + tariff.validFrom(),
                "Đơn giá " + tariff.unitPrice() + " đồng từ kỳ " + tariff.validFrom());
        LOG.info("Da them don gia, kind={}, validFrom={}, actor={}", tariff.kind(), tariff.validFrom(), actor);
    }

    /** Chay lai cung ky khong tao trung: khoan da co duoc bo qua. */
    @Transactional
    public Generated generate(String actor, String period) {
        BillingPlan plan = plan(period);
        for (BillingPlan.Issue issue : plan.issues()) {
            if (BillingPlan.NO_TARIFF.equals(issue.reason())) {
                throw rejected("TARIFF_MISSING", "Chưa có đơn giá " + issue.kind() + " cho kỳ này");
            }
            if (BillingPlan.AMOUNT_TOO_LARGE.equals(issue.reason())) {
                throw rejected("AMOUNT_TOO_LARGE", "Khoản thu vượt 50.000.000, kiểm tra lại chỉ số");
            }
        }
        int skippedRooms = (int) plan.issues().stream()
                .filter(issue -> BillingPlan.NO_PREVIOUS_READING.equals(issue.reason())
                        || BillingPlan.NO_OCCUPANT.equals(issue.reason()))
                .count();
        int created = apply(actor, period, plan);
        LOG.info("Tinh tien dien nuoc, period={}, created={}, skippedRooms={}, actor={}", period, created,
                skippedRooms, actor);
        return new Generated(created, skippedRooms);
    }

    /** Khoan dien nuoc se tao tu cac chi so da nhap cua ky, chua ghi gi. */
    public BillingPlan plan(String period) {
        String previous = YearMonth.parse(period).minusMonths(1).toString();
        List<BillingPlan.Line> lines = new ArrayList<>();
        List<BillingPlan.Issue> issues = new ArrayList<>();
        List<String> existing = new ArrayList<>();
        for (BillingRepository.MeterReading reading : billing.readings(period)) {
            if (!KINDS.contains(reading.kind())) {
                continue;
            }
            OptionalLong last = billing.readingAt(reading.roomId(), reading.kind(), previous);
            List<Long> occupants = billing.occupants(reading.roomId());
            String reason = null;
            if (occupants.isEmpty()) {
                reason = BillingPlan.NO_OCCUPANT;
            } else if (last.isEmpty()) {
                reason = BillingPlan.NO_PREVIOUS_READING;
            } else if (reading.reading() <= last.getAsLong()) {
                reason = BillingPlan.NO_USAGE;
            }
            if (reason == null) {
                reason = planRoom(reading, last.getAsLong(), occupants, lines, existing);
            }
            if (reason != null) {
                issues.add(new BillingPlan.Issue(reading.roomCode(), reading.kind(), reason));
            }
        }
        return new BillingPlan(lines, issues, existing);
    }

    /** Ghi cac khoan trong ke hoach; goi ben trong giao dich cua noi goi. */
    public int apply(String actor, String period, BillingPlan plan) {
        for (BillingPlan.Line line : plan.lines()) {
            billing.insertInvoice(line.studentId(), line.kind(), period, line.amount());
            details.save(line.studentId(), line.kind(), period, line.detail());
        }
        int created = plan.lines().size();
        if (created > 0) {
            audit.record(actor, "GENERATE_INVOICES", "PERIOD", period, "Tạo " + created + " khoản thu điện nước");
        }
        return created;
    }

    /** Chia tien mot cong to cho nguoi trong phong; tra ve ly do neu khong tinh duoc. */
    private String planRoom(BillingRepository.MeterReading reading, long previous, List<Long> occupants,
            List<BillingPlan.Line> lines, List<String> existing) {
        OptionalLong price = billing.unitPrice(reading.kind(), reading.period());
        if (price.isEmpty()) {
            return BillingPlan.NO_TARIFF;
        }
        long usage = reading.reading() - previous;
        long total = Math.multiplyExact(usage, price.getAsLong());
        long share = total / occupants.size();
        long remainder = total % occupants.size();
        if (share + (remainder > 0 ? 1 : 0) > MAX_AMOUNT) {
            return BillingPlan.AMOUNT_TOO_LARGE;
        }
        InvoiceDetail detail = new InvoiceDetail(reading.roomCode(), previous, reading.reading(), usage,
                price.getAsLong(), occupants.size());
        for (int i = 0; i < occupants.size(); i++) {
            long amount = share + (i < remainder ? 1 : 0);
            if (amount == 0) {
                continue;
            }
            if (billing.invoiceExists(occupants.get(i), reading.kind(), reading.period())) {
                existing.add(reading.kind());
            } else {
                lines.add(new BillingPlan.Line(occupants.get(i), reading.kind(), amount, detail));
            }
        }
        return null;
    }

    private static ApiException rejected(String code, String message) {
        LOG.warn("Tu choi thao tac thu phi, code={}", code);
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }
}
