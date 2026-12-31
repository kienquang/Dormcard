package vn.kma.ktx.dormitory;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
class DormitoryController {
    private final DormitoryService dormitory;

    DormitoryController(DormitoryService dormitory) {
        this.dormitory = dormitory;
    }

    @GetMapping("/buildings")
    List<Building> buildings() {
        return dormitory.buildings();
    }

    @PostMapping("/buildings")
    @ResponseStatus(HttpStatus.CREATED)
    Building createBuilding(@AuthenticationPrincipal Jwt token, @Valid @RequestBody BuildingInput input) {
        return dormitory.createBuilding(token.getSubject(), input);
    }

    @PutMapping("/buildings/{id}")
    Building updateBuilding(@AuthenticationPrincipal Jwt token, @PathVariable long id,
            @Valid @RequestBody BuildingInput input) {
        return dormitory.updateBuilding(token.getSubject(), id, input);
    }

    @GetMapping("/rooms")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'CASHIER')")
    List<Room> rooms(@RequestParam(required = false) Long buildingId) {
        return dormitory.rooms(buildingId);
    }

    @PostMapping("/rooms")
    @ResponseStatus(HttpStatus.CREATED)
    Room createRoom(@AuthenticationPrincipal Jwt token, @Valid @RequestBody RoomInput input) {
        return dormitory.createRoom(token.getSubject(), input);
    }

    @PutMapping("/rooms/{id}")
    Room updateRoom(@AuthenticationPrincipal Jwt token, @PathVariable long id,
            @Valid @RequestBody RoomInput input) {
        return dormitory.updateRoom(token.getSubject(), id, input);
    }
}
