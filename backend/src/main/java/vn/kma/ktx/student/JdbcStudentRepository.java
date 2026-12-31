package vn.kma.ktx.student;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcStudentRepository implements StudentRepository {
    private static final String SELECT = """
            SELECT s.id, s.student_code, s.full_name, s.date_of_birth, s.class_name, s.room_id,
                   r.code AS room_code, b.code AS building_code, s.contract_end
            FROM student s
            LEFT JOIN room r ON r.id = s.room_id
            LEFT JOIN building b ON b.id = r.building_id
            """;
    /** student_code khong NULL nen tu khoa rong ('%%') lay ca ho so chua co lop. */
    private static final String MATCHES = " WHERE (s.student_code LIKE ? OR s.full_name LIKE ? OR s.class_name LIKE ?)";

    private final JdbcClient jdbc;

    JdbcStudentRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public StudentPage search(String query, int page, int size) {
        String pattern = "%" + escapeLike(query) + "%";
        long total = jdbc.sql("SELECT COUNT(*) FROM student s" + MATCHES)
                .params(pattern, pattern, pattern).query(Long.class).single();
        List<Student> items = jdbc.sql(SELECT + MATCHES + " ORDER BY s.student_code OFFSET ? ROWS FETCH NEXT ? ROWS ONLY")
                .params(pattern, pattern, pattern, (long) page * size, size)
                .query(JdbcStudentRepository::map).list();
        return new StudentPage(items, total);
    }

    @Override
    public StudentPage searchUnhoused(String query, LocalDate notBefore, int page, int size) {
        String pattern = "%" + escapeLike(query) + "%";
        String where = MATCHES + " AND s.room_id IS NULL AND s.contract_end >= ?";
        long total = jdbc.sql("SELECT COUNT(*) FROM student s" + where)
                .params(pattern, pattern, pattern, notBefore).query(Long.class).single();
        List<Student> items = jdbc.sql(SELECT + where + " ORDER BY s.student_code OFFSET ? ROWS FETCH NEXT ? ROWS ONLY")
                .params(pattern, pattern, pattern, notBefore, (long) page * size, size)
                .query(JdbcStudentRepository::map).list();
        return new StudentPage(items, total);
    }

    @Override
    public Optional<Student> findById(long id) {
        return jdbc.sql(SELECT + " WHERE s.id = ?").param(id).query(JdbcStudentRepository::map).optional();
    }

    @Override
    public boolean existsById(long id) {
        return count("SELECT COUNT(*) FROM student WHERE id = ?", id) > 0;
    }

    @Override
    public boolean codeTaken(String studentCode, Long excludedId) {
        return count("SELECT COUNT(*) FROM student WHERE student_code = ? AND id <> ?", studentCode,
                excludedId == null ? 0L : excludedId) > 0;
    }

    @Override
    public OptionalInt freePlaces(long roomId, Long excludedId) {
        return jdbc.sql("""
                        SELECT r.capacity - (SELECT COUNT(*) FROM student s WHERE s.room_id = r.id AND s.id <> ?)
                        FROM room r WITH (UPDLOCK, HOLDLOCK) WHERE r.id = ?""")
                .params(excludedId == null ? 0L : excludedId, roomId)
                .query(Integer.class).optional().map(OptionalInt::of).orElseGet(OptionalInt::empty);
    }

    @Override
    public long insert(StudentInput input) {
        return jdbc.sql("""
                        INSERT INTO student (student_code, full_name, date_of_birth, class_name, room_id, contract_end)
                        OUTPUT INSERTED.id VALUES (?, ?, ?, ?, ?, ?)""")
                .params(input.studentCode(), input.fullName(), Date.valueOf(input.dateOfBirth()), input.className(),
                        input.roomId(), Date.valueOf(input.contractEnd()))
                .query(Long.class).single();
    }

    @Override
    public void update(long id, StudentInput input) {
        jdbc.sql("""
                        UPDATE student SET student_code = ?, full_name = ?, date_of_birth = ?, class_name = ?,
                            room_id = ?, contract_end = ? WHERE id = ?""")
                .params(input.studentCode(), input.fullName(), Date.valueOf(input.dateOfBirth()), input.className(),
                        input.roomId(), Date.valueOf(input.contractEnd()), id)
                .update();
    }

    private int count(String sql, Object... params) {
        return jdbc.sql(sql).params(params).query(Integer.class).single();
    }

    /** Ky tu dac biet cua LIKE trong SQL Server duoc hieu theo nghia den. */
    private static String escapeLike(String query) {
        return query.replace("[", "[[]").replace("%", "[%]").replace("_", "[_]");
    }

    private static Student map(ResultSet rows, int rowNumber) throws SQLException {
        long roomId = rows.getLong("room_id");
        Long room = rows.wasNull() ? null : roomId;
        return new Student(rows.getLong("id"), rows.getString("student_code"), rows.getString("full_name"),
                rows.getDate("date_of_birth").toLocalDate(), rows.getString("class_name"), room,
                rows.getString("room_code"), rows.getString("building_code"),
                rows.getDate("contract_end").toLocalDate());
    }
}
