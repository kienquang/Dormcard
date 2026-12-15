package vn.kma.ktx.audit;

import java.time.Instant;
import java.util.List;
import vn.kma.ktx.web.PageResult;

public interface AuditReader {
    record Row(long id, Instant occurredAt, String actor, String action, String objectType, String objectId,
            String description, byte[] previousHash, byte[] hash) {
    }

    /** Moi nhat truoc. */
    PageResult<Row> page(int page, int size);

    /** Toi da limit dong co id lon hon afterId, tang dan. */
    List<Row> after(long afterId, int limit);
}
