package dorm.p2;

import dorm.card.CardCommandException;
import dorm.card.CardGateway;
import dorm.card.CardTransport;
import dorm.card.JCardSimTransport;
import dorm.card.StatusWords;
import java.security.Signature;
import java.util.concurrent.atomic.AtomicInteger;
import javax.smartcardio.CardException;
import javax.smartcardio.CommandAPDU;
import javax.smartcardio.ResponseAPDU;
import org.junit.jupiter.api.Test;

import static dorm.p2.CardFixture.ENDPOINT;
import static dorm.p2.CardFixture.NOW;
import static org.junit.jupiter.api.Assertions.*;

class WalletLimitsTest {
    private static final long MAX = 0xffff_ffffL;

    @Test
    void unsignedCarryBorrowOverflowAndInsufficientFunds() throws Exception {
        CardFixture f = new CardFixture();
        byte[] full = f.token(1, MAX, 1, NOW);
        byte[] extra = f.token(2, 1, 1, NOW + 1);
        byte[] carry = f.token(3, 1, 1, NOW + 3);
        f.gateway.withSession(ENDPOINT, s -> {
            f.cashier(s);
            s.verifyPin(f.pin);
            assertEquals(MAX, s.topUp(1, MAX, 1, NOW, full).remainingBalance());
            int overflow = assertThrows(CardCommandException.class,
                    () -> s.topUp(2, 1, 1, NOW + 1, extra)).statusWord();
            assertEquals(StatusWords.BAD_DATA, overflow);
            assertEquals(new CardGateway.Balance(MAX, 1), s.balance());
            assertEquals(1, s.lastReceipt().counter());
            assertEquals(0x00ff_ffffL, s.pay(2, 0xff00_0000L, 1, NOW + 2).remainingBalance());
            assertEquals(0x0100_0000L, s.topUp(3, 1, 1, NOW + 3, carry).remainingBalance());
            assertEquals(0x00ff_ffffL, s.pay(4, 1, 1, NOW + 4).remainingBalance());
            assertEquals(0, s.pay(5, 0x00ff_ffffL, 1, NOW + 5).remainingBalance());
            int empty = assertThrows(CardCommandException.class,
                    () -> s.pay(6, 1, 1, NOW + 6)).statusWord();
            assertEquals(StatusWords.NO_FUNDS, empty);
            assertEquals(new CardGateway.Balance(0, 5), s.balance());
            assertEquals(5, s.lastReceipt().counter());
            System.out.printf("[P2] Wallet: MAX+1 SW=%04X, empty PAY SW=%04X, balance=%d, counter=%d%n",
                    overflow, empty, s.balance().amount(), s.balance().counter());
            return null;
        });
    }

    @Test
    void lostResponseAfterCommitDoesNotCauseSecondTopUp() throws Exception {
        CardFixture f = new CardFixture();
        byte[] token = f.token(1, 50000, 3, NOW);
        JCardSimTransport delegate = new JCardSimTransport(f.simulator);
        AtomicInteger sends = new AtomicInteger();
        CardTransport dropResponse = new CardTransport() {
            @Override public Object sessionKey(String endpoint) {
                return delegate.sessionKey(endpoint);
            }
            @Override public Connection open(String endpoint) {
                Connection channel = delegate.open(endpoint);
                return new Connection() {
                    @Override public ResponseAPDU transmit(CommandAPDU c) throws CardException {
                        ResponseAPDU reply = channel.transmit(c);
                        // Lose the response only AFTER the applet accepted the command.
                        if (c.getINS() == 0x42 && sends.incrementAndGet() == 1) {
                            assertEquals(StatusWords.OK, reply.getSW());
                            throw new CardException("Lost TOPUP response");
                        }
                        return reply;
                    }
                    @Override public void close() throws CardException { channel.close(); }
                };
            }
        };
        CardException lost = assertThrows(CardException.class,
                () -> new CardGateway(dropResponse).withSession(ENDPOINT, s -> {
                    f.cashier(s);
                    return s.topUp(1, 50000, 3, NOW, token);
                }));
        assertEquals("Lost TOPUP response", lost.getMessage());
        var recovered = f.gateway.withSession(ENDPOINT, s -> {
            f.cashier(s);
            assertEquals(new CardGateway.Balance(50000, 1), s.balance());
            return s.lastReceipt();
        });
        assertEquals(1, sends.get());
        assertArrayEquals(f.cardId, recovered.cardId());
        assertEquals(CardFixture.CASHIER_ID, recovered.terminalId());
        assertEquals(50000, recovered.amount());
        assertEquals(50000, recovered.remainingBalance());
        assertEquals(1, recovered.counter());
        assertEquals(2, recovered.type());
        assertEquals(NOW, recovered.unixSeconds());
        assertEquals(3, recovered.service());
        Signature v = Signature.getInstance("SHA256withRSA");
        v.initVerify(f.cert.cardPublicKey());
        v.update(recovered.body());
        assertTrue(v.verify(recovered.signature()));
        System.out.printf("[P2] Lost response after commit: TOPUP sent=%d, balance=%d, counter=%d, signature OK%n",
                sends.get(), recovered.remainingBalance(), recovered.counter());
    }
}
