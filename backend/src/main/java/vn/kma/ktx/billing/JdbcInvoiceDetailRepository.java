package vn.kma.ktx.billing;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcInvoiceDetailRepository implements InvoiceDetailRepository {
    private final JdbcClient jdbc;

    JdbcInvoiceDetailRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void save(long studentId, String kind, String period, InvoiceDetail detail) {
        jdbc.sql("""
                        INSERT INTO invoice_detail
                            (invoice_id, room_code, previous_reading, current_reading, quantity, unit_price, occupants)
                        SELECT id, ?, ?, ?, ?, ?, ? FROM invoice WHERE student_id = ? AND kind = ? AND period = ?""")
                .params(detail.roomCode(), detail.previousReading(), detail.currentReading(), detail.quantity(),
                        detail.unitPrice(), detail.occupants(), studentId, kind, period)
                .update();
    }

    @Override
    public Map<Long, InvoiceDetail> find(Long studentId) {
        String sql = """
                SELECT d.invoice_id, d.room_code, d.previous_reading, d.current_reading, d.quantity, d.unit_price,
                       d.occupants
                FROM invoice_detail d JOIN invoice i ON i.id = d.invoice_id
                """;
        var statement = studentId == null ? jdbc.sql(sql) : jdbc.sql(sql + " WHERE i.student_id = ?").param(studentId);
        Map<Long, InvoiceDetail> details = new HashMap<>();
        statement.query(rows -> {
            details.put(rows.getLong("invoice_id"), detail(rows));
        });
        return details;
    }

    private static InvoiceDetail detail(ResultSet rows) throws SQLException {
        return new InvoiceDetail(rows.getString("room_code"), nullableLong(rows, "previous_reading"),
                nullableLong(rows, "current_reading"), rows.getLong("quantity"), rows.getLong("unit_price"),
                rows.getInt("occupants"));
    }

    private static Long nullableLong(ResultSet rows, String column) throws SQLException {
        long value = rows.getLong(column);
        return rows.wasNull() ? null : value;
    }
}
