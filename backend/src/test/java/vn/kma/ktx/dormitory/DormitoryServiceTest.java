package vn.kma.ktx.dormitory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import vn.kma.ktx.audit.AuditTrail;
import vn.kma.ktx.web.ApiException;

class DormitoryServiceTest {
    private final DormitoryRepository repository = mock(DormitoryRepository.class);
    private final AuditTrail audit = mock(AuditTrail.class);
    private final DormitoryService service = new DormitoryService(repository, audit);

    @BeforeEach
    void setUp() {
        when(repository.findBuilding(1)).thenReturn(Optional.of(new Building(1, "A1", "Toa A1")));
        when(repository.findRoom(5)).thenReturn(Optional.of(new Room(5, 1, "A1", "101", 8, 3)));
    }

    private static String code(Runnable action) {
        return assertThrows(ApiException.class, action::run).code();
    }

    @Test
    void should_store_building_code_in_upper_case() {
        when(repository.insertBuilding(new BuildingInput("A1", "Toa A1"))).thenReturn(1L);

        assertEquals("A1", service.createBuilding("admin", new BuildingInput(" a1 ", " Toa A1 ")).code());
    }

    @Test
    void should_reject_duplicate_building_code() {
        when(repository.buildingCodeTaken("A1", null)).thenReturn(true);

        assertEquals("BUILDING_CODE_TAKEN",
                code(() -> service.createBuilding("admin", new BuildingInput("A1", "x"))));
        verify(repository, never()).insertBuilding(any());
    }

    @Test
    void should_not_rename_an_occupied_room() {
        assertEquals("ROOM_OCCUPIED", code(() -> service.updateRoom("admin", 5, new RoomInput(1L, "102", 8))));
    }

    @Test
    void should_not_shrink_capacity_below_occupants() {
        assertEquals("CAPACITY_BELOW_OCCUPIED",
                code(() -> service.updateRoom("admin", 5, new RoomInput(1L, "101", 2))));
    }

    @Test
    void should_allow_capacity_equal_to_occupants() {
        service.updateRoom("admin", 5, new RoomInput(1L, "101", 3));

        verify(repository).updateRoom(5, new RoomInput(1L, "101", 3));
    }

    @Test
    void should_not_rename_an_occupied_building() {
        when(repository.occupantsOfBuilding(1)).thenReturn(1);

        assertEquals("BUILDING_OCCUPIED",
                code(() -> service.updateBuilding("admin", 1, new BuildingInput("B1", "x"))));
    }

    @Test
    void should_reject_room_in_unknown_building() {
        assertEquals("BUILDING_NOT_FOUND", code(() -> service.createRoom("admin", new RoomInput(9L, "101", 4))));
    }
}
