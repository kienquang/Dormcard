package dorm.card;

import static org.junit.jupiter.api.Assertions.*;

import dorm.card.CardGateway.AccessPolicy;
import dorm.card.CardGateway.Balance;
import dorm.card.CardGateway.Receipt;
import dorm.card.CardGateway.TerminalRole;
import java.nio.ByteBuffer;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.util.ArrayList;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class GatewayTest {
    private static final String ENDPOINT = "test card";
    private static final byte[] CARD_ID = {1, 2, 3, 4, 5, 6, 7, 8};
    private static final byte[] TERMINAL_MASTER = {1, 3, 5, 7, 9, 11, 13, 15, 16, 14, 12, 10, 8, 6, 4, 2};
    private static final long TERMINAL_ID = 0x9234_5678L;

    @Test
    void paymentUsesFakeViaTheSameSessionApiAndKeepsReceiptAvailable() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair issuer = generator.generateKeyPair();
        CardGateway gateway = new CardGateway(new FakeCardTransport());
        byte[] terminalKey = terminalKey(TerminalRole.CASHIER);
        int service = 255;
        long timestamp = 0xFEDC_BA98L;
        byte[] token = topUpToken(issuer, 1, 0x8000_0000L, service, timestamp);

        byte[] paidSignature = gateway.withSession(ENDPOINT, session -> {
            session.personalize(CARD_ID, "123456".toCharArray(), "12345678".toCharArray(), new byte[16],
                    TERMINAL_MASTER, (RSAPublicKey) issuer.getPublic(), null);
            assertArrayEquals(CARD_ID, session.status().cardId());

            CardCommandException wrongPin = assertThrows(CardCommandException.class,
                    () -> session.verifyPin("999999".toCharArray()));
            assertEquals(2, StatusWords.pinTriesRemaining(wrongPin.statusWord()).orElseThrow());
            session.verifyPin("123456".toCharArray());
            assertEquals(new Balance(0, 0), session.balance());
            assertThrows(CardCommandException.class, () -> session.verifyPin("999999".toCharArray()));
            assertThrows(CardCommandException.class, session::balance);
            session.authenticateTerminal(TerminalRole.CASHIER, TERMINAL_ID, terminalKey);

            Receipt credited = session.topUp(1, 0x8000_0000L, service, timestamp, token);
            assertEquals(0x8000_0000L, credited.amount());
            assertEquals(0x8000_0000L, credited.remainingBalance());

            CardCommandException pinRequired = assertThrows(CardCommandException.class,
                    () -> session.pay(2, 5, service, timestamp));
            assertEquals(StatusWords.NOT_AUTHORIZED, pinRequired.statusWord());
            session.verifyPin("123456".toCharArray());
            CardCommandException noFunds = assertThrows(CardCommandException.class,
                    () -> session.pay(2, 0x8000_0001L, service, timestamp));
            assertEquals(StatusWords.NO_FUNDS, noFunds.statusWord());
            assertEquals(new Balance(0x8000_0000L, 1), session.balance());

            Receipt paid = session.pay(2, 5, service, timestamp);
            assertEquals(0x7FFF_FFFBL, paid.remainingBalance());
            assertEquals(2, paid.counter());
            assertEquals(timestamp, paid.unixSeconds());
            assertEquals(TERMINAL_ID, paid.terminalId());
            assertEquals(service, paid.service());
            verifyReceipt(session.publicKey(), paid);
            return paid.signature();
        });

        gateway.withSession(ENDPOINT, session -> {
            assertThrows(CardCommandException.class, session::lastReceipt);
            session.authenticateTerminal(TerminalRole.CASHIER, TERMINAL_ID, terminalKey);
            assertArrayEquals(paidSignature, session.lastReceipt().signature());
            return null;
        });
    }

    @Test
    void accessFakeProvidesSameStatusAndRecordShape() throws Exception {
        CardGateway gateway = new CardGateway(new FakeCardTransport());
        byte[] terminalKey = terminalKey(TerminalRole.GATE);
        gateway.withSession(ENDPOINT, session -> {
            session.personalize(CARD_ID, "123456".toCharArray(), "12345678".toCharArray(), new byte[16],
                    TERMINAL_MASTER, null, new AccessPolicy(86_400, 420, 421));
            session.authenticateTerminal(TerminalRole.GATE, TERMINAL_ID, terminalKey);
            assertTrue(session.accessLog(0).isEmpty());
            CardCommandException curfew = assertThrows(CardCommandException.class, () -> session.enter(0));
            assertEquals(StatusWords.CONDITIONS, curfew.statusWord());
            session.exit(0);
            session.enter(60);
            assertEquals(new CardGateway.AccessRecord(60, 1, TERMINAL_ID), session.accessLog(0).orElseThrow());
            assertEquals(new CardGateway.AccessRecord(0, 2, TERMINAL_ID), session.accessLog(1).orElseThrow());
            CardCommandException expiry = assertThrows(CardCommandException.class, () -> session.enter(86_400));
            assertEquals(StatusWords.CARD_EXPIRED, expiry.statusWord());
            return null;
        });
    }

    @Test
    void requestsAcrossGatewayInstancesShareOneCardLock() throws Exception {
        FakeCardTransport transport = new FakeCardTransport();
        CardGateway first = new CardGateway(transport);
        CardGateway second = new CardGateway(transport);
        CountDownLatch start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(4);
        try {
            var results = new ArrayList<Future<Integer>>();
            for (int i = 0; i < 8; i++) {
                CardGateway target = i % 2 == 0 ? first : second;
                Callable<Integer> work = () -> {
                    start.await();
                    return target.withSession(ENDPOINT, session -> session.status().state());
                };
                results.add(pool.submit(work));
            }
            start.countDown();
            for (Future<Integer> result : results) {
                assertEquals(0, result.get(5, TimeUnit.SECONDS));
            }
        } finally {
            pool.shutdownNow();
        }
    }

    private static byte[] terminalKey(TerminalRole role) throws Exception {
        byte[] id = ByteBuffer.allocate(4).putInt((int) TERMINAL_ID).array();
        return TerminalMac.derive(TERMINAL_MASTER, role.code(), id);
    }

    private static byte[] topUpToken(KeyPair issuer, long counter, long amount, int service, long timestamp)
            throws Exception {
        byte[] body = ByteBuffer.allocate(29).put(new byte[] {'D', 'C', 'T', '1'}).put(CARD_ID)
                .putInt((int) counter).putInt((int) amount).put((byte) service)
                .putInt((int) timestamp).putInt((int) TERMINAL_ID).array();
        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(issuer.getPrivate());
        signer.update(body);
        return signer.sign();
    }

    private static void verifyReceipt(RSAPublicKey key, Receipt receipt) throws javax.smartcardio.CardException {
        try {
            Signature verifier = Signature.getInstance("SHA256withRSA");
            verifier.initVerify(key);
            verifier.update(receipt.body());
            assertTrue(verifier.verify(receipt.signature()));
        } catch (java.security.GeneralSecurityException e) {
            throw new javax.smartcardio.CardException("Could not verify receipt in the test", e);
        }
    }
}
