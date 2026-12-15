package vn.kma.ktx.receipt;

/** Loai bien nhan, gia tri byte dau tien cua preimage. */
public enum ReceiptType {
    TOPUP((byte) 1),
    PAY((byte) 2);

    private final byte code;

    ReceiptType(byte code) {
        this.code = code;
    }

    public byte code() {
        return code;
    }
}
