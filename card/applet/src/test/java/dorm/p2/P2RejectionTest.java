package dorm.p2;

import static dorm.p2.CardFixture.*;
import static org.junit.jupiter.api.Assertions.*;

import dorm.card.ApduBuilder;
import dorm.card.CardCommandException;
import dorm.card.CardGateway.AccessRecord;
import dorm.card.CardGateway.Balance;
import dorm.card.CardGateway.Receipt;
import dorm.card.CardGateway.TerminalRole;
import dorm.card.StatusWords;
import dorm.issuer.CardCertificate;
import dorm.issuer.IssuerService;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.security.Signature;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/** Isolated acceptance checks with new simulator cards and test-only keys. */
class P2RejectionTest {
    private static final int AMOUNT = 50_000;
    private static final int SERVICE = 0;

    private enum Verdict { ACCEPTED, UNTRUSTED_ISSUER, WRONG_CARD, BAD_SIGNATURE, COUNTER_MISMATCH }

    // Independent test reader. The backend is responsible for durable ledger updates.
    private static Verdict check(CardFixture f, CardCertificate certificate, Receipt receipt,
                                 long lastCounter) throws GeneralSecurityException {
        if (!certificate.verify(f.issuer.issuerPublicKey())) return Verdict.UNTRUSTED_ISSUER;
        if (!Arrays.equals(f.cardId, certificate.cardId()) || !Arrays.equals(f.cardId, receipt.cardId())) {
            return Verdict.WRONG_CARD;
        }
        Signature verifier = Signature.getInstance("SHA256withRSA");
        verifier.initVerify(certificate.cardPublicKey());
        verifier.update(receipt.body());
        if (!verifier.verify(receipt.signature())) return Verdict.BAD_SIGNATURE;
        return receipt.counter() == lastCounter + 1 ? Verdict.ACCEPTED : Verdict.COUNTER_MISMATCH;
    }

    private static int rejected(int expected, Executable action) {
        CardCommandException failure = assertThrows(CardCommandException.class, action);
        assertEquals(expected, failure.statusWord());
        return failure.statusWord();
    }

    private static Receipt credit(CardFixture f, byte[] token) throws Exception {
        return f.gateway.withSession(ENDPOINT, session -> {
            f.cashier(session);
            return session.topUp(1, AMOUNT, SERVICE, NOW, token);
        });
    }

    @Test
    void staleReceiptAndRepeatedTopUpAreRejected() throws Exception {
        CardFixture f = new CardFixture();
        byte[] token = f.token(1, AMOUNT, SERVICE, NOW);
        Receipt receipt = credit(f, token);
        assertEquals(Verdict.ACCEPTED, check(f, f.cert, receipt, 0));
        Verdict replay = check(f, f.cert, receipt, receipt.counter());
        assertEquals(Verdict.COUNTER_MISMATCH, replay);
        int sw = rejected(StatusWords.CONDITIONS, () -> credit(f, token));
        Balance after = f.gateway.withSession(ENDPOINT, session -> {
            f.cashier(session);
            assertArrayEquals(receipt.signature(), session.lastReceipt().signature());
            return session.balance();
        });
        assertEquals(new Balance(AMOUNT, 1), after);
        System.out.printf("[P2] T1 replay: reader=%s; TOPUP SW=%04X; balance=%d, counter=%d%n",
                replay, sw, after.amount(), after.counter());
    }

    @Test
    void absentTokenAndTokenForAnotherAmountCannotCreditWallet() throws Exception {
        CardFixture f = new CardFixture();
        byte[] otherAmount = f.token(1, AMOUNT + 1, SERVICE, NOW);
        f.gateway.withSession(ENDPOINT, session -> {
            f.cashier(session);
            // No token was staged. A direct APDU here checks the applet's own status word.
            byte[] request = ByteBuffer.allocate(13).putInt(1).putInt(AMOUNT).put((byte) SERVICE)
                    .putInt((int) NOW).array();
            int missing = f.send(ApduBuilder.command(0x42, 0, 0, request, 30)).getSW();
            assertEquals(StatusWords.CONDITIONS, missing);
            assertEquals(new Balance(0, 0), session.balance());
            int invalid = rejected(StatusWords.NOT_AUTHORIZED,
                    () -> session.topUp(1, AMOUNT, SERVICE, NOW, otherAmount));
            Balance after = session.balance();
            assertEquals(new Balance(0, 0), after);
            System.out.printf("[P2] T2 TOPUP: no token SW=%04X, mismatched token SW=%04X; balance=%d, counter=%d%n",
                    missing, invalid, after.amount(), after.counter());
            return null;
        });
    }

    @Test
    void signatureCoversAmountAndBalanceIndependently() throws Exception {
        CardFixture f = new CardFixture();
        Receipt original = credit(f, f.token(1, AMOUNT, SERVICE, NOW));
        Verdict valid = check(f, f.cert, original, 0);
        assertEquals(Verdict.ACCEPTED, valid);
        byte[] changedAmount = original.body();
        ByteBuffer.wrap(changedAmount).putInt(13, AMOUNT + 1);
        byte[] changedBalance = original.body();
        ByteBuffer.wrap(changedBalance).putInt(26, AMOUNT + 1);
        Verdict amount = check(f, f.cert, new Receipt(changedAmount, original.signature()), 0);
        Verdict balance = check(f, f.cert, new Receipt(changedBalance, original.signature()), 0);
        assertEquals(Verdict.BAD_SIGNATURE, amount);
        assertEquals(Verdict.BAD_SIGNATURE, balance);
        System.out.printf("[P2] T3 signature: original=%s, amount=%s, balance=%s%n", valid, amount, balance);
    }

    @Test
    void untrustedCertificateAndWrongTerminalKeyAreRejected() throws Exception {
        CardFixture f = new CardFixture();
        Receipt original = credit(f, f.token(1, AMOUNT, SERVICE, NOW));
        assertEquals(Verdict.ACCEPTED, check(f, f.cert, original, 0));
        IssuerService otherIssuer = IssuerService.generate(new SecureRandom());
        CardCertificate foreign = otherIssuer.issueCardCertificate(f.cardId, f.cert.cardPublicKey());
        assertTrue(foreign.verify(otherIssuer.issuerPublicKey()));
        Verdict cert = check(f, foreign, original, 0);
        assertEquals(Verdict.UNTRUSTED_ISSUER, cert);
        // A certificate trusted by this issuer must still belong to the expected card.
        byte[] anotherId = f.cardId.clone();
        anotherId[anotherId.length - 1]++;
        CardCertificate otherCard = f.issuer.issueCardCertificate(anotherId, f.cert.cardPublicKey());
        Verdict mismatch = check(f, otherCard, original, 0);
        assertEquals(Verdict.WRONG_CARD, mismatch);
        f.gateway.withSession(ENDPOINT, session -> {
            f.cashier(session);
            Balance before = session.balance();
            int invalid = rejected(StatusWords.NOT_AUTHORIZED,
                    () -> session.authenticateTerminal(TerminalRole.CASHIER, CASHIER_ID, f.gateKey));
            int denied = rejected(StatusWords.NOT_AUTHORIZED, session::balance);
            f.cashier(session);
            assertEquals(before, session.balance());
            System.out.printf("[P2] T4 certificate=%s, ID=%s; terminal SW=%04X; BALANCE SW=%04X%n",
                    cert, mismatch, invalid, denied);
            return null;
        });
    }

    @Test
    void olderGateTimestampDoesNotChangeHistory() throws Exception {
        CardFixture f = new CardFixture();
        f.gateway.withSession(ENDPOINT, session -> {
            f.gate(session);
            session.enter(NOW);
            int sw = rejected(StatusWords.TIME_REGRESSION, () -> session.exit(NOW - 1));
            AccessRecord latest = session.accessLog(0).orElseThrow();
            assertEquals(new AccessRecord(NOW, 1, GATE_ID), latest);
            assertTrue(session.accessLog(1).isEmpty());
            System.out.printf("[P2] T5 denied EXIT t=%d SW=%04X; newest ENTER t=%d; records=1%n",
                    NOW - 1, sw, latest.unixSeconds());
            return null;
        });
    }
}
