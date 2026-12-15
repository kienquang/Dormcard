package vn.kma.ktx.dormitory;

import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.kma.ktx.audit.AuditTrail;
import vn.kma.ktx.web.ApiException;

/** Toa nha va phong. Ma toa, ma phong da co nguoi o thi khong doi duoc vi da (se) duoc ghi tren the. */
@Service
public class DormitoryService {
    private static final Logger LOG = LoggerFactory.getLogger(DormitoryService.class);

    private final DormitoryRepository dormitory;
    private final AuditTrail audit;

    public DormitoryService(DormitoryRepository dormitory, AuditTrail audit) {
        this.dormitory = dormitory;
        this.audit = audit;
    }

    public List<Building> buildings() {
        return dormitory.buildings();
    }

    public List<Room> rooms(Long buildingId) {
        List<Room> rooms = dormitory.rooms(buildingId);
        LOG.debug("Liet ke phong, buildingId={}, count={}", buildingId, rooms.size());
        return rooms;
    }

    @Transactional
    public Building createBuilding(String actor, BuildingInput input) {
        BuildingInput clean = clean(input);
        requireFreeBuildingCode(clean.code(), null);
        long id = dormitory.insertBuilding(clean);
        record(actor, "CREATE_BUILDING", "BUILDING", id, "Thêm tòa " + clean.code());
        return requireBuilding(id);
    }

    @Transactional
    public Building updateBuilding(String actor, long id, BuildingInput input) {
        Building current = requireBuilding(id);
        BuildingInput clean = clean(input);
        if (!current.code().equals(clean.code()) && dormitory.occupantsOfBuilding(id) > 0) {
            throw rejected(HttpStatus.CONFLICT, "BUILDING_OCCUPIED", "Tòa đang có người ở, không đổi mã");
        }
        requireFreeBuildingCode(clean.code(), id);
        dormitory.updateBuilding(id, clean);
        record(actor, "UPDATE_BUILDING", "BUILDING", id, "Cập nhật tòa " + clean.code());
        return requireBuilding(id);
    }

    @Transactional
    public Room createRoom(String actor, RoomInput input) {
        requireBuilding(input.buildingId());
        RoomInput clean = clean(input);
        requireFreeRoomCode(clean, null);
        long id = dormitory.insertRoom(clean);
        record(actor, "CREATE_ROOM", "ROOM", id, "Thêm phòng " + clean.code());
        return requireRoom(id);
    }

    @Transactional
    public Room updateRoom(String actor, long id, RoomInput input) {
        Room current = requireRoom(id);
        requireBuilding(input.buildingId());
        RoomInput clean = clean(input);
        boolean moved = current.buildingId() != clean.buildingId() || !current.code().equals(clean.code());
        if (moved && current.occupied() > 0) {
            throw rejected(HttpStatus.CONFLICT, "ROOM_OCCUPIED", "Phòng đang có người ở, không đổi tòa hoặc mã");
        }
        if (clean.capacity() < current.occupied()) {
            throw rejected(HttpStatus.CONFLICT, "CAPACITY_BELOW_OCCUPIED", "Sức chứa nhỏ hơn số người đang ở");
        }
        requireFreeRoomCode(clean, id);
        dormitory.updateRoom(id, clean);
        record(actor, "UPDATE_ROOM", "ROOM", id, "Cập nhật phòng " + clean.code());
        return requireRoom(id);
    }

    private void record(String actor, String action, String type, long id, String description) {
        audit.record(actor, action, type, String.valueOf(id), description);
        LOG.info("{} thanh cong, id={}, actor={}", action, id, actor);
    }

    private static BuildingInput clean(BuildingInput input) {
        return new BuildingInput(code(input.code()), input.name().trim());
    }

    private static RoomInput clean(RoomInput input) {
        return new RoomInput(input.buildingId(), code(input.code()), input.capacity());
    }

    private static String code(String raw) {
        return raw.trim().toUpperCase(Locale.ROOT);
    }

    private void requireFreeBuildingCode(String code, Long excludedId) {
        if (dormitory.buildingCodeTaken(code, excludedId)) {
            throw rejected(HttpStatus.CONFLICT, "BUILDING_CODE_TAKEN", "Mã tòa đã tồn tại");
        }
    }

    private void requireFreeRoomCode(RoomInput input, Long excludedId) {
        if (dormitory.roomCodeTaken(input.buildingId(), input.code(), excludedId)) {
            throw rejected(HttpStatus.CONFLICT, "ROOM_CODE_TAKEN", "Tòa này đã có phòng cùng mã");
        }
    }

    private Building requireBuilding(long id) {
        return dormitory.findBuilding(id)
                .orElseThrow(() -> rejected(HttpStatus.NOT_FOUND, "BUILDING_NOT_FOUND", "Không tìm thấy tòa"));
    }

    private Room requireRoom(long id) {
        return dormitory.findRoom(id)
                .orElseThrow(() -> rejected(HttpStatus.NOT_FOUND, "ROOM_NOT_FOUND", "Không tìm thấy phòng"));
    }

    private static ApiException rejected(HttpStatus status, String code, String message) {
        LOG.warn("Tu choi thao tac toa/phong, code={}", code);
        return new ApiException(status, code, message);
    }
}
