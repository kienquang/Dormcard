package vn.kma.ktx.crypto;

import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Cong cu chay tay mot lan: in ra khoi cau hinh ktx.keys de dan vao application-local.yml. Khoa chi hien tren man
 * hinh cua nguoi chay, khong ghi ra file.
 */
public final class KeyGenTool {
    private KeyGenTool() {
    }

    public static void main(String[] args) throws NoSuchAlgorithmException {
        KeyPairGenerator rsa = KeyPairGenerator.getInstance("RSA");
        rsa.initialize(2048);
        SecureRandom random = new SecureRandom();
        System.out.println("  keys:");
        System.out.println("    issuer-private-key: \""
                + Base64.getEncoder().encodeToString(rsa.generateKeyPair().getPrivate().getEncoded()) + "\"");
        System.out.println("    admin-master: \"" + randomHex(random) + "\"");
        System.out.println("    terminal-master: \"" + randomHex(random) + "\"");
    }

    private static String randomHex(SecureRandom random) {
        byte[] key = new byte[16];
        random.nextBytes(key);
        return HexFormat.of().withUpperCase().formatHex(key);
    }
}
