package vn.kma.ktx.audit;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class AuditHashTest {
    private static final byte[] START = new byte[AuditHash.LENGTH];
    private static final Instant TIME = Instant.parse("2026-11-25T10:00:00.123Z");

    private static AuditHash.Entry entry(String actor, String action) {
        return new AuditHash.Entry(TIME, actor, action, "USER", "1", "mo ta");
    }

    @Test
    void should_be_the_same_for_the_same_input() {
        assertThat(AuditHash.of(START, entry("admin", "CREATE")))
                .isEqualTo(AuditHash.of(START, entry("admin", "CREATE")))
                .hasSize(AuditHash.LENGTH);
    }

    @Test
    void should_change_when_a_field_changes() {
        assertThat(AuditHash.of(START, entry("admin", "CREATE")))
                .isNotEqualTo(AuditHash.of(START, entry("admin", "DELETE")));
    }

    @Test
    void should_change_when_the_previous_hash_changes() {
        byte[] other = new byte[AuditHash.LENGTH];
        other[0] = 1;

        assertThat(AuditHash.of(START, entry("admin", "CREATE")))
                .isNotEqualTo(AuditHash.of(other, entry("admin", "CREATE")));
    }

    @Test
    void should_not_confuse_field_boundaries() {
        assertThat(AuditHash.of(START, entry("ab", "c"))).isNotEqualTo(AuditHash.of(START, entry("a", "bc")));
    }
}
