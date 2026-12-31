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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
class BillingController {
    private static final String PERIOD = "\\d{4}-(0[1-9]|1[0-2])";
    private static final String KIND = "ELECTRIC|WATER";
    private static final long MAX_READING = 1_000_000_000L;
    private static final long MAX_PRICE = 1_000_000L;

    record ReadingRequest(@NotNull Long roomId, @NotNull @Pattern(regexp = KIND) String kind,
            @NotNull @Pattern(regexp = PERIOD) String period, @NotNull @Min(0) @Max(MAX_READING) Long reading) {
    }

    record TariffRequest(@NotNull @Pattern(regexp = KIND) String kind,
            @NotNull @Min(1) @Max(MAX_PRICE) Long unitPrice, @NotNull @Pattern(regexp = PERIOD) String validFrom) {
    }

    record GenerateRequest(@NotNull @Pattern(regexp = PERIOD) String period) {
    }

    private final BillingService service;
    private final BillingRepository billing;
    private final InvoiceDetailRepository details;

    BillingController(BillingService service, BillingRepository billing, InvoiceDetailRepository details) {
        this.service = service;
        this.billing = billing;
        this.details = details;
    }

    @GetMapping("/meter-readings")
    @PreAuthorize("hasAnyRole('ADMIN', 'CASHIER')")
    List<BillingRepository.MeterReading> readings(
            @RequestParam(required = false) @Pattern(regexp = PERIOD) String period) {
        return billing.readings(period);
    }

    @PostMapping("/meter-readings")
    @PreAuthorize("hasAnyRole('ADMIN', 'CASHIER')")
    @ResponseStatus(HttpStatus.CREATED)
    void addReading(@AuthenticationPrincipal Jwt token, @Valid @RequestBody ReadingRequest request) {
        service.addReading(token.getSubject(), request.roomId(), request.kind(), request.period(), request.reading());
    }

    @GetMapping("/tariffs")
    @PreAuthorize("hasAnyRole('ADMIN', 'CASHIER')")
    List<BillingRepository.Tariff> tariffs() {
        return billing.tariffs();
    }

    @PostMapping("/tariffs")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    void addTariff(@AuthenticationPrincipal Jwt token, @Valid @RequestBody TariffRequest request) {
        service.addTariff(token.getSubject(),
                new BillingRepository.Tariff(request.kind(), request.unitPrice(), request.validFrom()));
    }

    @GetMapping("/invoices")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'CASHIER')")
    List<InvoiceView> invoices(@RequestParam(required = false) @Pattern(regexp = PERIOD) String period,
            @RequestParam(defaultValue = "false") boolean unpaidOnly,
            @RequestParam(required = false) Long studentId) {
        return InvoiceView.of(billing.invoices(period, unpaidOnly, studentId), details.find(studentId));
    }

    @PostMapping("/invoices/generate")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    BillingService.Generated generate(@AuthenticationPrincipal Jwt token,
            @Valid @RequestBody GenerateRequest request) {
        return service.generate(token.getSubject(), request.period());
    }
}
