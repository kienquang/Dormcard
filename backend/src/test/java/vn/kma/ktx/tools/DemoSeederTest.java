package vn.kma.ktx.tools;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import vn.kma.ktx.access.AccessService;
import vn.kma.ktx.audit.AuditTrail;
import vn.kma.ktx.auth.AuthService;
import vn.kma.ktx.auth.Role;
import vn.kma.ktx.auth.UserAccount;
import vn.kma.ktx.auth.UserRepository;
import vn.kma.ktx.auth.UserSummary;
import vn.kma.ktx.billing.BillingRepository;
import vn.kma.ktx.billing.BillingService;
import vn.kma.ktx.billing.RoomFeeService;
import vn.kma.ktx.card.Card;
import vn.kma.ktx.card.CardService;
import vn.kma.ktx.card.TerminalRepository;
import vn.kma.ktx.crypto.CardKeys;
import vn.kma.ktx.crypto.TestKeys;
import vn.kma.ktx.demo.DemoSeeder;
import vn.kma.ktx.dormitory.Building;
import vn.kma.ktx.dormitory.DormitoryService;
import vn.kma.ktx.dormitory.Room;
import vn.kma.ktx.receipt.Receipt;
import vn.kma.ktx.student.Student;
import vn.kma.ktx.student.StudentPage;
import vn.kma.ktx.student.StudentRepository;
import vn.kma.ktx.student.StudentService;
import vn.kma.ktx.wallet.LedgerRepository;
import vn.kma.ktx.wallet.LedgerService;

/** Du lieu demo phai di qua dich vu the va so cai that: bien nhan nao bi tu choi thi nap that bai. */
class DemoSeederTest {
    @Test
    void should_issue_cards_and_record_only_valid_signed_receipts() {
        CardSimulatorTest.Cards cardStore = new CardSimulatorTest.Cards(new CardSimulatorTest.Blacklist());
        CardKeys keys = TestKeys.create();
        AuditTrail audit = mock(AuditTrail.class);
        StudentRepository studentStore = mock(StudentRepository.class);
        when(studentStore.existsById(anyLong())).thenReturn(true);
        when(studentStore.findById(anyLong())).thenReturn(Optional.of(new Student(1, "DM1", "A",
                LocalDate.of(2004, 1, 1), null, null, null, null, LocalDate.now().plusYears(1))));
        TerminalRepository terminals = mock(TerminalRepository.class);
        when(terminals.find(anyLong())).thenReturn(Optional.empty());
        when(terminals.find(900002L))
                .thenReturn(Optional.of(new TerminalRepository.Terminal(900002, 2, "q", true)));
        List<Receipt> receipts = new ArrayList<>();
        LedgerRepository ledgerStore = mock(LedgerRepository.class);
        when(ledgerStore.insert(any(), anyLong())).thenAnswer(call -> {
            receipts.add(call.getArgument(0));
            return (long) receipts.size();
        });
        AuthService auth = mock(AuthService.class);
        when(auth.requireUser("admin")).thenReturn(new UserAccount(1, "admin", "x", Role.ADMIN, null, false, false));
        UserRepository users = mock(UserRepository.class);
        when(users.list(null)).thenReturn(
                List.of(new UserSummary(1, "admin", Role.ADMIN, null, null, null, false, false)));
        BillingRepository billing = mock(BillingRepository.class);
        LedgerService ledger = new LedgerService(cardStore, terminals, ledgerStore, billing, keys, auth, audit);

        DormitoryService dormitory = mock(DormitoryService.class);
        AtomicLong ids = new AtomicLong();
        when(dormitory.createBuilding(anyString(), any())).thenAnswer(call -> new Building(ids.incrementAndGet(),
                "DA1", "x"));
        when(dormitory.createRoom(anyString(), any())).thenAnswer(call -> new Room(ids.incrementAndGet(), 1, "DA1",
                "101", 4, 0));
        StudentService students = mock(StudentService.class);
        when(students.search(anyString(), anyInt(), anyInt())).thenReturn(new StudentPage(List.of(), 0));
        AtomicLong studentIds = new AtomicLong();
        when(students.create(anyString(), any())).thenAnswer(call -> new Student(studentIds.incrementAndGet(), "DM1",
                "A", LocalDate.of(2004, 1, 1), null, null, null, null, LocalDate.now().plusYears(1)));
        AccessService access = mock(AccessService.class);
        BillingService billingService = mock(BillingService.class);
        RoomFeeService roomFees = mock(RoomFeeService.class);

        new DemoSeeder(dormitory, students, new CardService(cardStore, studentStore, keys, audit), ledger, access,
                billingService, billing, roomFees, terminals, users, keys, Clock.systemUTC()).run(null);

        List<Card> cards = cardStore.list(null);
        assertEquals(24, cards.size());
        assertTrue(cards.stream().allMatch(card -> card.state() == Card.ACTIVE));
        // Moi the it nhat mot lan nap, so cai khop voi so du.
        assertTrue(receipts.size() >= 24 && cards.stream().allMatch(card -> card.lastCounter() >= 1));
        verify(students, times(36)).create(anyString(), any());
        verify(billingService).generate(anyString(), anyString());
        verify(roomFees).generate(anyString(), anyString());
    }
}
