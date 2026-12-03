package vn.kma.ktx.billing;

import java.time.YearMonth;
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
        String previous = YearMonth.parse(period).minusMonths(1).toString();
        int created = 0;
        int skippedRooms = 0;
        for (BillingRepository.MeterReading reading : billing.readings(period)) {
            if (!KINDS.contains(reading.kind())) {
                continue;
            }
            OptionalLong last = billing.readingAt(reading.roomId(), reading.kind(), previous);
            List<Long> occupants = billing.occupants(reading.roomId());
            if (last.isEmpty() || occupants.isEmpty()) {
                skippedRooms++;
                continue;
            }
            created += chargeRoom(reading, last.getAsLong(), occupants);
        }
        if (created > 0) {
            audit.record(actor, "GENERATE_INVOICES", "PERIOD", period, "Tạo " + created + " khoản thu điện nước");
        }
        LOG.info("Tinh tien dien nuoc, period={}, created={}, skippedRooms={}, actor={}", period, created,
                skippedRooms, actor);
        return new Generated(created, skippedRooms);
    }

    private int chargeRoom(BillingRepository.MeterReading reading, long previous, List<Long> occupants) {
        long usage = reading.reading() - previous;
        if (usage <= 0) {
            return 0;
        }
        long price = billing.unitPrice(reading.kind(), reading.period()).orElseThrow(
                () -> rejected("TARIFF_MISSING", "Chưa có đơn giá " + reading.kind() + " cho kỳ này"));
        long total = Math.multiplyExact(usage, price);
        long share = total / occupants.size();
        long remainder = total % occupants.size();
        int created = 0;
        for (int i = 0; i < occupants.size(); i++) {
            long amount = share + (i < remainder ? 1 : 0);
            if (amount > MAX_AMOUNT) {
                throw rejected("AMOUNT_TOO_LARGE", "Khoản thu vượt 50.000.000, kiểm tra lại chỉ số");
            }
            if (amount > 0 && !billing.invoiceExists(occupants.get(i), reading.kind(), reading.period())) {
                billing.insertInvoice(occupants.get(i), reading.kind(), reading.period(), amount);
                details.save(occupants.get(i), reading.kind(), reading.period(), new InvoiceDetail(reading.roomCode(),
                        previous, reading.reading(), usage, price, occupants.size()));
                created++;
            }
        }
        return created;
    }

    private static ApiException rejected(String code, String message) {
        LOG.warn("Tu choi thao tac thu phi, code={}", code);
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }
}
