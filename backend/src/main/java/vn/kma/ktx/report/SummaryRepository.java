package vn.kma.ktx.report;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class SummaryRepository {
    public record Summary(long students, long activeCards, long totalBalance, long unpaidInvoices,
            long curfewViolationsThisMonth, long openAlerts) {
    }

    private final JdbcClient jdbc;

    SummaryRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** monthStart: dau thang hien tai theo gio dia phuong, epoch giay. */
    public Summary summary(long monthStart) {
        return jdbc.sql("""
                        SELECT (SELECT COUNT(*) FROM student) AS students,
                               (SELECT COUNT(*) FROM card WHERE state = 1) AS active_cards,
                               (SELECT COALESCE(SUM(balance), 0) FROM card WHERE state <> 3) AS total_balance,
                               (SELECT COUNT(*) FROM invoice WHERE paid_transaction_id IS NULL) AS unpaid_invoices,
                               (SELECT COUNT(*) FROM access_log WHERE violation = 1 AND card_timestamp >= ?)
                                   AS violations,
                               (SELECT COUNT(*) FROM security_alert WHERE resolved_at IS NULL) AS open_alerts""")
                .param(monthStart)
                .query((rows, rowNumber) -> new Summary(rows.getLong("students"), rows.getLong("active_cards"),
                        rows.getLong("total_balance"), rows.getLong("unpaid_invoices"), rows.getLong("violations"),
                        rows.getLong("open_alerts")))
                .single();
    }
}
