package vn.kma.ktx.card;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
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
import vn.kma.ktx.web.Hex;

@RestController
@RequestMapping("/api/cards")
@PreAuthorize("hasRole('ADMIN')")
class CardController {

    record IssuanceRequest(@NotNull Long studentId, @NotNull @Pattern(regexp = Hex.CARD_ID) String cardId) {
    }

    record PublicKeyRequest(@NotNull @Pattern(regexp = Hex.RSA_BLOCK) String modulus,
            @NotNull @Pattern(regexp = "[0-9A-Fa-f]{6}") String exponent) {
    }

    record CertificateResponse(String certificate) {
    }

    record StateRequest(@NotNull @Min(1) @Max(3) Integer state, @Size(max = 200) String reason) {
    }

    record ChallengeRequest(@NotNull @Pattern(regexp = Hex.CHALLENGE) String challenge) {
    }

    record ChallengeResponse(String response) {
    }

    private final CardService cards;

    CardController(CardService cards) {
        this.cards = cards;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'CASHIER')")
    List<Card.View> list(@RequestParam(required = false) Long studentId) {
        return cards.list(studentId);
    }

    @GetMapping("/{cardId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'CASHIER')")
    Card.View get(@PathVariable String cardId) {
        return cards.require(Hex.cardId(cardId)).view();
    }

    @PostMapping("/issuance")
    @ResponseStatus(HttpStatus.CREATED)
    CardService.IssuanceKeys issue(@AuthenticationPrincipal Jwt token, @Valid @RequestBody IssuanceRequest request) {
        return cards.startIssuance(token.getSubject(), request.studentId(), Hex.cardId(request.cardId()));
    }

    @PostMapping("/{cardId}/certificate")
    CertificateResponse certificate(@AuthenticationPrincipal Jwt token, @PathVariable String cardId,
            @Valid @RequestBody PublicKeyRequest request) {
        return new CertificateResponse(Hex.of(cards.signCertificate(token.getSubject(), Hex.cardId(cardId),
                Hex.bytes(request.modulus()), Hex.bytes(request.exponent()))));
    }

    @PutMapping("/{cardId}/state")
    Card.View state(@AuthenticationPrincipal Jwt token, @PathVariable String cardId,
            @Valid @RequestBody StateRequest request) {
        return cards.setState(token.getSubject(), Hex.cardId(cardId), request.state(), request.reason());
    }

    @PostMapping("/{cardId}/admin-auth")
    ChallengeResponse adminAuth(@AuthenticationPrincipal Jwt token, @PathVariable String cardId,
            @Valid @RequestBody ChallengeRequest request) {
        return new ChallengeResponse(Hex.of(cards.adminResponse(token.getSubject(), Hex.cardId(cardId),
                Hex.bytes(request.challenge()))));
    }
}
