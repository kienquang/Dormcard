package vn.kma.ktx.billing;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcBillingRepository implements BillingRepository {
    private static final String SELECT_INVOICE = """
            SELECT i.id, i.student_id, s.student_code, s.full_name, i.kind, i.period, i.amount, i.paid_transaction_id
            """;
    private static final String JOIN_STUDENT = " JOIN student s ON s.id = i.student_id";

    private final JdbcClient jdbc;

    JdbcBillingRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Resident> residents() {
        return jdbc.sql("""
                        SELECT s.id, s.student_code, s.full_name, b.code + '-' + r.code AS room_code
                        FROM student s JOIN room r ON r.id = s.room_id JOIN building b ON b.id = r.building_id
                        ORDER BY room_code, s.student_code""")
                .query((rows, rowNumber) -> new Resident(rows.getLong("id"), rows.getString("student_code"),
                        rows.getString("full_name"), rows.getString("room_code")))
                .list();
    }

    @Override
    public boolean roomExists(long roomId) {
        return jdbc.sql("SELECT COUNT(*) FROM room WHERE id = ?").param(roomId).query(Integer.class).single() > 0;
    }

    @Override
    public List<MeterReading> readings(String period) {
        String select = """
                SELECT m.room_id, b.code + '-' + r.code AS room_code, m.kind, m.period, m.reading
                FROM meter_reading m JOIN room r ON r.id = m.room_id JOIN building b ON b.id = r.building_id
                """;
        String order = " ORDER BY m.period DESC, room_code, m.kind";
        var statement = period == null
                ? jdbc.sql(select + order)
                : jdbc.sql(select + " WHERE m.period = ?" + order).param(period);
        return statement.query((rows, rowNumber) -> new MeterReading(rows.getLong("room_id"),
                rows.getString("room_code"), rows.getString("kind"), rows.getString("period"),
                rows.getLong("reading"))).list();
    }

    @Override
    public OptionalLong readingBefore(long roomId, String kind, String period) {
        return value("SELECT TOP 1 reading FROM meter_reading WHERE room_id = ? AND kind = ? AND period < ?"
                + " ORDER BY period DESC", roomId, kind, period);
    }

    @Override
    public OptionalLong readingAfter(long roomId, String kind, String period) {
        return value("SELECT TOP 1 reading FROM meter_reading WHERE room_id = ? AND kind = ? AND period > ?"
                + " ORDER BY period", roomId, kind, period);
    }

    @Override
    public OptionalLong readingAt(long roomId, String kind, String period) {
        return value("SELECT reading FROM meter_reading WHERE room_id = ? AND kind = ? AND period = ?", roomId, kind,
                period);
    }

    @Override
    public void insertReading(long roomId, String kind, String period, long reading, long userId) {
        jdbc.sql("INSERT INTO meter_reading (room_id, kind, period, reading, recorded_by) VALUES (?, ?, ?, ?, ?)")
                .params(roomId, kind, period, reading, userId).update();
    }

    @Override
    public List<Tariff> tariffs() {
        return jdbc.sql("SELECT kind, unit_price, valid_from FROM tariff ORDER BY kind, valid_from DESC")
                .query((rows, rowNumber) -> new Tariff(rows.getString("kind"), rows.getLong("unit_price"),
                        rows.getString("valid_from")))
                .list();
    }

    @Override
    public OptionalLong unitPrice(String kind, String period) {
        return value("SELECT TOP 1 unit_price FROM tariff WHERE kind = ? AND valid_from <= ? ORDER BY valid_from DESC",
                kind, period);
    }

    @Override
    public boolean tariffExists(String kind, String validFrom) {
        return jdbc.sql("SELECT COUNT(*) FROM tariff WHERE kind = ? AND valid_from = ?").params(kind, validFrom)
                .query(Integer.class).single() > 0;
    }

    @Override
    public void insertTariff(Tariff tariff) {
        jdbc.sql("INSERT INTO tariff (kind, unit_price, valid_from) VALUES (?, ?, ?)")
                .params(tariff.kind(), tariff.unitPrice(), tariff.validFrom()).update();
    }

    @Override
    public List<Long> occupants(long roomId) {
        return jdbc.sql("SELECT id FROM student WHERE room_id = ? ORDER BY id").param(roomId).query(Long.class).list();
    }

    @Override
    public boolean invoiceExists(long studentId, String kind, String period) {
        return jdbc.sql("SELECT COUNT(*) FROM invoice WHERE student_id = ? AND kind = ? AND period = ?")
                .params(studentId, kind, period).query(Integer.class).single() > 0;
    }

    @Override
    public void insertInvoice(long studentId, String kind, String period, long amount) {
        jdbc.sql("INSERT INTO invoice (student_id, kind, period, amount) VALUES (?, ?, ?, ?)")
                .params(studentId, kind, period, amount).update();
    }

    @Override
    public List<Invoice> invoices(String period, boolean unpaidOnly, Long studentId) {
        StringBuilder sql = new StringBuilder(SELECT_INVOICE)
                .append(" FROM invoice i").append(JOIN_STUDENT).append(" WHERE 1 = 1");
        List<Object> params = new ArrayList<>();
        if (period != null) {
            sql.append(" AND i.period = ?");
            params.add(period);
        }
        if (studentId != null) {
            sql.append(" AND i.student_id = ?");
            params.add(studentId);
        }
        if (unpaidOnly) {
            sql.append(" AND i.paid_transaction_id IS NULL");
        }
        sql.append(" ORDER BY i.period DESC, s.student_code, i.kind");
        return jdbc.sql(sql.toString()).params(params).query(JdbcBillingRepository::invoice).list();
    }

    @Override
    public Optional<Invoice> findForUpdate(long id) {
        return jdbc.sql(SELECT_INVOICE + " FROM invoice i WITH (UPDLOCK, HOLDLOCK)" + JOIN_STUDENT + " WHERE i.id = ?")
                .param(id).query(JdbcBillingRepository::invoice).optional();
    }

    @Override
    public void markPaid(long id, long transactionId) {
        jdbc.sql("UPDATE invoice SET paid_transaction_id = ? WHERE id = ?").params(transactionId, id).update();
    }

    private OptionalLong value(String sql, Object... params) {
        return jdbc.sql(sql).params(params).query(Long.class).optional()
                .map(OptionalLong::of).orElseGet(OptionalLong::empty);
    }

    private static Invoice invoice(ResultSet rows, int rowNumber) throws SQLException {
        long transaction = rows.getLong("paid_transaction_id");
        Long paidBy = rows.wasNull() ? null : transaction;
        return new Invoice(rows.getLong("id"), rows.getLong("student_id"), rows.getString("student_code"),
                rows.getString("full_name"), rows.getString("kind"), rows.getString("period"),
                rows.getLong("amount"), paidBy, paidBy != null);
    }
}
