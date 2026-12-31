package vn.kma.ktx.access;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.kma.ktx.web.Hex;
import vn.kma.ktx.web.PageResult;

@RestController
@RequestMapping("/api")
class AccessController {
    private static final Logger LOG = LoggerFactory.getLogger(AccessController.class);
    private static final long MAX_UINT = 0xFFFF_FFFFL;

    record EventRequest(@NotNull @Pattern(regexp = Hex.CARD_ID) String cardId,
            @NotNull @Min(1) @Max(2) Integer direction,
            @NotNull @Min(0) @Max(1) Integer result,
            @NotNull @Min(0) @Max(65535) Integer sequence,
            @NotNull @Min(0) @Max(MAX_UINT) Long timestamp,
            @NotNull @Min(1) @Max(MAX_UINT) Long gateId) {
    }

    private final AccessService service;
    private final AccessRepository access;

    AccessController(AccessService service, AccessRepository access) {
        this.service = service;
        this.access = access;
    }

    @GetMapping("/gate/cards/{cardId}")
    @PreAuthorize("hasRole('MANAGER')")
    AccessService.GateCheck check(@PathVariable String cardId) {
        return service.check(Hex.cardId(cardId));
    }

    @PostMapping("/access-logs")
    @PreAuthorize("hasRole('MANAGER')")
    @ResponseStatus(HttpStatus.CREATED)
    void record(@AuthenticationPrincipal Jwt token, @Valid @RequestBody EventRequest request) {
        service.record(token.getSubject(), new AccessRepository.Event(request.cardId(), request.direction(),
                request.result(), request.sequence(), request.timestamp(), request.gateId()));
    }

    /** Luot quet moi nhat cua moi the, de biet sinh vien dang o trong hay ngoai ky tuc xa. */
    @GetMapping("/access-logs/presence")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    List<AccessRepository.Presence> presence() {
        LOG.debug("Doc trang thai vao ra moi nhat cua cac the");
        return access.latestPerCard();
    }

    @GetMapping("/access-logs")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    PageResult<AccessRepository.Event> list(@RequestParam(required = false) String cardId,
            @RequestParam(required = false) Long studentId,
            @RequestParam(defaultValue = "false") boolean violationOnly,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(PageResult.MAX_SIZE) int size) {
        return access.page(cardId == null ? null : Hex.cardId(cardId), studentId, violationOnly, page, size);
    }
}
