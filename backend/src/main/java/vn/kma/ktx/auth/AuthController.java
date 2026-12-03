package vn.kma.ktx.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
class AuthController {
    private static final int MAX_USERNAME = 64;
    private static final int MAX_PASSWORD = 72;
    private static final int MAX_TOKEN = 128;

    record LoginRequest(@NotBlank @Size(max = MAX_USERNAME) String username,
            @NotBlank @Size(max = MAX_PASSWORD) String password) {
    }

    record RefreshRequest(@NotBlank @Size(max = MAX_TOKEN) String refreshToken) {
    }

    record ChangePasswordRequest(@NotBlank @Size(max = MAX_PASSWORD) String oldPassword,
            @NotBlank @Size(max = MAX_PASSWORD) String newPassword) {
    }

    record UserView(long id, String username, Role role, Long studentId, boolean mustChangePassword,
            boolean disabled) {
        static UserView of(UserAccount user) {
            return new UserView(user.id(), user.username(), user.role(), user.studentId(), user.mustChangePassword(),
                    user.disabled());
        }
    }

    record TokenPair(String accessToken, String refreshToken, long expiresIn, UserView user) {
        static TokenPair of(Session session) {
            return new TokenPair(session.accessToken(), session.refreshToken(), session.expiresIn(),
                    UserView.of(session.user()));
        }
    }

    private final AuthService auth;

    AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/login")
    TokenPair login(@Valid @RequestBody LoginRequest request) {
        return TokenPair.of(auth.login(request.username(), request.password()));
    }

    @PostMapping("/refresh")
    TokenPair refresh(@Valid @RequestBody RefreshRequest request) {
        return TokenPair.of(auth.refresh(request.refreshToken()));
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@AuthenticationPrincipal Jwt token, @Valid @RequestBody RefreshRequest request) {
        auth.logout(token.getSubject(), request.refreshToken());
    }

    @GetMapping("/me")
    UserView me(@AuthenticationPrincipal Jwt token) {
        return UserView.of(auth.requireUser(token.getSubject()));
    }

    @PostMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changePassword(@AuthenticationPrincipal Jwt token, @Valid @RequestBody ChangePasswordRequest request) {
        auth.changePassword(token.getSubject(), request.oldPassword(), request.newPassword());
    }
}
