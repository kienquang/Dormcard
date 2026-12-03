package vn.kma.ktx.card;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcTerminalRepository implements TerminalRepository {
    private static final String SELECT = "SELECT terminal_id, type, name, active FROM terminal ";

    private final JdbcClient jdbc;

    JdbcTerminalRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Terminal> list() {
        return jdbc.sql(SELECT + "ORDER BY terminal_id").query(JdbcTerminalRepository::map).list();
    }

    @Override
    public Optional<Terminal> find(long terminalId) {
        return jdbc.sql(SELECT + "WHERE terminal_id = ?").param(terminalId).query(JdbcTerminalRepository::map)
                .optional();
    }

    @Override
    public void insert(Terminal terminal) {
        jdbc.sql("INSERT INTO terminal (terminal_id, type, name, active) VALUES (?, ?, ?, ?)")
                .params(terminal.terminalId(), terminal.type(), terminal.name(), terminal.active()).update();
    }

    private static Terminal map(ResultSet rows, int rowNumber) throws SQLException {
        return new Terminal(rows.getLong("terminal_id"), rows.getInt("type"), rows.getString("name"),
                rows.getBoolean("active"));
    }
}
