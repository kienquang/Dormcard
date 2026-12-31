package vn.kma.ktx.billing;

import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.kma.ktx.audit.AuditTrail;
import vn.kma.ktx.web.ApiException;

/**
 * Tien phong. Quy tac tam (nhom chua chot): moi nguoi tra tron gia phong cua mot thang, khong chia theo so ngay o.
 */
@Service
public class RoomFeeService {
    private static final Logger LOG = LoggerFactory.getLogger(RoomFeeService.class);
    private static final String KIND = "ROOM";

    private final RoomFeeRepository fees;
    private final BillingRepository billing;
    private final InvoiceDetailRepository details;
    private final AuditTrail audit;

    public RoomFeeService(RoomFeeRepository fees, BillingRepository billing, InvoiceDetailRepository details,
            AuditTrail audit) {
        this.fees = fees;
        this.billing = billing;
        this.details = details;
        this.audit = audit;
    }

    public List<RoomFeeRepository.RoomFee> list() {
        return fees.list();
    }

    @Transactional
    public void setFee(String actor, long roomId, long monthlyFee) {
        if (!fees.save(roomId, monthlyFee)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ROOM_NOT_FOUND", "Không tìm thấy phòng");
        }
        audit.record(actor, "SET_ROOM_FEE", "ROOM", String.valueOf(roomId), "Giá phòng " + monthlyFee + " đồng/người");
        LOG.info("Da dat gia phong, roomId={}, actor={}", roomId, actor);
    }

    /** Chay lai cung ky khong tao trung. */
    @Transactional
    public int generate(String actor, String period) {
        int created = apply(actor, period, plan(period));
        LOG.info("Tinh tien phong, period={}, created={}, actor={}", period, created, actor);
        return created;
    }

    /** Khoan tien phong se tao cho ky, chua ghi gi. */
    public BillingPlan plan(String period) {
        List<BillingPlan.Line> lines = new ArrayList<>();
        List<String> existing = new ArrayList<>();
        for (RoomFeeRepository.Charge charge : fees.charges(period + "-01")) {
            if (billing.invoiceExists(charge.studentId(), KIND, period)) {
                existing.add(KIND);
            } else {
                lines.add(new BillingPlan.Line(charge.studentId(), KIND, charge.monthlyFee(),
                        new InvoiceDetail(charge.roomCode(), null, null, 1, charge.monthlyFee(), 1)));
            }
        }
        return new BillingPlan(lines, List.of(), existing);
    }

    /** Ghi cac khoan trong ke hoach; goi ben trong giao dich cua noi goi. */
    public int apply(String actor, String period, BillingPlan plan) {
        for (BillingPlan.Line line : plan.lines()) {
            billing.insertInvoice(line.studentId(), line.kind(), period, line.amount());
            details.save(line.studentId(), line.kind(), period, line.detail());
        }
        int created = plan.lines().size();
        if (created > 0) {
            audit.record(actor, "GENERATE_ROOM_FEES", "PERIOD", period, "Tạo " + created + " khoản tiền phòng");
        }
        return created;
    }
}
