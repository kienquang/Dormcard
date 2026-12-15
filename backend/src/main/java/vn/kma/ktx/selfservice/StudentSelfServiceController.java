package vn.kma.ktx.selfservice;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.kma.ktx.auth.AuthService;
import vn.kma.ktx.web.ApiException;

/** Phan sinh vien tu thao tac. May chu xac dinh sinh vien tu tai khoan, khong nhan ma sinh vien tu client. */
@RestController
@RequestMapping("/api/me")
@PreAuthorize("hasRole('STUDENT')")
class StudentSelfServiceController {
    record NewRequest(
            @NotNull @Pattern(regexp = "REISSUE_CARD|UNLOCK_PIN|CHANGE_ROOM|EXTEND_CONTRACT|UPDATE_PROFILE|OTHER")
            String type, @NotBlank @Size(max = 500) String note) {
    }

    record NewOrder(@NotNull @Min(10_000) @Max(10_000_000) Long amount) {
    }

    record Created(long id) {
    }

    private final AuthService auth;
    private final SelfServiceService service;

    StudentSelfServiceController(AuthService auth, SelfServiceService service) {
        this.auth = auth;
        this.service = service;
    }

    @GetMapping("/requests")
    List<SupportRequest> requests(@AuthenticationPrincipal Jwt token) {
        return service.requests(studentId(token));
    }

    @PostMapping("/requests")
    @ResponseStatus(HttpStatus.CREATED)
    Created createRequest(@AuthenticationPrincipal Jwt token, @Valid @RequestBody NewRequest request) {
        return new Created(
                service.createRequest(token.getSubject(), studentId(token), request.type(), request.note()));
    }

    @GetMapping("/topup-orders")
    List<TopupOrder> orders(@AuthenticationPrincipal Jwt token) {
        return service.orders(studentId(token));
    }

    @PostMapping("/topup-orders")
    @ResponseStatus(HttpStatus.CREATED)
    Created createOrder(@AuthenticationPrincipal Jwt token, @Valid @RequestBody NewOrder order) {
        return new Created(service.createOrder(token.getSubject(), studentId(token), order.amount()));
    }

    @PostMapping("/topup-orders/{id}/cancel")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancelOrder(@AuthenticationPrincipal Jwt token, @PathVariable long id) {
        service.cancelOwnOrder(token.getSubject(), studentId(token), id);
    }

    private long studentId(Jwt token) {
        Long studentId = auth.requireUser(token.getSubject()).studentId();
        if (studentId == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Tài khoản không gắn hồ sơ sinh viên");
        }
        return studentId;
    }
}
