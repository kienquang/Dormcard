package vn.kma.ktx.wallet;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/security-alerts")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
class AlertController {

    record ResolveRequest(@NotBlank @Size(max = 200) String note, Boolean clearReconciliation) {
    }

    private final AlertService alerts;

    AlertController(AlertService alerts) {
        this.alerts = alerts;
    }

    @PostMapping("/{id}/resolve")
    AlertService.Resolved resolve(@AuthenticationPrincipal Jwt token, @PathVariable long id,
            @Valid @RequestBody ResolveRequest request) {
        return alerts.resolve(token.getSubject(), id, request.note(),
                Boolean.TRUE.equals(request.clearReconciliation()));
    }
}
