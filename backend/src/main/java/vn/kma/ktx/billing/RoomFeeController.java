package vn.kma.ktx.billing;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/room-fees")
@PreAuthorize("hasRole('ADMIN')")
class RoomFeeController {
    private static final long MAX_MONEY = 50_000_000L;

    record FeeRequest(@NotNull @Min(1) @Max(MAX_MONEY) Long monthlyFee) {
    }

    record GenerateRequest(@NotNull @Pattern(regexp = "\\d{4}-(0[1-9]|1[0-2])") String period) {
    }

    record Generated(int created) {
    }

    private final RoomFeeService fees;

    RoomFeeController(RoomFeeService fees) {
        this.fees = fees;
    }

    @GetMapping
    List<RoomFeeRepository.RoomFee> list() {
        return fees.list();
    }

    @PutMapping("/{roomId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void set(@AuthenticationPrincipal Jwt token, @PathVariable long roomId, @Valid @RequestBody FeeRequest request) {
        fees.setFee(token.getSubject(), roomId, request.monthlyFee());
    }

    @PostMapping("/generate")
    @ResponseStatus(HttpStatus.CREATED)
    Generated generate(@AuthenticationPrincipal Jwt token, @Valid @RequestBody GenerateRequest request) {
        return new Generated(fees.generate(token.getSubject(), request.period()));
    }
}
