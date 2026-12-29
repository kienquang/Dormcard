package dorm.p2;

import com.licel.jcardsim.base.SimulatorRuntime;
import com.licel.jcardsim.smartcardio.CardSimulator;
import dorm.DormApplet;
import dorm.card.ApduBuilder;
import dorm.card.CardGateway;
import dorm.card.CardGateway.AccessPolicy;
import dorm.card.CardGateway.TerminalRole;
import dorm.card.JCardSimTransport;
import dorm.issuer.CardCertificate;
import dorm.issuer.IssuerService;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.security.interfaces.RSAPublicKey;
import javacard.framework.AID;
import javax.smartcardio.CardException;
import javax.smartcardio.CommandAPDU;
import javax.smartcardio.ResponseAPDU;

/** Isolated card and issuer per test. All credentials and policies are set via APDUs. */
final class CardFixture {
    static final String ENDPOINT = "DormCard";
    static final long CASHIER_ID = 101, GATE_ID = 202;
    static final long NOW = 1_800_000_000L; // 15:00 UTC+7, 15 January 2027
    static final long EXPIRY = NOW + 2 * 86_400;
    static final AccessPolicy POLICY = new AccessPolicy(EXPIRY, 22 * 60, 5 * 60);

    final CardSimulator simulator;
    final CardGateway gateway;
    final IssuerService issuer;
    final CardCertificate cert;
    final byte[] cardId = "CT070361".getBytes(StandardCharsets.US_ASCII);
    final char[] pin = "123456".toCharArray();
    final byte[] cashierKey, gateKey;
    private final byte[] admin = new byte[16], master = new byte[16];

    CardFixture() throws Exception {
        this(new CardSimulator(new SimulatorRuntime()));
    }

    CardFixture(CardSimulator simulator) throws Exception {
        this.simulator = simulator;
        simulator.changeProtocol("T=1");
        byte[] aid = ApduBuilder.aid();
        simulator.installApplet(new AID(aid, (short) 0, (byte) aid.length),
                DormApplet.class, new byte[3], (short) 0, (byte) 3);
        gateway = new CardGateway(new JCardSimTransport(simulator));
        SecureRandom random = new SecureRandom();
        random.nextBytes(admin);
        random.nextBytes(master);
        issuer = IssuerService.generate(random);
        cashierKey = IssuerService.deriveTerminalKey(master, IssuerService.CASHIER, id(CASHIER_ID));
        gateKey = IssuerService.deriveTerminalKey(master, IssuerService.GATE, id(GATE_ID));
        cert = personalize(gateway);
    }

    /** Also supports a second, fake card with the same input data and its own signing key. */
    CardCertificate personalize(CardGateway target) throws Exception {
        RSAPublicKey key = target.withSession(ENDPOINT, s -> {
            s.personalize(cardId, pin, "12345678".toCharArray(), admin, master,
                    issuer.issuerPublicKey(), POLICY);
            return s.publicKey();
        });
        return issuer.issueCardCertificate(cardId, key);
    }

    private static byte[] id(long value) {
        return ByteBuffer.allocate(4).putInt((int) value).array();
    }

    void cashier(CardGateway.Session s) throws CardException {
        s.authenticateTerminal(TerminalRole.CASHIER, CASHIER_ID, cashierKey);
    }

    void gate(CardGateway.Session s) throws CardException {
        s.authenticateTerminal(TerminalRole.GATE, GATE_ID, gateKey);
    }

    byte[] token(long counter, long amount, int service, long time) throws GeneralSecurityException {
        return issuer.signTopUp(cardId, counter, amount, service, time, id(CASHIER_ID));
    }

    /** Lower-level test hook for exercising the contract with a raw APDU. */
    ResponseAPDU send(CommandAPDU command) {
        return simulator.transmitCommand(command);
    }
}
