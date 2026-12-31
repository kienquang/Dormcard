package vn.kma.ktx.gateway;

import com.licel.jcardsim.smartcardio.CardSimulator;
import com.licel.jcardsim.utils.AIDUtil;
import dorm.DormApplet;
import dorm.card.CardCommandException;
import dorm.card.CardGateway;
import dorm.card.CardGateway.AccessPolicy;
import dorm.card.CardGateway.TerminalRole;
import dorm.card.CardTransport;
import dorm.card.JCardSimTransport;
import dorm.card.StatusWords;
import java.nio.charset.StandardCharsets;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Arrays;
import javax.smartcardio.CardException;
import vn.kma.ktx.receipt.Receipt;

/**
 * The chay applet DormCard that (da them lenh cua P2), di qua Card Gateway cua P2: PIN, doi PIN, PUK, ho so luu tren
 * the, xac thuc thiet bi, nap, tra, bien nhan ky RSA-2048. Man the lam viec voi the trong dau doc PC/SC; du lieu demo
 * va cong cu dong lenh dung chip jCardSim trong bo nho. Loi the nem {@link vn.kma.ktx.gateway.CardException} kem ma SW.
 */
public final class SimulatedCard {
    /** Ma truong ho so trong applet: 1 ma SV, 2 ho ten, 3 ngay sinh, 4 lop, 5 phong, 6 het hop dong (ngay ddMMyyyy). */
    public record Profile(String studentCode, String fullName, String dateOfBirth, String className, String room,
            String contractEnd) {
    }

    /** So lan nhap sai con lai; pinTries = 0 la PIN bi khoa (mo bang PUK). */
    public record Status(int pinTries, int pukTries) {
    }

    public record Balance(long amount, long counter) {
    }

    private static final String APPLET_AID = "998877665500";
    private static final String ENDPOINT = "the-gia-lap";
    private static final String PUK = "12345678";
    private static final byte[] PUBLIC_EXPONENT = {0x01, 0x00, 0x01};
    private static final long ACCESS_VALID_SECONDS = 5L * 365 * 24 * 3600;
    private static final int[] FIELD_LIMITS = {12, 48, 8, 32, 8, 8};
    private static final int FIRST_FIELD = 1;

    private final CardGateway gateway;
    private final String endpoint;
    private final byte[] cardId;
    private final byte[] adminKey;
    private byte[] publicModulus;
    private char[] pin;

    private SimulatedCard(CardTransport transport, String endpoint, byte[] cardId, String pin, byte[] adminKey) {
        this.gateway = new CardGateway(transport);
        this.endpoint = endpoint;
        this.cardId = cardId.clone();
        this.adminKey = adminKey.clone();
        this.pin = pin.toCharArray();
    }

    /** Tao chip jCardSim moi va phat hanh. adminKey va terminalMaster 16 byte; issuer dung de xac minh token nap. */
    public SimulatedCard(byte[] cardId, String pin, RSAPublicKey issuer, byte[] adminKey, byte[] terminalMaster) {
        this(newJCardSim(), ENDPOINT, cardId, pin, adminKey);
        personalize(issuer, terminalMaster);
    }

    /** Phat hanh the trang dang nam o endpoint. */
    public static SimulatedCard personalizeOn(CardTransport transport, String endpoint, byte[] cardId, String pin,
            RSAPublicKey issuer, byte[] adminKey, byte[] terminalMaster) {
        SimulatedCard card = new SimulatedCard(transport, endpoint, cardId, pin, adminKey);
        card.personalize(issuer, terminalMaster);
        return card;
    }

    /** The da phat hanh tu truoc: khong gui lenh nao cho toi khi co thao tac. */
    public static SimulatedCard attach(CardTransport transport, String endpoint, byte[] cardId, String pin,
            byte[] adminKey) {
        return new SimulatedCard(transport, endpoint, cardId, pin, adminKey);
    }

    private static CardTransport newJCardSim() {
        CardSimulator simulator = new CardSimulator();
        byte[] parameters = {0, 0, 0};
        simulator.installApplet(AIDUtil.create(APPLET_AID), DormApplet.class, parameters, (short) 0,
                (byte) parameters.length);
        return new JCardSimTransport(simulator);
    }

    private void personalize(RSAPublicKey issuer, byte[] terminalMaster) {
        AccessPolicy open = new AccessPolicy(Instant.now().getEpochSecond() + ACCESS_VALID_SECONDS, 0, 0);
        publicModulus = run(session -> {
            session.personalize(cardId, pin, PUK.toCharArray(), adminKey, terminalMaster, issuer, open);
            return modulusOf(session.publicKey());
        });
    }

    /** Modulus RSA-2048 cua the (256 byte). */
    public byte[] publicKeyModulus() {
        if (publicModulus == null) {
            publicModulus = run(session -> modulusOf(session.publicKey()));
        }
        return publicModulus.clone();
    }

    public byte[] publicKeyExponent() {
        return PUBLIC_EXPONENT.clone();
    }

    /** Nap tien: dung dung counter, so tien, thoi diem va thiet bi ghi trong token. */
    public Receipt topup(long amount, long timestamp, byte[] token, long terminalId, byte[] terminalKey) {
        return atCashier(terminalId, terminalKey,
                session -> session.topUp(session.balance().counter() + 1, amount, 0, timestamp, token));
    }

    public Receipt pay(int serviceCode, long amount, long timestamp, long terminalId, byte[] terminalKey) {
        return atCashier(terminalId, terminalKey,
                session -> session.pay(session.balance().counter() + 1, amount, serviceCode, timestamp));
    }

    /** Doc that bang lenh BALANCE qua phien thu phi (khong dung PIN, nen khong dat lai bo dem nhap sai). */
    public Balance read(long terminalId, byte[] terminalKey) {
        return run(session -> {
            session.authenticateTerminal(TerminalRole.CASHIER, terminalId, terminalKey);
            CardGateway.Balance balance = session.balance();
            return new Balance(balance.amount(), balance.counter());
        });
    }

    /** So du hien tren the (can PIN). */
    public long balance() {
        return run(session -> {
            session.verifyPin(pin);
            return session.balance().amount();
        });
    }

    /** Lenh GET_STATUS, khong can PIN. */
    public Status status() {
        return run(session -> {
            CardGateway.CardStatus status = session.status();
            return new Status(status.pinTries(), status.pukTries());
        });
    }

    /** Nhap mot PIN sai co y; tra ve so lan con lai (0 = da khoa). */
    public int tryWrongPin() {
        char[] wrong = (Arrays.equals(pin, "000000".toCharArray()) ? "111111" : "000000").toCharArray();
        try {
            run(session -> {
                session.verifyPin(wrong);
                return null;
            });
        } catch (vn.kma.ktx.gateway.CardException e) {
            return StatusWords.pinTriesRemaining(e.statusWord()).orElseThrow(() -> e);
        }
        throw new IllegalStateException("The nhan PIN sai la dung");
    }

    /** Nguoi cam the nhap PIN; PIN sai thi the tru so lan thu va nem CardException (63Cx hoac 6983). */
    public void verifyPin(String entered) {
        run(session -> {
            session.verifyPin(entered.toCharArray());
            return null;
        });
    }

    /** Ho so dung nhu se nam tren the: moi truong bi cat theo gioi han byte cua applet. */
    public static Profile asStored(Profile profile) {
        String[] values = {profile.studentCode(), profile.fullName(), profile.dateOfBirth(), profile.className(),
            profile.room(), profile.contractEnd()};
        for (int i = 0; i < values.length; i++) {
            values[i] = new String(fit(values[i], FIELD_LIMITS[i]), StandardCharsets.UTF_8);
        }
        return new Profile(values[0], values[1], values[2], values[3], values[4], values[5]);
    }

    public void changePin(String newPin) {
        char[] updated = newPin.toCharArray();
        run(session -> {
            session.verifyPin(pin);
            session.changePin(pin, updated);
            return null;
        });
        pin = updated;
    }

    public void unblockWithPuk(String newPin) {
        char[] updated = newPin.toCharArray();
        run(session -> {
            session.unblockWithPuk(PUK.toCharArray(), updated);
            return null;
        });
        pin = updated;
    }

    /** Ghi ho so len the; truong do quan tri quan ly can khoa quan tri nen phai xac thuc quan tri truoc. */
    public void writeProfile(Profile profile) {
        String[] values = {profile.studentCode(), profile.fullName(), profile.dateOfBirth(), profile.className(),
            profile.room(), profile.contractEnd()};
        run(session -> {
            session.verifyPin(pin);
            session.authenticateAdmin(adminKey);
            for (int i = 0; i < values.length; i++) {
                session.setField(FIRST_FIELD + i, fit(values[i], FIELD_LIMITS[i]));
            }
            return null;
        });
    }

    /** Ghi trang thai huy xuong chip; sau lenh nay the khong dung lai duoc. */
    public void terminate() {
        run(session -> {
            session.authenticateAdmin(adminKey);
            session.terminate();
            return null;
        });
    }

    public Profile readProfile() {
        return run(session -> {
            session.verifyPin(pin);
            String[] values = new String[FIELD_LIMITS.length];
            for (int i = 0; i < values.length; i++) {
                values[i] = new String(session.getField(FIRST_FIELD + i), StandardCharsets.UTF_8);
            }
            return new Profile(values[0], values[1], values[2], values[3], values[4], values[5]);
        });
    }

    /** Ghi anh the (JPEG nho, toi da 4096 byte) len chip. */
    public void writePhoto(byte[] jpeg) {
        run(session -> {
            session.verifyPin(pin);
            session.writePhoto(jpeg);
            return null;
        });
    }

    /** Mang rong neu the chua co anh. */
    public byte[] readPhoto() {
        return run(session -> {
            session.verifyPin(pin);
            return session.readPhoto();
        });
    }

    private Receipt atCashier(long terminalId, byte[] terminalKey, CardGateway.SessionWork<CardGateway.Receipt> work) {
        CardGateway.Receipt receipt = run(session -> {
            session.verifyPin(pin);
            session.authenticateTerminal(TerminalRole.CASHIER, terminalId, terminalKey);
            return work.run(session);
        });
        return new Receipt(Receipt.typeFromCardCode(receipt.type()), cardId, receipt.counter(), receipt.amount(),
                receipt.service(), receipt.unixSeconds(), receipt.terminalId(), receipt.remainingBalance(),
                receipt.signature());
    }

    private <T> T run(CardGateway.SessionWork<T> work) {
        try {
            return gateway.withSession(endpoint, work);
        } catch (CardCommandException e) {
            throw new vn.kma.ktx.gateway.CardException(e.statusWord());
        } catch (CardException e) {
            throw new CardUnreachableException("Lỗi giao tiếp với thẻ", e);
        }
    }

    /** Cat theo byte UTF-8 nhung khong cat giua mot ky tu. */
    private static byte[] fit(String text, int limit) {
        String value = text == null ? "" : text;
        while (value.getBytes(StandardCharsets.UTF_8).length > limit) {
            value = value.substring(0, value.length() - 1);
        }
        return value.getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] modulusOf(RSAPublicKey key) {
        byte[] raw = key.getModulus().toByteArray();
        return Arrays.copyOfRange(raw, raw.length - 256, raw.length);
    }
}
