package vn.kma.ktx.dormitory;

import java.util.List;
import java.util.Optional;

public interface DormitoryRepository {
    List<Building> buildings();

    Optional<Building> findBuilding(long id);

    /** true neu ma toa da thuoc toa khac excludedId (null khi them moi). */
    boolean buildingCodeTaken(String code, Long excludedId);

    /** So sinh vien dang o trong cac phong cua toa. */
    int occupantsOfBuilding(long buildingId);

    long insertBuilding(BuildingInput input);

    void updateBuilding(long id, BuildingInput input);

    /** buildingId null thi lay moi phong. */
    List<Room> rooms(Long buildingId);

    Optional<Room> findRoom(long id);

    boolean roomCodeTaken(long buildingId, String code, Long excludedId);

    long insertRoom(RoomInput input);

    void updateRoom(long id, RoomInput input);
}
