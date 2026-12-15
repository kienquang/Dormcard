package vn.kma.ktx.selfservice;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import vn.kma.ktx.audit.AuditTrail;
import vn.kma.ktx.card.Card;
import vn.kma.ktx.card.CardService;
import vn.kma.ktx.web.ApiException;

/** Yeu cau ho tro va lenh nap online: sinh vien tao, quan tri xu ly, man Quet the ghi tien len chip. */
@Service
public class SelfServiceService {
    private static final Logger LOG = LoggerFactory.getLogger(SelfServiceService.class);
    private static final int MAX_OPEN_ORDERS = 3;
    private static final String REQUEST = "SUPPORT_REQUEST";
    private static final String ORDER = "TOPUP_ORDER";
    private static final Set<String> OPEN_ORDER =
            Set.of(TopupOrder.WAITING_PAYMENT, TopupOrder.PAID, TopupOrder.APPLYING);

    private final SupportRequestRepository requests;
    private final TopupOrderRepository orders;
    private final AuditTrail audit;

    private final CardService cards;
    private final Duration transferHold;

    /** holdHours: thoi gian giu lai truoc khi chuyen so du, de cac quay kip gui het bien nhan cua the cu. */
    public SelfServiceService(SupportRequestRepository requests, TopupOrderRepository orders, AuditTrail audit,
            CardService cards, @Value("${ktx.transfer.hold-hours:0}") long holdHours) {
        this.cards = cards;
        this.transferHold = Duration.ofHours(holdHours);
        this.requests = requests;
        this.orders = orders;
        this.audit = audit;
    }

    public List<SupportRequest> requests(Long studentId) {
        return requests.list(studentId);
    }

    public List<TopupOrder> orders(Long studentId) {
        return orders.list(studentId);
    }

    /** Moi loai chi co mot yeu cau dang cho, tranh gui trung. */
    public long createRequest(String actor, long studentId, String type, String note) {
        boolean pending = requests.list(studentId).stream()
                .anyMatch(r -> r.type().equals(type) && SupportRequest.PENDING.equals(r.status()));
        if (pending) {
            throw refuse("REQUEST_PENDING", "Bạn đã có một yêu cầu cùng loại đang chờ duyệt");
        }
        long id = requests.insert(studentId, type, note.trim());
        done(actor, "CREATE_SUPPORT_REQUEST", REQUEST, id, "Gửi yêu cầu " + type);
        return id;
    }

    public void decide(String actor, long id, boolean approve, String response) {
        SupportRequest request = requireRequest(id);
        if (!approve && (response == null || response.isBlank())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "REASON_REQUIRED", "Từ chối phải ghi lý do");
        }
        String to = approve ? SupportRequest.APPROVED : SupportRequest.REJECTED;
        move(requests.transition(id, SupportRequest.PENDING, to, response, actor));
        done(actor, approve ? "APPROVE_SUPPORT_REQUEST" : "REJECT_SUPPORT_REQUEST", REQUEST, id,
                (approve ? "Duyệt" : "Từ chối") + " yêu cầu " + request.type());
    }

    public void complete(String actor, long id) {
        SupportRequest request = requireRequest(id);
        move(requests.transition(id, SupportRequest.APPROVED, SupportRequest.DONE, null, actor));
        done(actor, "COMPLETE_SUPPORT_REQUEST", REQUEST, id, "Hoàn tất yêu cầu " + request.type());
    }

    public long createOrder(String actor, long studentId, long amount) {
        long open = orders.list(studentId).stream().filter(o -> o.sourceCard() == null && OPEN_ORDER.contains(o.status())).count();
        if (open >= MAX_OPEN_ORDERS) {
            throw refuse("TOO_MANY_ORDERS", "Bạn đang có " + MAX_OPEN_ORDERS + " lệnh nạp chưa hoàn tất");
        }
        long id = orders.insert(studentId, amount);
        done(actor, "CREATE_TOPUP_ORDER", ORDER, id, "Tạo lệnh nạp " + amount + " đ");
        return id;
    }

    /** Sinh vien chi huy duoc lenh cua minh va chua thanh toan. */
    public void cancelOwnOrder(String actor, long studentId, long id) {
        if (requireOrder(id).studentId() != studentId) {
            LOG.warn("Huy lenh nap cua nguoi khac, orderId={}, actor={}", id, actor);
            throw orderNotFound();
        }
        cancel(actor, id);
    }

    public void cancel(String actor, long id) {
        requireOrder(id);
        move(orders.transition(id, TopupOrder.WAITING_PAYMENT, TopupOrder.CANCELLED, actor, null));
        done(actor, "CANCEL_TOPUP_ORDER", ORDER, id, "Hủy lệnh nạp");
    }

    /** Xac nhan da nhan tien; tu day lenh cho duoc ghi len the. */
    public void confirmPayment(String actor, long id) {
        TopupOrder order = requireOrder(id);
        move(orders.transition(id, TopupOrder.WAITING_PAYMENT, TopupOrder.PAID, actor, null));
        done(actor, "CONFIRM_TOPUP_PAYMENT", ORDER, id, "Xác nhận đã nhận " + order.amount() + " đ");
    }

    /** Giu lenh truoc khi ghi len chip; false neu lenh khong con cho ghi. */
    public boolean claim(String actor, long id) {
        TopupOrder order = requireOrder(id);
        if (order.sourceCard() != null && Instant.now().isBefore(order.createdAt().plus(transferHold))) {
            LOG.debug("Lenh chuyen so du con trong thoi gian giu, orderId={}", id);
            return false;
        }
        return orders.transition(id, TopupOrder.PAID, TopupOrder.APPLYING, actor, null);
    }

    /** Chip chua nhan tien: tra lenh ve de ghi lan sau. */
    public void release(String actor, long id) {
        orders.transition(id, TopupOrder.APPLYING, TopupOrder.PAID, actor, null);
        LOG.warn("Chua ghi duoc lenh nap len the, orderId={}", id);
    }

    public void applied(String actor, long id, String cardId, long counter) {
        orders.transition(id, TopupOrder.APPLYING, TopupOrder.APPLIED, actor, cardId);
        orders.recordCounter(id, counter);
        done(actor, "APPLY_TOPUP_ORDER", ORDER, id, "Ghi tiền nạp online lên thẻ " + cardId);
    }

    /**
     * Chuyen so du may chu dang ghi nhan cua the da huy sang the moi cua cung sinh vien (ghi len chip o lan quet the).
     * The phai HUY han: chi blacklist thi con mo lai duoc va tien se ton tai o ca hai the.
     */
    public long transferBalance(String actor, byte[] sourceCardId) {
        Card source = cards.require(sourceCardId);
        if (source.state() != Card.TERMINATED) {
            throw refuse("CARD_NOT_TERMINATED", "Phải hủy hẳn thẻ cũ trước khi chuyển số dư");
        }
        if (source.needsReconciliation()) {
            throw refuse("NEEDS_RECONCILIATION", "Thẻ cũ đang cần đối soát nên chưa chuyển được");
        }
        if (source.balance() <= 0) {
            throw refuse("NO_BALANCE", "Thẻ cũ không còn số dư");
        }
        boolean moved = orders.list(source.studentId()).stream()
                .anyMatch(o -> source.cardId().equals(o.sourceCard()));
        if (moved) {
            throw refuse("ALREADY_TRANSFERRED", "Số dư của thẻ này đã được chuyển");
        }
        long id = orders.insertTransfer(source.studentId(), source.balance(), source.cardId(), actor);
        done(actor, "TRANSFER_CARD_BALANCE", ORDER, id,
                "Chuyển " + source.balance() + " đ từ thẻ đã hủy " + source.cardId());
        return id;
    }

    private SupportRequest requireRequest(long id) {
        return requests.find(id).orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "REQUEST_NOT_FOUND", "Không tìm thấy yêu cầu"));
    }

    private TopupOrder requireOrder(long id) {
        return orders.find(id).orElseThrow(SelfServiceService::orderNotFound);
    }

    private static ApiException orderNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Không tìm thấy lệnh nạp");
    }

    private static void move(boolean changed) {
        if (!changed) {
            throw refuse("STATUS_CHANGED", "Trạng thái đã thay đổi, hãy tải lại");
        }
    }

    private static ApiException refuse(String code, String message) {
        LOG.warn("Tu choi thao tac tu phuc vu, code={}", code);
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }

    private void done(String actor, String action, String objectType, long id, String description) {
        audit.record(actor, action, objectType, String.valueOf(id), description);
        LOG.info("{} thanh cong, id={}, actor={}", action, id, actor);
    }
}
