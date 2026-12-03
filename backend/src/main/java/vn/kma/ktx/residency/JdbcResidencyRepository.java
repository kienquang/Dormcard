package vn.kma.ktx.residency;

import java.sql.Date;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcResidencyRepository implements ResidencyRepository {
    private final JdbcClient jdbc;

    JdbcResidencyRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Event> history(long studentId) {
        return jdbc.sql("""
                        SELECT e.id, e.type, fb.code + '-' + fr.code AS from_room, tb.code + '-' + tr.code AS to_room,
                               e.old_end, e.new_end, e.note, e.created_by, e.created_at
                        FROM residency_event e
                        LEFT JOIN room fr ON fr.id = e.from_room_id LEFT JOIN building fb ON fb.id = fr.building_id
                        LEFT JOIN room tr ON tr.id = e.to_room_id LEFT JOIN building tb ON tb.id = tr.building_id
                        WHERE e.student_id = ? ORDER BY e.id DESC""")
                .param(studentId)
                .query((rows, rowNumber) -> new Event(rows.getLong("id"), Type.valueOf(rows.getString("type")),
                        rows.getString("from_room"), rows.getString("to_room"),
                        rows.getDate("old_end").toLocalDate(), rows.getDate("new_end").toLocalDate(),
                        rows.getString("note"), rows.getString("created_by"),
                        rows.getObject("created_at", LocalDateTime.class).toInstant(ZoneOffset.UTC)))
                .list();
    }

    @Override
    public void add(NewEvent event) {
        jdbc.sql("""
                        INSERT INTO residency_event
                            (student_id, type, from_room_id, to_room_id, old_end, new_end, note, created_by)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?)""")
                .params(event.studentId(), event.type().name(), event.fromRoomId(), event.toRoomId(),
                        Date.valueOf(event.oldEnd()), Date.valueOf(event.newEnd()), event.note(), event.createdBy())
                .update();
    }
}
