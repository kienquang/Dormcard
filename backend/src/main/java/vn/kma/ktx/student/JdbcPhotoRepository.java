package vn.kma.ktx.student;

import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcPhotoRepository implements PhotoRepository {
    private final JdbcClient jdbc;

    JdbcPhotoRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<byte[]> find(long studentId) {
        return jdbc.sql("SELECT content FROM student_photo WHERE student_id = ?").param(studentId)
                .query((rows, rowNumber) -> rows.getBytes("content")).optional();
    }

    @Override
    public void save(long studentId, byte[] jpeg) {
        int updated = jdbc.sql(
                        "UPDATE student_photo SET content = ?, updated_at = SYSUTCDATETIME() WHERE student_id = ?")
                .params(jpeg, studentId).update();
        if (updated == 0) {
            jdbc.sql("INSERT INTO student_photo (student_id, content) VALUES (?, ?)").params(studentId, jpeg).update();
        }
    }
}
