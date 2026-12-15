package vn.kma.ktx.wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.security.interfaces.RSAPublicKey;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import vn.kma.ktx.audit.AuditTrail;
import vn.kma.ktx.auth.AuthService;
import vn.kma.ktx.auth.Role;
import vn.kma.ktx.auth.UserAccount;
import vn.kma.ktx.billing.BillingRepository;
import vn.kma.ktx.card.Card;
import vn.kma.ktx.card.CardRepository;
import vn.kma.ktx.card.TerminalRepository;
import vn.kma.ktx.crypto.CardKeys;
import vn.kma.ktx.crypto.TestKeys;
import vn.kma.ktx.gateway.SimulatedCard;
import vn.kma.ktx.receipt.Receipt;
import vn.kma.ktx.receipt.ReceiptType;
import vn.kma.ktx.web.ApiException;
import vn.kma.ktx.web.Hex;

/** Chay tron luong voi the gia: backend cap token, the nap va ky, backend ghi so. */
class LedgerServiceTest {
    private static final String CARD_ID = "0000000000000001";
    private static final byte[] ID = Hex.bytes(CARD_ID);
    private static final long TERMINAL = 7;

    private final CardRepository cards = mock(CardRepository.class);
    private final TerminalRepository terminals = mock(TerminalRepository.class);
    private final LedgerRepository ledger = mock(LedgerRepository.class);
    private final BillingRepository billing = mock(BillingRepository.class);
    private final AuthService auth = mock(AuthService.class);
    private final CardKeys keys = TestKeys.create();
    private final SimulatedCard card = new SimulatedCard(ID, "123456", (RSAPublicKey) keys.issuerPublicKey(),
            keys.adminCardKey(ID), keys.terminalMasterKey());
    private final LedgerService service = new LedgerService(cards, terminals, ledger, billing, keys, auth,
            mock(AuditTrail.class));

    @BeforeEach
    void setUp() {
        stored(0, 0);
        when(terminals.find(TERMINAL)).thenReturn(Optional.of(new TerminalRepository.Terminal(TERMINAL, 2, "q", true)));
        when(auth.requireUser("cashier"))
                .thenReturn(new UserAccount(3, "cashier", "x", Role.CASHIER, null, false, false));
        when(ledger.insert(any(), anyLong())).thenReturn(11L);
    }

    private void stored(long balance, long counter) {
        Card row = new Card(CARD_ID, 1, "SV1", "A", Card.ACTIVE, balance, counter, 0, null, null, null, false, false,
                card.publicKeyModulus(), card.publicKeyExponent(), LocalDate.of(2027, 6, 30));
        when(cards.findForUpdate(any())).thenReturn(Optional.of(row));
    }

    private Receipt topup(long amount) {
        LedgerService.TopupToken token = service.topupToken("cashier", ID, amount, TERMINAL);
        return card.topup(amount, token.timestamp(), Hex.bytes(token.token()), TERMINAL, terminalKey());
    }

    private Receipt pay(int serviceCode, long amount, long timestamp) {
        return card.pay(serviceCode, amount, timestamp, TERMINAL, terminalKey());
    }

    private byte[] terminalKey() {
        return keys.terminalKey(TERMINAL, TerminalRepository.CASHIER);
    }

    private String codeOf(Runnable action) {
        return assertThrows(ApiException.class, action::run).code();
    }

    @Test
    void should_record_a_receipt_signed_by_the_card() {
        Receipt receipt = topup(100_000);

        assertEquals(11, service.submit("cashier", receipt, null).id());
        verify(cards).updateLedger(receipt.cardId(), 100_000, 1, receipt.timestamp());
    }

    @Test
    void should_alert_and_not_record_a_replayed_receipt() {
        Receipt receipt = topup(100_000);
        stored(100_000, 1);

        assertEquals("COUNTER_REPLAY", codeOf(() -> service.submit("cashier", receipt, null)));
        verify(ledger).addAlert(any(), eq("REPLAY"), any());
        verify(ledger, never()).insert(any(), anyLong());
    }

    @Test
    void should_flag_card_when_a_receipt_is_missing() {
        topup(100_000);
        Receipt second = pay(3, 5_000, 1001);

        assertEquals("COUNTER_MISSING", codeOf(() -> service.submit("cashier", second, null)));
        verify(cards).markNeedsReconciliation(any());
    }

    @Test
    void should_reject_a_tampered_amount() {
        Receipt receipt = topup(100_000);
        Receipt tampered = new Receipt(ReceiptType.TOPUP, ID, 1, 900_000, 0, receipt.timestamp(), TERMINAL, 900_000,
                receipt.signature());

        assertEquals("BAD_SIGNATURE", codeOf(() -> service.submit("cashier", tampered, null)));
    }

    @Test
    void should_refuse_a_token_above_the_balance_limit() {
        stored(49_999_000, 0);

        assertEquals("BALANCE_LIMIT", codeOf(() -> service.topupToken("cashier", ID, 2_000, TERMINAL)));
    }

    @Test
    void should_not_consume_the_receipt_when_the_invoice_does_not_match() {
        topup(100_000);
        stored(100_000, 1);
        Receipt receipt = pay(1, 5_000, 1001);
        when(billing.findForUpdate(4)).thenReturn(Optional.of(
                new BillingRepository.Invoice(4, 1, "SV1", "A", "ELECTRIC", "2026-11", 6_000, null, false)));

        assertEquals("INVOICE_MISMATCH", codeOf(() -> service.submit("cashier", receipt, 4L)));
        verify(ledger, never()).insert(any(), anyLong());
    }

    @Test
    void should_refuse_a_token_for_a_terminal_that_is_not_a_cashier() {
        when(terminals.find(8)).thenReturn(Optional.of(new TerminalRepository.Terminal(8, 1, "cong", true)));

        assertEquals("TERMINAL_NOT_ALLOWED", codeOf(() -> service.topupToken("cashier", ID, 1_000, 8)));
    }

    @Test
    void should_bind_the_token_to_the_terminal_so_another_cashier_cannot_use_it() {
        LedgerService.TopupToken token = service.topupToken("cashier", ID, 1_000, TERMINAL);

        vn.kma.ktx.gateway.CardException error = assertThrows(vn.kma.ktx.gateway.CardException.class,
                () -> card.topup(1_000, token.timestamp(), Hex.bytes(token.token()), 9, keys.terminalKey(9, 2)));
        assertEquals(0x6982, error.statusWord());
    }
}
