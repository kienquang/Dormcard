package vn.kma.ktx.billing;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/billing-periods")
@PreAuthorize("hasRole('ADMIN')")
class PeriodBillingController {
    private static final String PERIOD = "\\d{4}-(0[1-9]|1[0-2])";

    record GenerateRequest(@NotNull @Pattern(regexp = PERIOD) String period,
            @Size(min = 1, max = 20) String roomCode) {
    }

    record NoticeRequest(@NotNull @Pattern(regexp = PERIOD) String period,
            @NotEmpty @Size(max = 2000) List<@NotNull Long> studentIds) {
    }

    record Sent(int sent) {
    }

    private final PeriodBillingService service;
    private final NoticeService notices;

    PeriodBillingController(PeriodBillingService service, NoticeService notices) {
        this.service = service;
        this.notices = notices;
    }

    @GetMapping("/notices")
    List<NoticeRepository.Notice> notices(@RequestParam @Pattern(regexp = PERIOD) String period) {
        return notices.list(period);
    }

    @PostMapping("/notices")
    @ResponseStatus(HttpStatus.CREATED)
    Sent sendNotices(@AuthenticationPrincipal Jwt token, @Valid @RequestBody NoticeRequest request) {
        return new Sent(notices.send(token.getSubject(), request.period(), request.studentIds()));
    }

    @GetMapping("/preview")
    PeriodBillingService.Preview preview(@RequestParam @Pattern(regexp = PERIOD) String period) {
        return service.preview(period);
    }

    @PostMapping("/generate")
    @ResponseStatus(HttpStatus.CREATED)
    PeriodBillingService.Generated generate(@AuthenticationPrincipal Jwt token,
            @Valid @RequestBody GenerateRequest request) {
        return service.generate(token.getSubject(), request.period(), request.roomCode());
    }
}
