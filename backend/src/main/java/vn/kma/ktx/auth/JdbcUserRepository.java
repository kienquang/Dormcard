package vn.kma.ktx.auth;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcUserRepository implements UserRepository {
    private static final String SELECT =
            "SELECT id, username, password_hash, role, student_id, must_change_password, disabled FROM app_user ";

    private final JdbcClient jdbc;

    JdbcUserRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<UserAccount> findByUsername(String username) {
        return jdbc.sql(SELECT + "WHERE username = ?").param(username).query(JdbcUserRepository::map).optional();
    }

    @Override
    public Optional<UserAccount> findById(long id) {
        return jdbc.sql(SELECT + "WHERE id = ?").param(id).query(JdbcUserRepository::map).optional();
    }

    @Override
    public boolean existsWithRole(Role role) {
        return jdbc.sql("SELECT COUNT(*) FROM app_user WHERE role = ?").param(role.name())
                .query(Integer.class).single() > 0;
    }

    @Override
    public long insert(String username, String passwordHash, Role role, Long studentId, boolean mustChangePassword) {
        return jdbc.sql("""
                        INSERT INTO app_user (username, password_hash, role, student_id, must_change_password)
                        OUTPUT INSERTED.id VALUES (?, ?, ?, ?, ?)""")
                .params(username, passwordHash, role.name(), studentId, mustChangePassword)
                .query(Long.class).single();
    }

    @Override
    public void updatePassword(long userId, String passwordHash, boolean mustChangePassword) {
        jdbc.sql("UPDATE app_user SET password_hash = ?, must_change_password = ? WHERE id = ?")
                .params(passwordHash, mustChangePassword, userId).update();
    }

    @Override
    public List<UserSummary> list(Long studentId) {
        String sql = """
                SELECT u.id, u.username, u.role, u.student_id, s.student_code, s.full_name,
                       u.must_change_password, u.disabled
                FROM app_user u LEFT JOIN student s ON s.id = u.student_id
                """;
        var statement = studentId == null
                ? jdbc.sql(sql + " ORDER BY u.username")
                : jdbc.sql(sql + " WHERE u.student_id = ?").param(studentId);
        return statement.query(JdbcUserRepository::mapSummary).list();
    }

    @Override
    public void updateRole(long userId, Role role) {
        jdbc.sql("UPDATE app_user SET role = ? WHERE id = ?").params(role.name(), userId).update();
    }

    @Override
    public void setDisabled(long userId, boolean disabled) {
        jdbc.sql("UPDATE app_user SET disabled = ? WHERE id = ?").params(disabled, userId).update();
    }

    @Override
    public List<Long> lockActiveAdminIds() {
        return jdbc.sql("SELECT id FROM app_user WITH (UPDLOCK, HOLDLOCK) WHERE role = 'ADMIN' AND disabled = 0")
                .query(Long.class).list();
    }

    private static UserSummary mapSummary(ResultSet rows, int rowNumber) throws SQLException {
        long linked = rows.getLong("student_id");
        Long student = rows.wasNull() ? null : linked;
        return new UserSummary(rows.getLong("id"), rows.getString("username"), Role.valueOf(rows.getString("role")),
                student, rows.getString("student_code"), rows.getString("full_name"),
                rows.getBoolean("must_change_password"), rows.getBoolean("disabled"));
    }

    private static UserAccount map(ResultSet rows, int rowNumber) throws SQLException {
        long studentId = rows.getLong("student_id");
        Long student = rows.wasNull() ? null : studentId;
        return new UserAccount(rows.getLong("id"), rows.getString("username"), rows.getString("password_hash"),
                Role.valueOf(rows.getString("role")), student, rows.getBoolean("must_change_password"),
                rows.getBoolean("disabled"));
    }
}
