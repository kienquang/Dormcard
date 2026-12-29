package dorm.p2;

import static dorm.p2.CardFixture.ENDPOINT;
import static dorm.p2.CardFixture.NOW;
import static org.junit.jupiter.api.Assertions.*;

import com.licel.jcardsim.base.SimulatorRuntime;
import com.licel.jcardsim.smartcardio.CardSimulator;
import dorm.card.CardCommandException;
import dorm.card.CardGateway;
import dorm.card.CardGateway.Balance;
import dorm.card.CardGateway.Receipt;
import dorm.card.CardTransport;
import dorm.card.JCardSimTransport;
import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.security.Signature;
import javax.smartcardio.CardException;
import javax.smartcardio.CommandAPDU;
import javax.smartcardio.ResponseAPDU;
import javacard.framework.ISOException;
import org.junit.jupiter.api.Test;

class P2AtomicTest {
    private static final int INTERRUPTED = 0x6400; // Test signal, not a real reader response.

    @Test
    void interruptionInsideTransactionKeepsPriorReceiptAndWallet() throws Exception {
        TearRuntime runtime = new TearRuntime();
        var f = new CardFixture(new CardSimulator(runtime));
        Receipt original = credit(f);

        // A single failing PAY occurs after the new slot was staged and before commit.
        f.gateway.withSession(ENDPOINT, s -> {
            f.cashier(s);
            s.verifyPin(f.pin);
            runtime.armed = true;
            CardCommandException interrupted = assertThrows(CardCommandException.class,
                    () -> s.pay(2, 25_000, 2, NOW + 1));
            assertEquals(INTERRUPTED, interrupted.statusWord());
            return null;
        });
        assertEquals(1, runtime.aborts);
        assertEquals(0, runtime.getTransactionDepth());
        assertEquals(new Balance(100_000, 1), runtime.before);
        assertEquals(new Balance(75_000, 2), runtime.atCommit);
        assertNotEquals(runtime.previousSlot, runtime.pendingSlot);

        // JCardSimTransport closes the previous connection with reset(). Reauthenticate.
        f.gateway.withSession(ENDPOINT, s -> {
            f.cashier(s);
            Balance recovered = s.balance();
            Receipt receipt = s.lastReceipt();
            assertEquals(runtime.before, recovered);
            assertArrayEquals(original.body(), receipt.body());
            assertArrayEquals(original.signature(), receipt.signature());
            System.out.printf("[P2] PRE-COMMIT | test journal | aborts=%d depth=%d%n",
                    runtime.aborts, runtime.getTransactionDepth());
            System.out.printf("[P2] PAY | before=%d/%d pending=%d/%d recovered=%d/%d receipt=unchanged%n",
                    runtime.before.amount(), runtime.before.counter(),
                    runtime.atCommit.amount(), runtime.atCommit.counter(),
                    recovered.amount(), recovered.counter());
            return null;
        });
    }

    @Test
    void committedPaymentSurvivesLostReplyWithoutResending() throws Exception {
        var f = new CardFixture();
        credit(f);
        var delegate = new JCardSimTransport(f.simulator);
        int[] calls = {0};
        var gateway = new CardGateway(new CardTransport() {
            @Override public Object sessionKey(String endpoint) {
                return delegate.sessionKey(endpoint);
            }

            @Override public Connection open(String endpoint) {
                var link = delegate.open(endpoint);
                return new Connection() {
                    @Override public ResponseAPDU transmit(CommandAPDU cmd) throws CardException {
                        ResponseAPDU result = link.transmit(cmd);
                        if (cmd.getINS() == 0x41) {
                            calls[0]++;
                            assertEquals(0x9000, result.getSW());
                            throw new CardException("Simulated lost PAY reply");
                        }
                        return result;
                    }

                    @Override public void close() throws CardException {
                        link.close();
                    }
                };
            }
        });
        CardException lost = assertThrows(CardException.class, () -> gateway.withSession(ENDPOINT, s -> {
            f.cashier(s);
            s.verifyPin(f.pin);
            return s.pay(2, 25_000, 2, NOW + 1);
        }));
        assertEquals("Simulated lost PAY reply", lost.getMessage());
        assertEquals(1, calls[0]);
        Receipt receipt = f.gateway.withSession(ENDPOINT, s -> {
            f.cashier(s);
            assertEquals(new Balance(75_000, 2), s.balance());
            return s.lastReceipt();
        });
        assertEquals(2, receipt.counter());
        assertEquals(75_000, receipt.remainingBalance());
        assertEquals(25_000, receipt.amount());
        assertEquals(1, receipt.type());
        Signature verify = Signature.getInstance("SHA256withRSA");
        verify.initVerify(f.gateway.withSession(ENDPOINT, CardGateway.Session::publicKey));
        verify.update(receipt.body());
        assertTrue(verify.verify(receipt.signature()));
        System.out.printf("[P2] POST-COMMIT | reply lost | PAY calls=%d recovered=%d/%d signature=OK%n",
                calls[0], receipt.remainingBalance(), receipt.counter());
    }

    private static Receipt credit(CardFixture f) throws Exception {
        byte[] token = f.token(1, 100_000, 1, NOW);
        return f.gateway.withSession(ENDPOINT, s -> {
            f.cashier(s);
            return s.topUp(1, 100_000, 1, NOW, token);
        });
    }

    /**
     * In jCardSim 3.0.6.0 abortTransaction() only clears transactionDepth. Model
     * the JCRE journal for exactly the three persistent values published by
     * CardTransactions. Neither receipt slot is restored by this test runtime.
     * This checks the transaction boundary and abort path, not physical tearing.
     */
    private static final class TearRuntime extends SimulatorRuntime {
        boolean armed;
        int aborts;
        Balance before, atCommit;
        byte previousSlot, pendingSlot;
        Object transactions;
        Field slot;
        byte[] balance, counter, savedBalance, savedCounter;

        @Override public void beginTransaction() {
            super.beginTransaction();
            if (!armed) return;
            try {
                transactions = field(getApplet(getAID()), "transactions").get(getApplet(getAID()));
                slot = field(transactions, "currentReceipt");
                Object wallet = field(transactions, "wallet").get(transactions);
                balance = (byte[]) field(wallet, "balance").get(wallet);
                counter = (byte[]) field(wallet, "counter").get(wallet);
                savedBalance = balance.clone();
                savedCounter = counter.clone();
                previousSlot = slot.getByte(transactions);
                before = snapshot();
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }

        @Override public void commitTransaction() {
            if (armed) {
                assertEquals(1, getTransactionDepth());
                atCommit = snapshot();
                try {
                    pendingSlot = slot.getByte(transactions);
                } catch (IllegalAccessException e) {
                    throw new AssertionError(e);
                }
                ISOException.throwIt((short) INTERRUPTED);
            }
            super.commitTransaction();
        }

        @Override public void abortTransaction() {
            super.abortTransaction();
            if (!armed) return;
            armed = false;
            aborts++;
            System.arraycopy(savedBalance, 0, balance, 0, savedBalance.length);
            System.arraycopy(savedCounter, 0, counter, 0, savedCounter.length);
            try {
                slot.setByte(transactions, previousSlot);
            } catch (IllegalAccessException e) {
                throw new AssertionError(e);
            }
        }

        private Balance snapshot() {
            return new Balance(Integer.toUnsignedLong(ByteBuffer.wrap(balance).getInt()),
                    Integer.toUnsignedLong(ByteBuffer.wrap(counter).getInt()));
        }

        private static Field field(Object target, String name) throws NoSuchFieldException {
            Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field;
        }
    }
}
