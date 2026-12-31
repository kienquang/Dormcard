package vn.kma.ktx.billing;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.kma.ktx.audit.AuditTrail;
import vn.kma.ktx.auth.AuthService;
import vn.kma.ktx.web.ApiException;

/** Gui phieu bao thu: sinh vien thay tren cong sinh vien, khong gui email hay tin nhan. */
@Service
public class NoticeService {
    private static final Logger LOG = LoggerFactory.getLogger(NoticeService.class);

    private final NoticeRepository notices;
    private final BillingRepository billing;
    private final AuthService auth;
    private final AuditTrail audit;

    public NoticeService(NoticeRepository notices, BillingRepository billing, AuthService auth, AuditTrail audit) {
        this.notices = notices;
        this.billing = billing;
        this.auth = auth;
        this.audit = audit;
    }

    public List<NoticeRepository.Notice> list(String period) {
        return notices.byPeriod(period);
    }

    /** Chi gui cho nguoi trong danh sach con khoan chua dong cua ky. */
    @Transactional
    public int send(String actor, String period, List<Long> studentIds) {
        Set<Long> owing = billing.invoices(period, true, null).stream()
                .map(BillingRepository.Invoice::studentId).collect(Collectors.toSet());
        List<Long> targets = studentIds.stream().distinct().filter(owing::contains).toList();
        if (targets.isEmpty()) {
            LOG.warn("Khong co ai de gui phieu bao, period={}, actor={}", period, actor);
            throw new ApiException(HttpStatus.CONFLICT, "NOTHING_TO_NOTIFY", "Không có sinh viên nào còn nợ kỳ này");
        }
        long userId = auth.requireUser(actor).id();
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        targets.forEach(studentId -> notices.save(studentId, period, userId, now));
        audit.record(actor, "SEND_PAYMENT_NOTICE", "PERIOD", period, "Gửi phiếu báo thu cho " + targets.size()
                + " sinh viên");
        LOG.info("Da gui phieu bao thu, period={}, sent={}, actor={}", period, targets.size(), actor);
        return targets.size();
    }
}
