package vn.kma.ktx.billing;

import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;

public interface BillingRepository {
    record MeterReading(long roomId, String roomCode, String kind, String period, long reading) {
    }

    record Tariff(String kind, long unitPrice, String validFrom) {
    }

    record Invoice(long id, long studentId, String studentCode, String fullName, String kind, String period,
            long amount, Long paidTransactionId, boolean paid) {
    }

    /** Sinh vien dang duoc xep phong. */
    record Resident(long studentId, String studentCode, String fullName, String roomCode) {
    }

    List<Resident> residents();

    boolean roomExists(long roomId);

    /** period null thi lay moi ky. */
    List<MeterReading> readings(String period);

    /** Chi so cua ky gan nhat truoc period. */
    OptionalLong readingBefore(long roomId, String kind, String period);

    /** Chi so cua ky gan nhat sau period. */
    OptionalLong readingAfter(long roomId, String kind, String period);

    OptionalLong readingAt(long roomId, String kind, String period);

    void insertReading(long roomId, String kind, String period, long reading, long userId);

    List<Tariff> tariffs();

    /** Don gia ap dung cho ky: ban co valid_from lon nhat khong qua period. */
    OptionalLong unitPrice(String kind, String period);

    boolean tariffExists(String kind, String validFrom);

    void insertTariff(Tariff tariff);

    /** Sinh vien dang o trong phong, xep theo id. */
    List<Long> occupants(long roomId);

    boolean invoiceExists(long studentId, String kind, String period);

    void insertInvoice(long studentId, String kind, String period, long amount);

    /** period, studentId null thi khong loc. */
    List<Invoice> invoices(String period, boolean unpaidOnly, Long studentId);

    Optional<Invoice> findForUpdate(long id);

    void markPaid(long id, long transactionId);
}
