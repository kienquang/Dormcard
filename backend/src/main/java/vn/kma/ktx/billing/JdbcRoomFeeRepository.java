package vn.kma.ktx.billing;

import java.sql.Date;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcRoomFeeRepository implements RoomFeeRepository {
    private final JdbcClient jdbc;

    JdbcRoomFeeRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<RoomFee> list() {
        return jdbc.sql("""
                        SELECT r.id AS room_id, b.code + '-' + r.code AS room_code, f.monthly_fee,
                               (SELECT COUNT(*) FROM student s WHERE s.room_id = r.id) AS occupied
                        FROM room r JOIN building b ON b.id = r.building_id
                        LEFT JOIN room_fee f ON f.room_id = r.id
                        ORDER BY room_code""")
                .query((rows, rowNumber) -> {
                    long fee = rows.getLong("monthly_fee");
                    Long monthlyFee = rows.wasNull() ? null : fee;
                    return new RoomFee(rows.getLong("room_id"), rows.getString("room_code"), monthlyFee,
                            rows.getInt("occupied"));
                })
                .list();
    }

    @Override
    public boolean save(long roomId, long monthlyFee) {
        if (jdbc.sql("SELECT COUNT(*) FROM room WHERE id = ?").param(roomId).query(Integer.class).single() == 0) {
            return false;
        }
        int updated = jdbc.sql("UPDATE room_fee SET monthly_fee = ? WHERE room_id = ?").params(monthlyFee, roomId)
                .update();
        if (updated == 0) {
            jdbc.sql("INSERT INTO room_fee (room_id, monthly_fee) VALUES (?, ?)").params(roomId, monthlyFee).update();
        }
        return true;
    }

    @Override
    public List<Charge> charges(String firstDay) {
        return jdbc.sql("""
                        SELECT s.id, b.code + '-' + r.code AS room_code, f.monthly_fee
                        FROM student s JOIN room_fee f ON f.room_id = s.room_id
                        JOIN room r ON r.id = s.room_id JOIN building b ON b.id = r.building_id
                        WHERE s.contract_end >= ? ORDER BY s.id""")
                .param(Date.valueOf(firstDay))
                .query((rows, rowNumber) -> new Charge(rows.getLong("id"), rows.getString("room_code"),
                        rows.getLong("monthly_fee")))
                .list();
    }
}
