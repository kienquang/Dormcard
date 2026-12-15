package vn.kma.ktx.receipt;

import java.nio.ByteBuffer;

/**
 * Bien nhan the da ky (hop dong APDU muc 7). Cac so 4 byte khong dau duoc giu bang long.
 */
public record Receipt(ReceiptType type, byte[] cardId, long counter, long amount, int serviceCode,
        long timestamp, long terminalId, long balanceAfter, byte[] signature) {

    public static final int CARD_ID_LENGTH = 8;
    public static final int PREIMAGE_LENGTH = 30;
    private static final long MAX_UNSIGNED_INT = 0xFFFF_FFFFL;

    public Receipt {
        if (cardId == null || cardId.length != CARD_ID_LENGTH) {
            throw new IllegalArgumentException("cardId phai dai " + CARD_ID_LENGTH + " byte");
        }
        requireUnsignedInt(counter, "counter");
        requireUnsignedInt(amount, "amount");
        requireUnsignedInt(timestamp, "timestamp");
        requireUnsignedInt(terminalId, "terminalId");
        requireUnsignedInt(balanceAfter, "balanceAfter");
        if (serviceCode < 0 || serviceCode > 0xFF) {
            throw new IllegalArgumentException("serviceCode khong hop le");
        }
    }

    /** cardId(8) | counter(4) | type(1) | amount(4) | serviceCode(1) | timestamp(4) | terminalId(4) | balanceAfter(4). */
    public byte[] preimage() {
        return ByteBuffer.allocate(PREIMAGE_LENGTH)
                .put(cardId)
                .putInt((int) counter)
                .put(cardTypeCode(type))
                .putInt((int) amount)
                .put((byte) serviceCode)
                .putInt((int) timestamp)
                .putInt((int) terminalId)
                .putInt((int) balanceAfter)
                .array();
    }

    /** Ma loai trong du lieu ky cua the (P2): 1 thanh toan, 2 nap tien; khac ma loai luu o API va CSDL. */
    public static byte cardTypeCode(ReceiptType type) {
        return (byte) (type == ReceiptType.PAY ? 1 : 2);
    }

    public static ReceiptType typeFromCardCode(int code) {
        return code == 1 ? ReceiptType.PAY : ReceiptType.TOPUP;
    }

    private static void requireUnsignedInt(long value, String name) {
        if (value < 0 || value > MAX_UNSIGNED_INT) {
            throw new IllegalArgumentException(name + " vuot pham vi 4 byte khong dau");
        }
    }
}
