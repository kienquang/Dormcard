package vn.kma.ktx.audit;

import java.util.Arrays;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Kiem tra chuoi hash: sua noi dung hoac xoa mot dong o giua thi phat hien duoc. Xoa cac dong cuoi cung thi khong,
 * vi khong con dong nao tro toi chung.
 */
@Service
public class AuditChain {
    private static final int BATCH = 500;

    public record Verification(boolean intact, Long firstBrokenId) {
    }

    private final AuditReader reader;

    public AuditChain(AuditReader reader) {
        this.reader = reader;
    }

    public Verification verify() {
        byte[] previous = new byte[AuditHash.LENGTH];
        long lastId = 0;
        List<AuditReader.Row> batch;
        do {
            batch = reader.after(lastId, BATCH);
            for (AuditReader.Row row : batch) {
                AuditHash.Entry entry = new AuditHash.Entry(row.occurredAt(), row.actor(), row.action(),
                        row.objectType(), row.objectId(), row.description());
                if (!Arrays.equals(row.previousHash(), previous)
                        || !Arrays.equals(row.hash(), AuditHash.of(previous, entry))) {
                    return new Verification(false, row.id());
                }
                previous = row.hash();
                lastId = row.id();
            }
        } while (batch.size() == BATCH);
        return new Verification(true, null);
    }
}
