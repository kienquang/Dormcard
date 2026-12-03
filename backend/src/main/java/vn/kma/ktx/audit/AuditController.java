package vn.kma.ktx.audit;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.kma.ktx.web.PageResult;

@RestController
@RequestMapping("/api/audit-logs")
@PreAuthorize("hasRole('ADMIN')")
class AuditController {
    private static final Logger LOG = LoggerFactory.getLogger(AuditController.class);

    record Entry(long id, Instant occurredAt, String actor, String action, String objectType, String objectId,
            String description) {
    }

    private final AuditReader reader;
    private final AuditChain chain;

    AuditController(AuditReader reader, AuditChain chain) {
        this.reader = reader;
        this.chain = chain;
    }

    @GetMapping
    PageResult<Entry> list(@RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(PageResult.MAX_SIZE) int size) {
        PageResult<AuditReader.Row> rows = reader.page(page, size);
        return new PageResult<>(rows.items().stream()
                .map(row -> new Entry(row.id(), row.occurredAt(), row.actor(), row.action(), row.objectType(),
                        row.objectId(), row.description()))
                .toList(), rows.total());
    }

    @GetMapping("/verification")
    AuditChain.Verification verify() {
        AuditChain.Verification result = chain.verify();
        if (!result.intact()) {
            LOG.error("Chuoi audit_log bi dut tai id={}", result.firstBrokenId());
        }
        return result;
    }
}
