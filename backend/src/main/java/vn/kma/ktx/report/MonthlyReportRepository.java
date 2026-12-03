package vn.kma.ktx.report;

import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class MonthlyReportRepository {
    /** type 1 nap, 2 tra. */
    public record ServiceLine(int type, int serviceCode, long count, long amount) {
    }

    public record InvoiceLine(String kind, long count, long amount, long paidCount, long paidAmount) {
    }

    public record Monthly(String period, List<ServiceLine> transactions, List<InvoiceLine> invoices, long entries,
            long violations) {
    }

    private final JdbcClient jdbc;

    MonthlyReportRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** [from, to): epoch giay cua dau ky va dau ky sau theo gio dia phuong. */
    public Monthly monthly(String period, long from, long to) {
        List<ServiceLine> transactions = jdbc.sql("""
                        SELECT t.type, t.service_code, COUNT(*) AS total_count, SUM(t.amount) AS total_amount
                        FROM (SELECT w.type, w.amount,
                                     CASE WHEN o.id IS NULL THEN w.service_code ELSE 9 END AS service_code
                              FROM wallet_transaction w
                              LEFT JOIN topup_order o ON o.source_card IS NOT NULL AND w.type = 1
                                   AND o.applied_card = CONVERT(CHAR(16), w.card_id, 2) AND o.applied_counter = w.counter
                              WHERE w.card_timestamp >= ? AND w.card_timestamp < ?) t
                        GROUP BY t.type, t.service_code ORDER BY t.type, t.service_code""")
                .params(from, to)
                .query((rows, rowNumber) -> new ServiceLine(rows.getInt("type"), rows.getInt("service_code"),
                        rows.getLong("total_count"), rows.getLong("total_amount")))
                .list();
        List<InvoiceLine> invoices = jdbc.sql("""
                        SELECT kind, COUNT(*) AS total_count, SUM(amount) AS total_amount,
                               COUNT(paid_transaction_id) AS paid_count,
                               COALESCE(SUM(CASE WHEN paid_transaction_id IS NOT NULL THEN amount ELSE 0 END), 0)
                                   AS paid_amount
                        FROM invoice WHERE period = ? GROUP BY kind ORDER BY kind""")
                .param(period)
                .query((rows, rowNumber) -> new InvoiceLine(rows.getString("kind"), rows.getLong("total_count"),
                        rows.getLong("total_amount"), rows.getLong("paid_count"), rows.getLong("paid_amount")))
                .list();
        long entries = count("SELECT COUNT(*) FROM access_log WHERE card_timestamp >= ? AND card_timestamp < ?",
                from, to);
        long violations = count("SELECT COUNT(*) FROM access_log WHERE violation = 1 AND card_timestamp >= ?"
                + " AND card_timestamp < ?", from, to);
        return new Monthly(period, transactions, invoices, entries, violations);
    }

    private long count(String sql, long from, long to) {
        return jdbc.sql(sql).params(from, to).query(Long.class).single();
    }
}
