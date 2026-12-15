package vn.kma.ktx.web;

import java.util.HexFormat;
import org.springframework.http.HttpStatus;

/** Du lieu nhi phan trong API la chuoi hex viet hoa, khong dau cach. */
public final class Hex {
    public static final String CARD_ID = "[0-9A-Fa-f]{16}";
    public static final String CHALLENGE = "[0-9A-Fa-f]{16}";
    public static final String RSA_BLOCK = "[0-9A-Fa-f]{512}";
    private static final HexFormat FORMAT = HexFormat.of().withUpperCase();

    private Hex() {
    }

    public static String of(byte[] bytes) {
        return bytes == null ? null : FORMAT.formatHex(bytes);
    }

    public static byte[] bytes(String hex) {
        return FORMAT.parseHex(hex);
    }

    /** cardId tu duong dan hoac tham so: sai dinh dang thi 400 thay vi 500. */
    public static byte[] cardId(String hex) {
        if (hex == null || !hex.matches(CARD_ID)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "Mã thẻ phải là 16 ký tự hex");
        }
        return FORMAT.parseHex(hex);
    }
}
