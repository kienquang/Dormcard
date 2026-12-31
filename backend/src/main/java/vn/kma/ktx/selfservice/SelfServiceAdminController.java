package vn.kma.ktx.selfservice;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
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
import vn.kma.ktx.web.Hex;

/** Quan tri duyet yeu cau ho tro va xac nhan tien cho lenh nap. */
@RestController
@RequestMapping("/api")
@PreAuthorize("hasRole('ADMIN')")
class SelfServiceAdminController {
    record Decision(@NotNull Boolean approve, @Size(max = 500) String response) {
    }

    private final SelfServiceService service;

    SelfServiceAdminController(SelfServiceService service) {
        this.service = service;
    }

    @GetMapping("/support-requests")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    List<SupportRequest> requests() {
        return service.requests(null);
    }

    @PostMapping("/support-requests/{id}/decision")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void decide(@AuthenticationPrincipal Jwt token, @PathVariable long id, @Valid @RequestBody Decision decision) {
        service.decide(token.getSubject(), id, decision.approve(), decision.response());
    }

    @PostMapping("/support-requests/{id}/complete")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void complete(@AuthenticationPrincipal Jwt token, @PathVariable long id) {
        service.complete(token.getSubject(), id);
    }

    @GetMapping("/topup-orders")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    List<TopupOrder> orders() {
        return service.orders(null);
    }

    @PostMapping("/cards/{cardId}/balance-transfer")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void transfer(@AuthenticationPrincipal Jwt token, @PathVariable String cardId) {
        service.transferBalance(token.getSubject(), Hex.cardId(cardId));
    }

    @PostMapping("/topup-orders/{id}/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void confirm(@AuthenticationPrincipal Jwt token, @PathVariable long id) {
        service.confirmPayment(token.getSubject(), id);
    }

    @PostMapping("/topup-orders/{id}/cancel")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancel(@AuthenticationPrincipal Jwt token, @PathVariable long id) {
        service.cancel(token.getSubject(), id);
    }
}
