package vn.kma.ktx.residency;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/students/{studentId}/residency")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
class ResidencyController {

    record Request(@NotNull ResidencyRepository.Type type, Long roomId, LocalDate contractEnd,
            @Size(max = 200) String note) {
    }

    private final ResidencyService residency;

    ResidencyController(ResidencyService residency) {
        this.residency = residency;
    }

    @GetMapping
    List<ResidencyRepository.Event> history(@PathVariable long studentId) {
        return residency.history(studentId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    void apply(@AuthenticationPrincipal Jwt token, @PathVariable long studentId,
            @Valid @RequestBody Request request) {
        residency.apply(token.getSubject(), studentId, request.type(), request.roomId(), request.contractEnd(),
                request.note());
    }
}
