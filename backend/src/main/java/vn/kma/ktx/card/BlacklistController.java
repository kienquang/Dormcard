package vn.kma.ktx.card;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.kma.ktx.web.Hex;

@RestController
@RequestMapping("/api/blacklist")
@PreAuthorize("hasRole('ADMIN')")
class BlacklistController {

    record BlacklistRequest(@NotNull @Pattern(regexp = Hex.CARD_ID) String cardId,
            @NotBlank @Size(max = 200) String reason) {
    }

    private final BlacklistService blacklist;

    BlacklistController(BlacklistService blacklist) {
        this.blacklist = blacklist;
    }

    @GetMapping
    List<BlacklistRepository.Entry> list() {
        return blacklist.active();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    void add(@AuthenticationPrincipal Jwt token, @Valid @RequestBody BlacklistRequest request) {
        blacklist.add(token.getSubject(), Hex.cardId(request.cardId()), request.reason());
    }

    @DeleteMapping("/{cardId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@AuthenticationPrincipal Jwt token, @PathVariable String cardId) {
        blacklist.remove(token.getSubject(), Hex.cardId(cardId));
    }
}
