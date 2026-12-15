package vn.kma.ktx.auth;

/** Ket qua dang nhap hoac lam moi token. */
public record Session(String accessToken, String refreshToken, long expiresIn, UserAccount user) {
}
