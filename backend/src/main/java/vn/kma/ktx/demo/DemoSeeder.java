package vn.kma.ktx.demo;

import java.security.SecureRandom;
import java.security.interfaces.RSAPublicKey;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import vn.kma.ktx.access.AccessRepository;
import vn.kma.ktx.access.AccessService;
import vn.kma.ktx.auth.Role;
import vn.kma.ktx.auth.UserRepository;
import vn.kma.ktx.billing.BillingRepository;
import vn.kma.ktx.billing.BillingService;
import vn.kma.ktx.billing.RoomFeeService;
import vn.kma.ktx.card.Card;
import vn.kma.ktx.card.CardService;
import vn.kma.ktx.card.TerminalRepository;
import vn.kma.ktx.crypto.CardKeys;
import vn.kma.ktx.dormitory.Building;
import vn.kma.ktx.dormitory.BuildingInput;
import vn.kma.ktx.dormitory.DormitoryService;
import vn.kma.ktx.dormitory.Room;
import vn.kma.ktx.dormitory.RoomInput;
import vn.kma.ktx.gateway.SimulatedCard;
import vn.kma.ktx.student.StudentInput;
import vn.kma.ktx.student.StudentService;
import vn.kma.ktx.wallet.LedgerService;
import vn.kma.ktx.web.Hex;

/**
 * Nap du lieu demo MOT LAN khi ktx.demo.seed=true: toa, phong, sinh vien, the gia, giao dich va ra vao 7 ngay, dien
 * nuoc, tien phong. Di qua cac dich vu that nen du lieu nhat quan voi so cai. Du lieu khong xoa duoc qua web: nen dung
 * database rieng. Sinh vien demo co ma bat dau bang DM va ten gia.
 */
@Component
@Order(100)
@ConditionalOnProperty(name = "ktx.demo.seed", havingValue = "true")
public class DemoSeeder implements ApplicationRunner {
    private static final Logger LOG = LoggerFactory.getLogger(DemoSeeder.class);
    private static final String PIN = "123456";
    private static final long GATE_ID = 900001;
    private static final long CASHIER_ID = 900002;
    private static final int STUDENTS = 36;
    private static final int CARDS = 24;
    private static final int DAYS = 7;
    private static final List<String> FAMILY = List.of("Nguyễn", "Trần", "Lê", "Phạm", "Hoàng", "Vũ", "Đặng", "Bùi");
    private static final List<String> MIDDLE = List.of("Văn", "Thị", "Đức", "Minh", "Thu", "Gia");
    private static final List<String> GIVEN = List.of("An", "Bình", "Chi", "Dũng", "Giang", "Hà", "Khang", "Lan",
            "Mai", "Nam", "Phúc", "Quân", "Sơn", "Trang", "Uyên", "Vy");

    private record DemoCard(byte[] id, SimulatedCard card) {
    }

    private final DormitoryService dormitory;
    private final StudentService students;
    private final CardService cards;
    private final LedgerService ledger;
    private final AccessService access;
    private final BillingService billingService;
    private final BillingRepository billing;
    private final RoomFeeService roomFees;
    private final TerminalRepository terminals;
    private final UserRepository users;
    private final CardKeys keys;
    private final Clock clock;
    /** Hat co dinh: moi lan nap ra cung mot bo du lieu. */
    private final Random random = new Random(20261201L);

    public DemoSeeder(DormitoryService dormitory, StudentService students, CardService cards, LedgerService ledger,
            AccessService access, BillingService billingService, BillingRepository billing, RoomFeeService roomFees,
            TerminalRepository terminals, UserRepository users, CardKeys keys, Clock clock) {
        this.dormitory = dormitory;
        this.students = students;
        this.cards = cards;
        this.ledger = ledger;
        this.access = access;
        this.billingService = billingService;
        this.billing = billing;
        this.roomFees = roomFees;
        this.terminals = terminals;
        this.users = users;
        this.keys = keys;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (students.search("DM", 0, 1).total() > 0) {
            LOG.info("Da co du lieu demo, bo qua");
            return;
        }
        String actor = users.list(null).stream().filter(user -> user.role() == Role.ADMIN && !user.disabled())
                .map(user -> user.username()).findFirst().orElse(null);
        if (actor == null) {
            LOG.warn("Chua co quan tri vien, khong nap du lieu demo");
            return;
        }
        // Dung som neu chua cau hinh khoa, truoc khi tao du lieu do dang.
        keys.issuerPublicKey();
        List<Room> rooms = createRooms(actor);
        List<Long> studentIds = createStudents(actor, rooms);
        ensureTerminal(GATE_ID, TerminalRepository.GATE, "Cổng demo");
        ensureTerminal(CASHIER_ID, TerminalRepository.CASHIER, "Quầy demo");
        List<DemoCard> issued = new ArrayList<>();
        for (int i = 0; i < CARDS; i++) {
            issued.add(issue(actor, studentIds.get(i)));
        }
        simulateWeek(actor, issued);
        createBills(actor, rooms);
        LOG.info("Da nap du lieu demo: {} phong, {} sinh vien, {} the", rooms.size(), studentIds.size(),
                issued.size());
    }

    private List<Room> createRooms(String actor) {
        List<Room> rooms = new ArrayList<>();
        for (String code : List.of("DA1", "DA2", "DB1")) {
            Building building = dormitory.createBuilding(actor, new BuildingInput(code, "Tòa demo " + code));
            for (int number = 101; number <= 104; number++) {
                rooms.add(dormitory.createRoom(actor, new RoomInput(building.id(), String.valueOf(number), 4)));
            }
        }
        for (Room room : rooms) {
            roomFees.setFee(actor, room.id(), "DB1".equals(room.buildingCode()) ? 450_000 : 300_000);
        }
        return rooms;
    }

    private List<Long> createStudents(String actor, List<Room> rooms) {
        List<Long> ids = new ArrayList<>();
        LocalDate today = today();
        for (int i = 0; i < STUDENTS; i++) {
            String name = pick(FAMILY) + " " + pick(MIDDLE) + " " + pick(GIVEN);
            LocalDate birth = LocalDate.of(2003 + random.nextInt(4), 1 + random.nextInt(12), 1 + random.nextInt(28));
            LocalDate end = today.plusMonths(2 + random.nextInt(10));
            ids.add(students.create(actor, new StudentInput("DM" + String.format("%04d", i + 1), name, birth,
                    "CT" + (5 + random.nextInt(4)) + (random.nextBoolean() ? "A" : "B"),
                    rooms.get(i % rooms.size()).id(), end)).id());
        }
        return ids;
    }

    private DemoCard issue(String actor, long studentId) {
        byte[] id = new byte[8];
        new SecureRandom().nextBytes(id);
        CardService.IssuanceKeys issued = cards.startIssuance(actor, studentId, id);
        SimulatedCard card = new SimulatedCard(id, PIN,
                (RSAPublicKey) CardKeys.publicKey(Hex.bytes(issued.issuerModulus()), Hex.bytes(issued.issuerExponent())),
                Hex.bytes(issued.adminCardKey()), Hex.bytes(issued.terminalMasterKey()));
        cards.signCertificate(actor, id, card.publicKeyModulus(), card.publicKeyExponent());
        cards.setState(actor, id, Card.ACTIVE, "Dữ liệu demo");
        return new DemoCard(id, card);
    }

    /** Moi the: nap o ngay dau, vai lan thanh toan va vao ra trong bay ngay; thoi diem tang dan theo tung the. */
    private void simulateWeek(String actor, List<DemoCard> issued) {
        long now = clock.instant().getEpochSecond();
        int sequence = 0;
        for (int day = DAYS - 1; day >= 0; day--) {
            LocalDate date = today().minusDays(day);
            long midnight = date.atStartOfDay(AccessService.LOCAL_ZONE).toEpochSecond();
            for (DemoCard demo : issued) {
                if (day == DAYS - 1 || random.nextInt(10) == 0) {
                    topup(actor, demo, 50_000L * (2 + random.nextInt(5)), Math.min(midnight + 8 * 3600, now));
                }
                if (random.nextInt(3) == 0) {
                    pay(actor, demo, 3 + random.nextInt(2), 5_000L + 1_000L * random.nextInt(25),
                            Math.min(midnight + 12 * 3600 + random.nextInt(3600), now));
                }
                if (random.nextInt(2) == 0) {
                    boolean late = random.nextInt(12) == 0;
                    long time = Math.min(midnight + (late ? 23 * 3600 + 1800 : 17 * 3600 + random.nextInt(7200)), now);
                    access.record(actor, new AccessRepository.Event(Hex.of(demo.id()), 1, late ? 1 : 0, ++sequence,
                            time, GATE_ID));
                }
            }
        }
    }

    private void createBills(String actor, List<Room> rooms) {
        String period = YearMonth.from(today()).toString();
        String previous = YearMonth.from(today()).minusMonths(1).toString();
        for (String kind : List.of("ELECTRIC", "WATER")) {
            if (!billing.tariffExists(kind, previous)) {
                billingService.addTariff(actor,
                        new BillingRepository.Tariff(kind, "ELECTRIC".equals(kind) ? 3_000 : 12_000, previous));
            }
            for (Room room : rooms) {
                long start = 100 + random.nextInt(400);
                billingService.addReading(actor, room.id(), kind, previous, start);
                billingService.addReading(actor, room.id(), kind, period,
                        start + ("ELECTRIC".equals(kind) ? 40 + random.nextInt(60) : 4 + random.nextInt(8)));
            }
        }
        billingService.generate(actor, period);
        roomFees.generate(actor, period);
    }

    private void topup(String actor, DemoCard demo, long amount, long time) {
        LedgerService.TopupToken token = ledger.topupToken(actor, demo.id(), amount, CASHIER_ID, time);
        ledger.submit(actor, demo.card().topup(amount, time, Hex.bytes(token.token()), CASHIER_ID, cashierKey()), null);
    }

    private void pay(String actor, DemoCard demo, int serviceCode, long amount, long time) {
        if (demo.card().balance() < amount) {
            return;
        }
        ledger.submit(actor, demo.card().pay(serviceCode, amount, time, CASHIER_ID, cashierKey()), null);
    }

    private byte[] cashierKey() {
        return keys.terminalKey(CASHIER_ID, TerminalRepository.CASHIER);
    }

    private void ensureTerminal(long id, int type, String name) {
        if (terminals.find(id).isEmpty()) {
            terminals.insert(new TerminalRepository.Terminal(id, type, name, true));
        }
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(AccessService.LOCAL_ZONE));
    }

    private String pick(List<String> values) {
        return values.get(random.nextInt(values.size()));
    }
}
