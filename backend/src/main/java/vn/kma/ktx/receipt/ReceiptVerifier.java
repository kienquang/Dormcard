package vn.kma.ktx.receipt;

import java.security.GeneralSecurityException;
import java.security.PublicKey;
import java.security.Signature;
import java.security.SignatureException;
import java.util.Optional;

/**
 * Luat nhan bien nhan (hop dong APDU muc 8). Chi quyet dinh, khong ghi du lieu: noi goi phai luu giao dich va cap
 * nhat counter trong cung mot transaction CSDL, khoa dong cua the de hai yeu cau dong thoi khong cung qua.
 */
public final class ReceiptVerifier {
    private static final String SIGNATURE_ALGORITHM = "SHA256withRSA";
    private static final long MAX_BALANCE = 50_000_000L;
    private static final int TOPUP_SERVICE_CODE = 0;
    private static final int FIRST_PAY_SERVICE_CODE = 1;
    private static final int LAST_PAY_SERVICE_CODE = 5;

    /**
     * @param feeTerminalAllowed terminalId trong bien nhan da dang ky, dang hoat dong va dung vai tro thu phi
     * @return rong neu bien nhan hop le
     */
    public Optional<ReceiptRejection> verify(Receipt receipt, CardLedgerState card, boolean feeTerminalAllowed) {
        if (receipt.amount() == 0 || receipt.amount() > MAX_BALANCE) {
            return Optional.of(ReceiptRejection.INVALID_AMOUNT);
        }
        if (!serviceMatchesType(receipt)) {
            return Optional.of(ReceiptRejection.INVALID_SERVICE);
        }
        if (!signatureMatches(receipt, card.publicKey())) {
            return Optional.of(ReceiptRejection.BAD_SIGNATURE);
        }
        if (receipt.counter() <= card.lastCounter()) {
            return Optional.of(ReceiptRejection.COUNTER_REPLAY);
        }
        if (receipt.counter() != card.lastCounter() + 1) {
            return Optional.of(ReceiptRejection.COUNTER_MISSING);
        }
        if (receipt.timestamp() < card.lastTimestamp()) {
            return Optional.of(ReceiptRejection.TIMESTAMP_BACKWARDS);
        }
        if (!feeTerminalAllowed) {
            return Optional.of(ReceiptRejection.TERMINAL_NOT_ALLOWED);
        }
        if (card.blacklisted()) {
            return Optional.of(ReceiptRejection.CARD_BLACKLISTED);
        }
        if (!card.active()) {
            return Optional.of(ReceiptRejection.CARD_NOT_ACTIVE);
        }
        if (!balanceMatches(receipt, card.balance())) {
            return Optional.of(ReceiptRejection.BALANCE_MISMATCH);
        }
        return Optional.empty();
    }

    private static boolean serviceMatchesType(Receipt receipt) {
        if (receipt.type() == ReceiptType.TOPUP) {
            return receipt.serviceCode() == TOPUP_SERVICE_CODE;
        }
        return receipt.serviceCode() >= FIRST_PAY_SERVICE_CODE && receipt.serviceCode() <= LAST_PAY_SERVICE_CODE;
    }

    private static boolean balanceMatches(Receipt receipt, long balance) {
        long expected = receipt.type() == ReceiptType.TOPUP ? balance + receipt.amount() : balance - receipt.amount();
        return expected >= 0 && expected <= MAX_BALANCE && expected == receipt.balanceAfter();
    }

    private static boolean signatureMatches(Receipt receipt, PublicKey publicKey) {
        try {
            Signature verifier = Signature.getInstance(SIGNATURE_ALGORITHM);
            verifier.initVerify(publicKey);
            verifier.update(receipt.preimage());
            return receipt.signature() != null && verifier.verify(receipt.signature());
        } catch (SignatureException e) {
            // Chu ky sai dinh dang cung la chu ky khong hop le.
            return false;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Khong khoi tao duoc " + SIGNATURE_ALGORITHM, e);
        }
    }
}
