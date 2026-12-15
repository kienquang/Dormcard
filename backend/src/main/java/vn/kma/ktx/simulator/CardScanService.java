package vn.kma.ktx.simulator;

import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import vn.kma.ktx.access.AccessService;
import vn.kma.ktx.billing.BillingRepository;
import vn.kma.ktx.gateway.SimulatedCard;
import vn.kma.ktx.selfservice.SelfServiceService;
import vn.kma.ktx.selfservice.TopupOrder;
import vn.kma.ktx.web.Hex;

/**
 * Quẹt thẻ: kiểm tra PIN trên chip, đọc hồ sơ từ chip rồi đối chiếu với máy chủ để trả lời "có chấp nhận người cầm
 * thẻ này không". Lý do trả về là mã ổn định, màn hình tự đổi ra chữ.
 */
@Service
@ConditionalOnProperty(name = "ktx.simulator.enabled", havingValue = "true")
class CardScanService {
    private static final Logger LOG = LoggerFactory.getLogger(CardScanService.class);

    /** chip là dữ liệu đọc từ thẻ; denials làm thẻ bị từ chối, warnings chỉ cần chú ý. */
    record Scan(String cardId, long studentId, boolean allowed, List<String> denials, List<String> warnings,
            SimulatedCard.Profile chip, long chipBalance, long serverBalance, int unpaidCount, long unpaidTotal,
            long appliedTopup) {
    }

    private final SimulatorService simulator;
    private final AccessService access;
    private final BillingRepository billing;

    private final SelfServiceService selfService;

    CardScanService(SimulatorService simulator, AccessService access, BillingRepository billing,
            SelfServiceService selfService) {
        this.selfService = selfService;
        this.simulator = simulator;
        this.access = access;
        this.billing = billing;
    }

    Scan scan(String actor, String cardId, String pin) {
        simulator.checkPin(cardId, pin);
        SimulatedCard.Profile chip = simulator.readProfile(cardId);
        long studentId = simulator.studentIdOf(cardId);
        // Tiền nạp online chỉ vào thẻ khi thẻ được chấp nhận (không bị khóa, báo mất hay hết hạn).
        long appliedTopup = access.check(Hex.bytes(simulator.state(cardId).cardId())).allowed()
                ? applyPaidTopups(actor, cardId, studentId) : 0;
        SimulatorService.State state = simulator.state(cardId);

        // Cùng một quy tắc với cổng: blacklist, trạng thái thẻ, hạn hợp đồng.
        AccessService.GateCheck check = access.check(Hex.bytes(state.cardId()));
        List<String> denials = check.allowed() ? List.of() : List.of(check.reason());

        List<String> warnings = new ArrayList<>();
        if (!chip.equals(simulator.expectedProfile(cardId))) {
            warnings.add("PROFILE_OUTDATED");
        }
        if (state.cardBalance() != state.serverBalance()) {
            warnings.add("BALANCE_MISMATCH");
        }
        if (state.needsReconciliation()) {
            warnings.add("NEEDS_RECONCILIATION");
        }

        List<BillingRepository.Invoice> unpaid = billing.invoices(null, true, studentId);
        LOG.debug("Quet the, cardId={}, denials={}, warnings={}, unpaid={}", state.cardId(), denials, warnings,
                unpaid.size());
        return new Scan(state.cardId(), studentId, denials.isEmpty(), denials, warnings, chip, state.cardBalance(),
                state.serverBalance(), unpaid.size(),
                unpaid.stream().mapToLong(BillingRepository.Invoice::amount).sum(), appliedTopup);
    }

    private long applyPaidTopups(String actor, String cardId, long studentId) {
        long total = 0;
        for (TopupOrder order : selfService.orders(studentId)) {
            if (!TopupOrder.PAID.equals(order.status()) || !selfService.claim(actor, order.id())) {
                continue;
            }
            long counter;
            try {
                counter = simulator.creditOnce(cardId, actor, order.amount());
            } catch (RuntimeException e) {
                selfService.release(actor, order.id());
                LOG.warn("Khong ghi duoc tien nap online, cardId={}, orderId={}", cardId, order.id(), e);
                break;
            }
            selfService.applied(actor, order.id(), cardId, counter);
            total += order.amount();
        }
        return total;
    }
}
