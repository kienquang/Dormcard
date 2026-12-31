package vn.kma.ktx.card;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.kma.ktx.web.ApiException;
import vn.kma.ktx.web.Hex;

@RestController
@RequestMapping("/api/card-stock")
@PreAuthorize("hasRole('ADMIN')")
class CardStockController {
    private static final Logger LOG = LoggerFactory.getLogger(CardStockController.class);
    private static final int MAX_BATCH = 500;

    record Available(int available) {
    }

    record AssignRequest(@NotNull @NotEmpty @Size(max = MAX_BATCH) List<@NotNull Long> studentIds) {
    }

    /** Ket qua tung sinh vien: mot nguoi loi (da co the, kho het) khong lam hong ca lo. */
    record AssignResult(long studentId, boolean ok, String cardId, String code, String message) {
    }

    private final CardStockService stock;
    private final ApplicationEventPublisher events;

    CardStockController(CardStockService stock, ApplicationEventPublisher events) {
        this.stock = stock;
        this.events = events;
    }

    @GetMapping
    Available available() {
        return new Available(stock.available());
    }

    @PostMapping("/assign")
    List<AssignResult> assign(@AuthenticationPrincipal Jwt token, @Valid @RequestBody AssignRequest request) {
        LOG.debug("Gan the tu kho, soSinhVien={}", request.studentIds().size());
        List<AssignResult> results = new ArrayList<>();
        for (Long studentId : request.studentIds()) {
            results.add(assignOne(token.getSubject(), studentId));
        }
        LOG.info("Gan the tu kho xong, actor={}, yeuCau={}, thanhCong={}", token.getSubject(), results.size(),
                results.stream().filter(AssignResult::ok).count());
        return results;
    }

    private AssignResult assignOne(String actor, long studentId) {
        try {
            String cardId = Hex.of(stock.assign(actor, studentId));
            events.publishEvent(new CardAssigned(cardId, studentId));
            return new AssignResult(studentId, true, cardId, null, null);
        } catch (ApiException e) {
            LOG.warn("Khong gan duoc the, studentId={}, code={}", studentId, e.code());
            return new AssignResult(studentId, false, null, e.code(), e.getMessage());
        }
    }
}
