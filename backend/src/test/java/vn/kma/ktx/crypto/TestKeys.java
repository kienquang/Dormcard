package vn.kma.ktx.crypto;

import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;

/** Khoa sinh moi moi lan chay kiem thu, khong luu o dau. */
public final class TestKeys {
    public static final String ADMIN_MASTER = "000102030405060708090A0B0C0D0E0F";
    public static final String TERMINAL_MASTER = "0F0E0D0C0B0A09080706050403020100";

    private TestKeys() {
    }

    public static CardKeys create() {
        try {
            KeyPairGenerator rsa = KeyPairGenerator.getInstance("RSA");
            rsa.initialize(2048);
            String issuer = Base64.getEncoder().encodeToString(rsa.generateKeyPair().getPrivate().getEncoded());
            return new CardKeys(new KeyProperties(issuer, ADMIN_MASTER, TERMINAL_MASTER));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
