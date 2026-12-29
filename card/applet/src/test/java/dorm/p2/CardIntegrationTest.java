package dorm.p2;

import static dorm.p2.CardFixture.*;
import static org.junit.jupiter.api.Assertions.*;

import dorm.card.CardCommandException;
import dorm.card.CardGateway;
import dorm.card.CardGateway.AccessRecord;
import dorm.card.CardGateway.Balance;
import dorm.card.CardGateway.Receipt;
import dorm.card.FakeCardTransport;
import dorm.card.StatusWords;
import dorm.issuer.CardCertificate;
import java.security.Signature;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

class CardIntegrationTest {
    private static void expect(int sw, Executable command) {
        assertEquals(sw, assertThrows(CardCommandException.class, command).statusWord());
    }

    private static void verify(CardFixture f, CardCertificate cert, Receipt receipt) throws Exception {
        assertEquals(524, cert.encode().length);
        assertTrue(cert.verify(f.issuer.issuerPublicKey()));
        assertArrayEquals(f.cardId, cert.cardId());
        assertArrayEquals(cert.cardId(), receipt.cardId());
        assertEquals(2048, cert.cardPublicKey().getModulus().bitLength());
        assertEquals(30, receipt.body().length);
        assertEquals(256, receipt.signature().length);
        Signature rsa = Signature.getInstance("SHA256withRSA");
        rsa.initVerify(cert.cardPublicKey());
        rsa.update(receipt.body());
        assertTrue(rsa.verify(receipt.signature()));
    }

    private static Receipt[] money(CardFixture f, CardGateway gateway, CardCertificate cert) throws Exception {
        byte[] token = f.token(1, 100_000, 1, NOW);
        Receipt[] receipts = gateway.withSession(ENDPOINT, s -> {
            assertArrayEquals(f.cardId, s.status().cardId());
            f.cashier(s);
            assertEquals(new Balance(0, 0), s.balance());
            Receipt topup = s.topUp(1, 100_000, 1, NOW, token);
            assertEquals(2, topup.type());
            assertEquals(1, topup.counter());
            assertEquals(100_000, topup.amount());
            assertEquals(1, topup.service());
            assertEquals(NOW, topup.unixSeconds());
            assertEquals(100_000, topup.remainingBalance());
            assertEquals(CASHIER_ID, topup.terminalId());
            expect(StatusWords.NOT_AUTHORIZED, () -> s.pay(2, 35_000, 2, NOW + 1));
            s.verifyPin(f.pin);
            Receipt pay = s.pay(2, 35_000, 2, NOW + 1);
            assertEquals(1, pay.type());
            assertEquals(2, pay.counter());
            assertEquals(35_000, pay.amount());
            assertEquals(2, pay.service());
            assertEquals(NOW + 1, pay.unixSeconds());
            assertEquals(65_000, pay.remainingBalance());
            assertEquals(CASHIER_ID, pay.terminalId());
            return new Receipt[] {topup, pay};
        });
        verify(f, cert, receipts[0]);
        verify(f, cert, receipts[1]);
        gateway.withSession(ENDPOINT, s -> {
            expect(StatusWords.NOT_AUTHORIZED, s::balance);
            f.cashier(s);
            expect(StatusWords.NOT_AUTHORIZED, () -> s.pay(3, 1, 2, NOW + 2));
            assertEquals(new Balance(65_000, 2), s.balance());
            assertArrayEquals(receipts[1].body(), s.lastReceipt().body());
            assertArrayEquals(receipts[1].signature(), s.lastReceipt().signature());
            assertEquals(cert.cardPublicKey(), s.publicKey());
            return null;
        });
        return receipts;
    }

    @Test
    void signedReceiptsAndWalletMatchAcrossTransports() throws Exception {
        CardFixture f = new CardFixture();
        Receipt[] real = money(f, f.gateway, f.cert);
        CardGateway fake = new CardGateway(new FakeCardTransport());
        Receipt[] control = money(f, fake, f.personalize(fake));
        // The two independent card keys produce different signatures over the same bodies.
        for (int i = 0; i < real.length; i++) assertArrayEquals(real[i].body(), control[i].body());
        System.out.printf("[P2] TOPUP +%d -> %d (#%d) | PAY -%d -> %d (#%d)%n",
                real[0].amount(), real[0].remainingBalance(), real[0].counter(),
                real[1].amount(), real[1].remainingBalance(), real[1].counter());
        System.out.printf("[P2] DCC1 verified | RSA-%d | receipt=%d B + signature=%d B | Fake = jCardSim bodies%n",
                f.cert.cardPublicKey().getModulus().bitLength(), real[1].body().length, real[1].signature().length);
    }

    @Test
    void gateHonorsCurfewAtBothEndsAndRejectsExpiredCards() throws Exception {
        CardFixture f = new CardFixture();
        long start = NOW + 7 * 3600; // 22:00 UTC+7
        long end = start + 7 * 3600; // 05:00 the following day
        f.gateway.withSession(ENDPOINT, s -> {
            f.cashier(s);
            expect(StatusWords.NOT_AUTHORIZED, () -> s.enter(NOW));
            f.gate(s);
            expect(StatusWords.NOT_AUTHORIZED, s::balance);
            assertTrue(s.accessLog(0).isEmpty());
            s.enter(start - 1);
            expect(StatusWords.CONDITIONS, () -> s.enter(start));
            s.exit(start);
            expect(StatusWords.CONDITIONS, () -> s.enter(end - 1));
            s.enter(end);
            expect(StatusWords.CARD_EXPIRED, () -> s.enter(EXPIRY));
            expect(StatusWords.CARD_EXPIRED, () -> s.exit(EXPIRY));
            assertEquals(new AccessRecord(end, 1, GATE_ID), s.accessLog(0).orElseThrow());
            assertEquals(new AccessRecord(start, 2, GATE_ID), s.accessLog(1).orElseThrow());
            assertEquals(new AccessRecord(start - 1, 1, GATE_ID), s.accessLog(2).orElseThrow());
            assertTrue(s.accessLog(3).isEmpty());
            return null;
        });
        System.out.println("[P2] GATE UTC+7 | ENTER 21:59:59 OK, 22:00 6985, 05:00 OK | EXIT 22:00 OK | expiry 6984");
    }

    private static AccessRecord[] log(CardFixture f, CardGateway gateway) throws Exception {
        gateway.withSession(ENDPOINT, s -> {
            f.gate(s);
            for (int i = 0; i < 23; i++) {
                if (i % 2 == 0) s.enter(NOW + i);
                else s.exit(NOW + i);
            }
            return null;
        });
        return gateway.withSession(ENDPOINT, s -> {
            f.gate(s);
            AccessRecord[] records = new AccessRecord[20];
            for (int i = 0; i < records.length; i++) {
                records[i] = s.accessLog(i).orElseThrow();
                assertEquals(new AccessRecord(NOW + 22 - i, i % 2 + 1, GATE_ID), records[i]);
            }
            return records;
        });
    }

    @Test
    void ringRetainsTwentyLatestEventsAcrossSessionsOnBothTransports() throws Exception {
        CardFixture f = new CardFixture();
        AccessRecord[] records = log(f, f.gateway);
        CardGateway fake = new CardGateway(new FakeCardTransport());
        f.personalize(fake);
        assertArrayEquals(records, log(f, fake));
        System.out.printf("[P2] AccessLog | 23 events, %d retained after reset | newest=%d oldest=%d | Fake = jCardSim%n",
                records.length, records[0].unixSeconds(), records[19].unixSeconds());
    }
}
