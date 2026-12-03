package vn.kma.ktx.audit;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import vn.kma.ktx.web.PageResult;

class AuditChainTest {
    private final List<AuditReader.Row> rows = new ArrayList<>();
    private final AuditChain chain = new AuditChain(new AuditReader() {
        @Override
        public PageResult<Row> page(int page, int size) {
            return new PageResult<>(rows, rows.size());
        }

        @Override
        public List<Row> after(long afterId, int limit) {
            return rows.stream().filter(row -> row.id() > afterId).limit(limit).toList();
        }
    });

    private void append(long id, String description) {
        byte[] previous = rows.isEmpty() ? new byte[32] : rows.get(rows.size() - 1).hash();
        Instant at = Instant.ofEpochMilli(id);
        byte[] hash = AuditHash.of(previous, new AuditHash.Entry(at, "a", "B", "C", "1", description));
        rows.add(new AuditReader.Row(id, at, "a", "B", "C", "1", description, previous, hash));
    }

    private void three() {
        append(1, "x");
        append(2, "y");
        append(3, "z");
    }

    @Test
    void should_accept_an_untouched_chain() {
        three();

        assertEquals(new AuditChain.Verification(true, null), chain.verify());
    }

    @Test
    void should_point_at_an_edited_row() {
        three();
        AuditReader.Row old = rows.get(1);
        rows.set(1, new AuditReader.Row(2, old.occurredAt(), "a", "B", "C", "1", "sua", old.previousHash(), old.hash()));

        assertEquals(new AuditChain.Verification(false, 2L), chain.verify());
    }

    @Test
    void should_detect_a_removed_middle_row() {
        three();
        rows.remove(1);

        assertEquals(new AuditChain.Verification(false, 3L), chain.verify());
    }
}
