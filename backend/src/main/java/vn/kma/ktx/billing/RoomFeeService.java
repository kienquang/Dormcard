package vn.kma.ktx.billing;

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
        int created = 0;
        for (RoomFeeRepository.Charge charge : fees.charges(period + "-01")) {
            if (!billing.invoiceExists(charge.studentId(), KIND, period)) {
                billing.insertInvoice(charge.studentId(), KIND, period, charge.monthlyFee());
                details.save(charge.studentId(), KIND, period,
                        new InvoiceDetail(null, null, null, 1, charge.monthlyFee(), 1));
                created++;
            }
        }
        if (created > 0) {
            audit.record(actor, "GENERATE_ROOM_FEES", "PERIOD", period, "Tạo " + created + " khoản tiền phòng");
        }
        LOG.info("Tinh tien phong, period={}, created={}, actor={}", period, created, actor);
        return created;
    }
}
