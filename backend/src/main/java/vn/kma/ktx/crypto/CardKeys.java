package vn.kma.ktx.crypto;

import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import vn.kma.ktx.web.ApiException;

/** Cac phep mat ma phia backend theo muc 5.6 va 7 cua hop dong APDU. */
@Component
@EnableConfigurationProperties(KeyProperties.class)
public class CardKeys {
    public static final int RSA_BYTES = 256;
    private static final Logger LOG = LoggerFactory.getLogger(CardKeys.class);
    private static final int AES_BLOCK = 16;
    private static final byte[] TOPUP_TOKEN_TAG = {'D', 'C', 'T', '1'};
    private static final byte[] CERTIFICATE_TAG = {'D', 'C', 'C', '1'};
    private static final byte[] TERMINAL_KEY_TAG = {'D', 'C', 'K', '1'};
    private static final byte[] PUBLIC_EXPONENT = {0x01, 0x00, 0x01};
    private static final String SIGNATURE_ALGORITHM = "SHA256withRSA";
    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private final RSAPrivateCrtKey issuer;
    private final byte[] adminMaster;
    private final byte[] terminalMaster;

    public CardKeys(KeyProperties properties) {
        this.issuer = isBlank(properties.issuerPrivateKey()) ? null : parseIssuer(properties.issuerPrivateKey());
        this.adminMaster = aesKey(properties.adminMaster(), "ktx.keys.admin-master");
        this.terminalMaster = aesKey(properties.terminalMaster(), "ktx.keys.terminal-master");
        if (issuer == null || adminMaster == null || terminalMaster == null) {
            LOG.warn("Chua cau hinh du ktx.keys.*: cac API phat hanh, xac thuc the va nap tien se tra 503");
        }
    }

    /** K_ADMIN_card = AES(K_ADMIN_MASTER, cardId || 00 x 8). */
    public byte[] adminCardKey(byte[] cardId) {
        return aes(require(adminMaster), Arrays.copyOf(cardId, AES_BLOCK));
    }

    public byte[] terminalMasterKey() {
        return require(terminalMaster).clone();
    }

    /** response = AES(K_ADMIN_card, challenge || cardId). */
    public byte[] adminResponse(byte[] cardId, byte[] challenge) {
        return aes(adminCardKey(cardId), ByteBuffer.allocate(AES_BLOCK).put(challenge).put(cardId).array());
    }

    /** Khoa cua tung thiet bi = HMAC-SHA256(K_TERM_MASTER, "DCK1" | role | terminalId) (P2, p2-apdu.md). */
    public byte[] terminalKey(long terminalId, int role) {
        byte[] message = ByteBuffer.allocate(9).put(TERMINAL_KEY_TAG).put((byte) role).putInt((int) terminalId).array();
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(require(terminalMaster), HMAC_ALGORITHM));
            return mac.doFinal(message);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Khong tinh duoc khoa thiet bi", e);
        }
    }

    /** Chung thu the = chu ky issuer tren "DCC1" | cardId | modulus RSA-2048; so mu co dinh 65537. */
    public byte[] signCertificate(byte[] cardId, byte[] modulus, byte[] exponent) {
        if (modulus.length != RSA_BYTES || !Arrays.equals(exponent, PUBLIC_EXPONENT)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "Khóa thẻ phải là RSA-2048, số mũ 65537");
        }
        return sign(ByteBuffer.allocate(CERTIFICATE_TAG.length + cardId.length + modulus.length)
                .put(CERTIFICATE_TAG).put(cardId).put(modulus).array());
    }

    /** Token nap tien = chu ky issuer tren topupPreimage (the chi nhan dung giao dich nay, tren dung thiet bi). */
    public byte[] signTopupToken(byte[] cardId, long nextCounter, long amount, int serviceCode, long unixSeconds,
            long terminalId) {
        return sign(topupPreimage(cardId, nextCounter, amount, serviceCode, unixSeconds, terminalId));
    }

    /** "DCT1" | cardId(8) | counter ke tiep(4) | so tien(4) | dich vu(1) | thoi diem(4) | terminalId(4). */
    public static byte[] topupPreimage(byte[] cardId, long nextCounter, long amount, int serviceCode,
            long unixSeconds, long terminalId) {
        return ByteBuffer.allocate(29).put(TOPUP_TOKEN_TAG).put(cardId).putInt((int) nextCounter)
                .putInt((int) amount).put((byte) serviceCode).putInt((int) unixSeconds).putInt((int) terminalId)
                .array();
    }

    public byte[] issuerModulus() {
        return unsigned(require(issuer).getModulus(), RSA_BYTES);
    }

    public byte[] issuerExponent() {
        return unsigned(require(issuer).getPublicExponent(), 3);
    }

    public PublicKey issuerPublicKey() {
        RSAPrivateCrtKey key = require(issuer);
        return publicKey(unsigned(key.getModulus(), RSA_BYTES), unsigned(key.getPublicExponent(), 3));
    }

    /** Dung khoa cong khai RSA tu modulus va exponent khong dau. */
    public static PublicKey publicKey(byte[] modulus, byte[] exponent) {
        try {
            return KeyFactory.getInstance("RSA").generatePublic(
                    new RSAPublicKeySpec(new BigInteger(1, modulus), new BigInteger(1, exponent)));
        } catch (GeneralSecurityException e) {
            throw new IllegalArgumentException("Khoa cong khai RSA khong hop le", e);
        }
    }

    /** So duong thanh dung length byte (bo byte dau 00 cua BigInteger, them 00 neu thieu). */
    public static byte[] unsigned(BigInteger value, int length) {
        byte[] raw = value.toByteArray();
        byte[] result = new byte[length];
        int copy = Math.min(raw.length, length);
        System.arraycopy(raw, raw.length - copy, result, length - copy, copy);
        return result;
    }

    private byte[] sign(byte[] data) {
        try {
            Signature signer = Signature.getInstance(SIGNATURE_ALGORITHM);
            signer.initSign(require(issuer));
            signer.update(data);
            return signer.sign();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Khong ky duoc", e);
        }
    }

    private static byte[] aes(byte[] key, byte[] block) {
        try {
            // Hop dong quy dinh AES-128-ECB tren dung mot khoi, nen khong co van de lap mau cua ECB.
            Cipher cipher = Cipher.getInstance("AES/ECB/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"));
            return cipher.doFinal(block);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Khong ma hoa AES duoc", e);
        }
    }

    private static <T> T require(T key) {
        if (key == null) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "KEYS_NOT_CONFIGURED",
                    "Máy chủ chưa cấu hình khóa ktx.keys");
        }
        return key;
    }

    private static RSAPrivateCrtKey parseIssuer(String base64) {
        try {
            RSAPrivateCrtKey key = (RSAPrivateCrtKey) KeyFactory.getInstance("RSA")
                    .generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(base64.trim())));
            if (key.getModulus().bitLength() != RSA_BYTES * 8) {
                throw new IllegalStateException("ktx.keys.issuer-private-key phai la RSA-2048 (theo giao thuc P2)");
            }
            return key;
        } catch (GeneralSecurityException | IllegalArgumentException | ClassCastException e) {
            // Khong dua exception goc vao thong bao: co the chua mot phan khoa.
            throw new IllegalStateException("ktx.keys.issuer-private-key khong doc duoc (can PKCS8 base64)");
        }
    }

    private static byte[] aesKey(String hex, String name) {
        if (isBlank(hex)) {
            return null;
        }
        if (!hex.trim().matches("[0-9A-Fa-f]{32}")) {
            throw new IllegalStateException(name + " phai la 32 ky tu hex (16 byte)");
        }
        return HexFormat.of().parseHex(hex.trim());
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
