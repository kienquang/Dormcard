package vn.kma.ktx.dormitory;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcDormitoryRepository implements DormitoryRepository {
    private static final String SELECT_BUILDING = "SELECT id, code, name FROM building ";
    private static final String SELECT_ROOM = """
            SELECT r.id, r.building_id, b.code AS building_code, r.code, r.capacity,
                   (SELECT COUNT(*) FROM student s WHERE s.room_id = r.id) AS occupied
            FROM room r JOIN building b ON b.id = r.building_id
            """;

    private final JdbcClient jdbc;

    JdbcDormitoryRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Building> buildings() {
        return jdbc.sql(SELECT_BUILDING + "ORDER BY code").query(JdbcDormitoryRepository::building).list();
    }

    @Override
    public Optional<Building> findBuilding(long id) {
        return jdbc.sql(SELECT_BUILDING + "WHERE id = ?").param(id).query(JdbcDormitoryRepository::building)
                .optional();
    }

    @Override
    public boolean buildingCodeTaken(String code, Long excludedId) {
        return count("SELECT COUNT(*) FROM building WHERE code = ? AND id <> ?", code, orZero(excludedId)) > 0;
    }

    @Override
    public int occupantsOfBuilding(long buildingId) {
        return count("SELECT COUNT(*) FROM student s JOIN room r ON r.id = s.room_id WHERE r.building_id = ?",
                buildingId);
    }

    @Override
    public long insertBuilding(BuildingInput input) {
        return jdbc.sql("INSERT INTO building (code, name) OUTPUT INSERTED.id VALUES (?, ?)")
                .params(input.code(), input.name()).query(Long.class).single();
    }

    @Override
    public void updateBuilding(long id, BuildingInput input) {
        jdbc.sql("UPDATE building SET code = ?, name = ? WHERE id = ?")
                .params(input.code(), input.name(), id).update();
    }

    @Override
    public List<Room> rooms(Long buildingId) {
        String order = " ORDER BY b.code, r.code";
        var statement = buildingId == null
                ? jdbc.sql(SELECT_ROOM + order)
                : jdbc.sql(SELECT_ROOM + " WHERE r.building_id = ?" + order).param(buildingId);
        return statement.query(JdbcDormitoryRepository::room).list();
    }

    @Override
    public Optional<Room> findRoom(long id) {
        return jdbc.sql(SELECT_ROOM + " WHERE r.id = ?").param(id).query(JdbcDormitoryRepository::room).optional();
    }

    @Override
    public boolean roomCodeTaken(long buildingId, String code, Long excludedId) {
        return count("SELECT COUNT(*) FROM room WHERE building_id = ? AND code = ? AND id <> ?", buildingId, code,
                orZero(excludedId)) > 0;
    }

    @Override
    public long insertRoom(RoomInput input) {
        return jdbc.sql("INSERT INTO room (building_id, code, capacity) OUTPUT INSERTED.id VALUES (?, ?, ?)")
                .params(input.buildingId(), input.code(), input.capacity()).query(Long.class).single();
    }

    @Override
    public void updateRoom(long id, RoomInput input) {
        jdbc.sql("UPDATE room SET building_id = ?, code = ?, capacity = ? WHERE id = ?")
                .params(input.buildingId(), input.code(), input.capacity(), id).update();
    }

    private int count(String sql, Object... params) {
        return jdbc.sql(sql).params(params).query(Integer.class).single();
    }

    private static long orZero(Long id) {
        return id == null ? 0L : id;
    }

    private static Building building(ResultSet rows, int rowNumber) throws SQLException {
        return new Building(rows.getLong("id"), rows.getString("code"), rows.getString("name"));
    }

    private static Room room(ResultSet rows, int rowNumber) throws SQLException {
        return new Room(rows.getLong("id"), rows.getLong("building_id"), rows.getString("building_code"),
                rows.getString("code"), rows.getInt("capacity"), rows.getInt("occupied"));
    }
}
