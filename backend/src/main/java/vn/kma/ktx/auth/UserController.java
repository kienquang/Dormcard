package vn.kma.ktx.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
@PreAuthorize("hasRole('ADMIN')")
class UserController {
    record CreateUserRequest(@NotBlank @Size(max = 64) String username, @NotNull Role role, Long studentId) {
    }

    record UpdateUserRequest(Boolean disabled, Boolean resetPassword, Role role) {
    }

    record CreatedUser(AuthController.UserView user, String temporaryPassword) {
        static CreatedUser of(UserAdminService.Result result) {
            return new CreatedUser(AuthController.UserView.of(result.user()), result.temporaryPassword());
        }
    }

    private final UserAdminService users;

    UserController(UserAdminService users) {
        this.users = users;
    }

    @GetMapping
    List<UserSummary> list(@RequestParam(required = false) Long studentId) {
        return users.list(studentId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    CreatedUser create(@AuthenticationPrincipal Jwt token, @Valid @RequestBody CreateUserRequest request) {
        return CreatedUser.of(users.create(token.getSubject(), request.username(), request.role(),
                request.studentId()));
    }

    @PatchMapping("/{id}")
    CreatedUser update(@AuthenticationPrincipal Jwt token, @PathVariable long id,
            @RequestBody UpdateUserRequest request) {
        return CreatedUser.of(users.update(token.getSubject(), id, request.disabled(),
                Boolean.TRUE.equals(request.resetPassword()), request.role()));
    }
}
