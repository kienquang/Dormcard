package vn.kma.ktx.card;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.kma.ktx.audit.AuditTrail;
import vn.kma.ktx.auth.TokenService;
import vn.kma.ktx.crypto.CardKeys;
import vn.kma.ktx.web.ApiException;
import vn.kma.ktx.web.Hex;

@RestController
@RequestMapping("/api/terminals")
class TerminalController {
    private static final Logger LOG = LoggerFactory.getLogger(TerminalController.class);
    private static final long MAX_TERMINAL_ID = 0xFFFF_FFFFL;

    record TerminalRequest(@NotNull @Min(1) @Max(MAX_TERMINAL_ID) Long terminalId,
            @NotNull @Min(1) @Max(2) Integer type, @NotBlank @Size(max = 100) String name, Boolean active) {
    }

    /** Khoa rieng cua thiet bi (giao thuc P2); thiet bi tu tinh bang chung xac thuc cho tung the. */
    record TerminalKeyResponse(String key) {
    }

    private final TerminalRepository terminals;
    private final CardKeys keys;
    private final AuditTrail audit;

    TerminalController(TerminalRepository terminals, CardKeys keys, AuditTrail audit) {
        this.terminals = terminals;
        this.keys = keys;
        this.audit = audit;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'CASHIER')")
    List<TerminalRepository.Terminal> list() {
        return terminals.list();
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    TerminalRepository.Terminal register(@AuthenticationPrincipal Jwt token,
            @Valid @RequestBody TerminalRequest request) {
        if (terminals.find(request.terminalId()).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "TERMINAL_EXISTS", "Mã thiết bị đã tồn tại");
        }
        var terminal = new TerminalRepository.Terminal(request.terminalId(), request.type(), request.name().trim(),
                !Boolean.FALSE.equals(request.active()));
        terminals.insert(terminal);
        audit.record(token.getSubject(), "REGISTER_TERMINAL", "TERMINAL", String.valueOf(terminal.terminalId()),
                "Đăng ký thiết bị đầu cuối loại " + terminal.type());
        LOG.info("Da dang ky thiet bi, terminalId={}, actor={}", terminal.terminalId(), token.getSubject());
        return terminal;
    }

    /** Cap khoa thiet bi: quan ly chi nhan khoa cua thiet bi cong, thu ngan chi nhan khoa cua thiet bi thu phi. */
    @PostMapping("/{terminalId}/key")
    @PreAuthorize("hasAnyRole('MANAGER', 'CASHIER')")
    TerminalKeyResponse key(@AuthenticationPrincipal Jwt token, @PathVariable long terminalId) {
        String role = token.getClaimAsString(TokenService.CLAIM_ROLE);
        int expected = "MANAGER".equals(role) ? TerminalRepository.GATE : TerminalRepository.CASHIER;
        var terminal = terminals.find(terminalId).orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "TERMINAL_NOT_FOUND", "Không tìm thấy thiết bị"));
        if (!terminal.is(expected)) {
            LOG.warn("Cap khoa thiet bi sai vai tro, terminalId={}, role={}", terminalId, role);
            throw new ApiException(HttpStatus.FORBIDDEN, "TERMINAL_NOT_ALLOWED", "Thiết bị không dành cho vai trò này");
        }
        LOG.info("Da cap khoa thiet bi, terminalId={}", terminalId);
        return new TerminalKeyResponse(Hex.of(keys.terminalKey(terminalId, terminal.type())));
    }
}
