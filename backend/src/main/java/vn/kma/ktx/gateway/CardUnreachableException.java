package vn.kma.ktx.gateway;

/** Khong noi chuyen duoc voi the: dau doc mat, gia lap chua chay hoac the bi rut giua chung. */
public class CardUnreachableException extends IllegalStateException {
    public CardUnreachableException(String message, Throwable cause) {
        super(message, cause);
    }
}
