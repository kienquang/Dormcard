package vn.kma.ktx.billing;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Thu tien theo thang: gop tien phong, dien va nuoc cua mot ky vao mot lan xem truoc va mot lan tao. */
@Service
public class PeriodBillingService {
    private static final Logger LOG = LoggerFactory.getLogger(PeriodBillingService.class);
    private static final List<String> METER_KINDS = List.of("ELECTRIC", "WATER");
    private static final List<String> KINDS = List.of("ROOM", "ELECTRIC", "WATER");

    /** newInvoices, newAmount: se tao khi bam tao; existing: da co tu truoc. */
    public record KindSummary(String kind, int newInvoices, long newAmount, int existing) {
    }

    /** occupiedRooms: phong co nguoi o; roomsWithReadings: trong do da nhap du dien va nuoc cua ky. */
    public record Preview(String period, int occupiedRooms, int roomsWithReadings, List<KindSummary> kinds,
            List<BillingPlan.Issue> issues, List<BillingPlan.Line> lines, List<BillingRepository.Resident> residents) {
    }

    public record Generated(int created) {
    }

    private final BillingService utilities;
    private final RoomFeeService roomFees;
    private final BillingRepository billing;
    private final RoomFeeRepository fees;

    public PeriodBillingService(BillingService utilities, RoomFeeService roomFees, BillingRepository billing,
            RoomFeeRepository fees) {
        this.utilities = utilities;
        this.roomFees = roomFees;
        this.billing = billing;
        this.fees = fees;
    }

    public Preview preview(String period) {
        BillingPlan room = roomFees.plan(period);
        BillingPlan utility = utilities.plan(period);

        Set<String> entered = new HashSet<>();
        for (BillingRepository.MeterReading reading : billing.readings(period)) {
            entered.add(reading.roomCode() + "|" + reading.kind());
        }
        Set<Long> billable = new HashSet<>();
        List<RoomFeeRepository.Charge> charges = fees.charges(period + "-01");
        charges.forEach(charge -> billable.add(charge.studentId()));

        List<BillingPlan.Issue> issues = new ArrayList<>();
        int occupiedRooms = 0;
        int roomsWithReadings = 0;
        for (RoomFeeRepository.RoomFee fee : fees.list()) {
            if (fee.occupied() == 0) {
                continue;
            }
            occupiedRooms++;
            List<String> missing = METER_KINDS.stream()
                    .filter(kind -> !entered.contains(fee.roomCode() + "|" + kind)).toList();
            if (missing.isEmpty()) {
                roomsWithReadings++;
            }
            missing.forEach(kind -> issues.add(new BillingPlan.Issue(fee.roomCode(), kind, BillingPlan.NO_READING)));
            if (fee.monthlyFee() == null) {
                issues.add(new BillingPlan.Issue(fee.roomCode(), "ROOM", BillingPlan.NO_ROOM_FEE));
            } else if (charges.stream().filter(c -> c.roomCode().equals(fee.roomCode())).count() < fee.occupied()) {
                issues.add(new BillingPlan.Issue(fee.roomCode(), "ROOM", BillingPlan.CONTRACT_ENDED));
            }
        }
        issues.addAll(utility.issues());

        List<KindSummary> kinds = KINDS.stream().map(kind -> summary(kind, room, utility)).toList();
        LOG.debug("Xem truoc thu tien, period={}, issues={}", period, issues.size());
        List<BillingPlan.Line> lines = new ArrayList<>(room.lines());
        lines.addAll(utility.lines());
        return new Preview(period, occupiedRooms, roomsWithReadings, kinds, issues, lines, billing.residents());
    }

    /**
     * Tao ca ba loai; cho nao thieu du lieu thi bo qua, bo sung roi bam lai khong tao trung. roomCode null thi tao cho
     * moi phong.
     */
    @Transactional
    public Generated generate(String actor, String period, String roomCode) {
        int created = roomFees.apply(actor, period, ofRoom(roomFees.plan(period), roomCode))
                + utilities.apply(actor, period, ofRoom(utilities.plan(period), roomCode));
        LOG.info("Da tao khoan thu theo ky, period={}, room={}, created={}, actor={}", period, roomCode, created, actor);
        return new Generated(created);
    }

    private static BillingPlan ofRoom(BillingPlan plan, String roomCode) {
        if (roomCode == null) {
            return plan;
        }
        List<BillingPlan.Line> lines = plan.lines().stream()
                .filter(line -> roomCode.equals(line.detail().roomCode())).toList();
        return new BillingPlan(lines, plan.issues(), plan.alreadyInvoiced());
    }

    private static KindSummary summary(String kind, BillingPlan room, BillingPlan utility) {
        BillingPlan plan = "ROOM".equals(kind) ? room : utility;
        List<BillingPlan.Line> lines = plan.lines().stream().filter(line -> line.kind().equals(kind)).toList();
        int existing = (int) plan.alreadyInvoiced().stream().filter(kind::equals).count();
        return new KindSummary(kind, lines.size(), lines.stream().mapToLong(BillingPlan.Line::amount).sum(), existing);
    }
}
