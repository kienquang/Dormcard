package vn.kma.ktx.simulator;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import java.util.function.Supplier;
import dorm.card.StatusWords;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.kma.ktx.audit.AuditTrail;
import vn.kma.ktx.gateway.CardException;
import vn.kma.ktx.gateway.CardUnreachableException;
import vn.kma.ktx.gateway.SimulatedCard;
import vn.kma.ktx.web.ApiException;

/**
 * Đầu đọc thẻ mà màn Thẻ dùng để làm việc với chip: cấp thẻ, nạp tiền, đổi PIN, mở khóa PUK, ghi hồ sơ và ảnh, quẹt thẻ.
 * Màn hình chỉ biết "đầu đọc"; đầu đọc là đầu đọc PC/SC cấu hình ở ktx.simulator.pcsc-reader.
 */
@RestController
@RequestMapping("/api/reader")
@PreAuthorize("hasRole('ADMIN')")
@ConditionalOnProperty(name = "ktx.simulator.enabled", havingValue = "true")
class CardReaderController {
    private static final Logger LOG = LoggerFactory.getLogger(CardReaderController.class);
    private static final String CARD_ID_PATTERN = "[0-9A-Fa-f]{16}";

    record IssueRequest(@NotNull Long studentId) {
    }

    record TopupRequest(@NotNull @Min(1) @Max(50_000_000) Long amount) {
    }

    record PinRequest(@NotNull @Pattern(regexp = "[0-9]{6}") String newPin) {
    }

    record ScanRequest(@NotNull @Pattern(regexp = "[0-9]{6}") String pin) {
        /** Không để PIN lọt vào log. */
        @Override
        public String toString() {
            return "ScanRequest[pin=***]";
        }
    }

    record ScanResponse(boolean ok, String code, String message, CardScanService.Scan scan) {
    }

    record GateRequest(@NotNull @Min(1) @Max(2) Integer direction) {
    }

    /** Danh sách thẻ đang có trên đầu đọc, để màn Thẻ biết thẻ nào thao tác được. */
    record Present(List<String> cardIds, String reader) {
    }

    /** Đầu đọc đang giữ chip trắng hay chưa; code là mã lý do khi chưa. */
    record BlankCheck(boolean blank, String code, String message) {
    }

    private final SimulatorService simulator;
    private final AuditTrail audit;
    private final CardScanService scans;

    CardReaderController(SimulatorService simulator, AuditTrail audit, CardScanService scans) {
        this.simulator = simulator;
        this.audit = audit;
        this.scans = scans;
    }

    @GetMapping
    Present present() {
        return new Present(simulator.states().stream().map(SimulatorService.State::cardId).toList(),
                simulator.readerName());
    }

    /** Chỉ đọc, không đổi gì trên chip: dùng để biết đã đặt thẻ trắng vào đầu đọc chưa. */
    @GetMapping("/blank")
    BlankCheck blank() {
        try {
            simulator.requireBlankCard();
            return new BlankCheck(true, null, null);
        } catch (ApiException e) {
            return new BlankCheck(false, e.code(), e.getMessage());
        }
    }

    @GetMapping("/cards/{cardId}")
    SimulatorService.State state(@PathVariable String cardId) {
        SimulatorService.State state = simulator.state(requireCardId(cardId));
        if (state == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "READER_NO_CARD", "Thẻ không có trên đầu đọc");
        }
        return state;
    }

    @PostMapping("/issue")
    SimulatorController.Outcome issue(@AuthenticationPrincipal Jwt token, @Valid @RequestBody IssueRequest request) {
        LOG.debug("Doc dau doc: cap the, studentId={}", request.studentId());
        return attempt(() -> {
            String message = simulator.issue(token.getSubject(), request.studentId());
            List<SimulatorService.State> all = simulator.states();
            return outcome(message, all.get(all.size() - 1));
        });
    }

    /** Ghi chip vao kho the (chua gan sinh vien); buoc gan lam o man Sinh vien. */
    @PostMapping("/stock")
    SimulatorController.Outcome issueStock(@AuthenticationPrincipal Jwt token) {
        LOG.debug("Dau doc: ghi chip vao kho the");
        return attempt(() -> outcome(simulator.issueStock(token.getSubject()), null));
    }

    @PostMapping("/cards/{cardId}/topup")
    SimulatorController.Outcome topup(@AuthenticationPrincipal Jwt token, @PathVariable String cardId,
            @Valid @RequestBody TopupRequest request) {
        String id = requireCardId(cardId);
        LOG.debug("Dau doc: nap tien, cardId={}, amount={}", id, request.amount());
        return attempt(id, () -> outcome(simulator.topup(id, token.getSubject(), request.amount()),
                simulator.state(id)));
    }

    @PostMapping("/cards/{cardId}/pin")
    SimulatorController.Outcome changePin(@AuthenticationPrincipal Jwt token, @PathVariable String cardId,
            @Valid @RequestBody PinRequest request) {
        String id = requireCardId(cardId);
        return attempt(id, () -> changed(token, id, "CHANGE_CARD_PIN", simulator.changePin(id, request.newPin())));
    }

    @PostMapping("/cards/{cardId}/unlock")
    SimulatorController.Outcome unlock(@AuthenticationPrincipal Jwt token, @PathVariable String cardId,
            @Valid @RequestBody PinRequest request) {
        String id = requireCardId(cardId);
        return attempt(id,
                () -> changed(token, id, "UNBLOCK_CARD_PIN", simulator.unblockWithPuk(id, request.newPin())));
    }

    /** Quẹt thẻ: PIN sai hay thẻ khóa PIN là kết quả nghiệp vụ (ok = false), không phải lỗi hệ thống. */
    @PostMapping("/cards/{cardId}/scan")
    ScanResponse scan(@AuthenticationPrincipal Jwt token, @PathVariable String cardId,
            @Valid @RequestBody ScanRequest request) {
        String id = requireCardId(cardId);
        try {
            return new ScanResponse(true, null, "Đã đọc thẻ", scans.scan(token.getSubject(), id, request.pin()));
        } catch (ApiException e) {
            LOG.warn("Quet the bi tu choi, cardId={}, code={}", id, e.code());
            return new ScanResponse(false, e.code(), e.getMessage(), null);
        } catch (CardException e) {
            String code = String.format("SW_%04X", e.statusWord());
            LOG.warn("The tu choi khi quet, cardId={}, code={}", id, code);
            return new ScanResponse(false, code, StatusWords.pinTriesRemaining(e.statusWord())
                    .stream().mapToObj(left -> left == 0 ? "PIN sai, thẻ đã khóa PIN" : "PIN sai, còn " + left + " lần thử")
                    .findFirst().orElse(e.getMessage()), null);
        }
    }

    /** Cổng đã ghi AuditLog trong AccessService. */
    @PostMapping("/cards/{cardId}/gate")
    SimulatorController.Outcome gate(@AuthenticationPrincipal Jwt token, @PathVariable String cardId,
            @Valid @RequestBody GateRequest request) {
        String id = requireCardId(cardId);
        return attempt(id, () -> outcome(simulator.gate(id, token.getSubject(), request.direction(), false),
                simulator.state(id)));
    }

    @PostMapping("/cards/{cardId}/pay-invoice")
    SimulatorController.Outcome payInvoice(@AuthenticationPrincipal Jwt token, @PathVariable String cardId) {
        String id = requireCardId(cardId);
        return attempt(id, () -> outcome(simulator.payInvoice(id, token.getSubject()), simulator.state(id)));
    }

    /** Thu hồi thẻ: kết thúc thẻ trên máy chủ và bỏ thẻ khỏi đầu đọc để sinh viên nhận thẻ khác. */
    @PostMapping("/cards/{cardId}/terminate")
    SimulatorController.Outcome terminate(@AuthenticationPrincipal Jwt token, @PathVariable String cardId) {
        String id = requireCardId(cardId);
        LOG.debug("Dau doc: thu hoi the, cardId={}", id);
        return attempt(id, () -> outcome(simulator.destroy(id, token.getSubject()), null));
    }

    @PostMapping("/cards/{cardId}/profile/write")
    SimulatorController.Outcome writeProfile(@AuthenticationPrincipal Jwt token, @PathVariable String cardId) {
        String id = requireCardId(cardId);
        return attempt(id, () -> changed(token, id, "WRITE_CARD_PROFILE", simulator.writeProfile(id)));
    }

    @PostMapping(value = "/cards/{cardId}/photo", consumes = MediaType.IMAGE_JPEG_VALUE)
    SimulatorController.Outcome writePhoto(@AuthenticationPrincipal Jwt token, @PathVariable String cardId,
            @RequestBody byte[] jpeg) {
        String id = requireCardId(cardId);
        LOG.debug("Dau doc: ghi anh, cardId={}, bytes={}", id, jpeg.length);
        return attempt(id, () -> changed(token, id, "WRITE_CARD_PHOTO", simulator.writePhoto(id, jpeg)));
    }

    @GetMapping(value = "/cards/{cardId}/photo", produces = MediaType.IMAGE_JPEG_VALUE)
    byte[] readPhoto(@PathVariable String cardId) {
        String id = requireCardId(cardId);
        byte[] jpeg;
        try {
            jpeg = simulator.readPhoto(id);
        } catch (CardException e) {
            LOG.warn("The tu choi doc anh, cardId={}, sw={}", id, String.format("%04X", e.statusWord()));
            throw new ApiException(HttpStatus.CONFLICT, String.format("SW_%04X", e.statusWord()), e.getMessage());
        }
        if (jpeg.length == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CARD_PHOTO_NOT_FOUND", "Thẻ chưa có ảnh");
        }
        return jpeg;
    }

    /** Ghi AuditLog sau khi chip đã nhận thay đổi, rồi trả trạng thái mới. Không ghi PIN hay nội dung ảnh. */
    private SimulatorController.Outcome changed(Jwt token, String cardId, String action, String message) {
        audit.record(token.getSubject(), action, "CARD", cardId, message);
        LOG.info("Dau doc: {} thanh cong, cardId={}, actor={}", action, cardId, token.getSubject());
        return outcome(message, simulator.state(cardId));
    }

    private static SimulatorController.Outcome outcome(String message, SimulatorService.State state) {
        return new SimulatorController.Outcome(true, null, message, state, null);
    }

    private SimulatorController.Outcome attempt(Supplier<SimulatorController.Outcome> action) {
        return attempt(null, action);
    }

    /** ok = false khi máy chủ hoặc thẻ từ chối (ví dụ PIN bị khóa); đây là kết quả nghiệp vụ, không phải lỗi hệ thống. */
    private SimulatorController.Outcome attempt(String cardId, Supplier<SimulatorController.Outcome> action) {
        try {
            return action.get();
        } catch (ApiException e) {
            LOG.warn("Dau doc tu choi, cardId={}, code={}", cardId, e.code());
            return new SimulatorController.Outcome(false, e.code(), e.getMessage(), stateOrNull(cardId), null);
        } catch (CardException e) {
            String code = String.format("SW_%04X", e.statusWord());
            LOG.warn("The tu choi, cardId={}, code={}", cardId, code);
            return new SimulatorController.Outcome(false, code, e.getMessage(), stateOrNull(cardId), null);
        } catch (CardUnreachableException e) {
            LOG.warn("Mat ket noi voi the, cardId={}", cardId, e);
            return new SimulatorController.Outcome(false, "READER_NOT_READY", e.getMessage(), null, null);
        }
    }

    private SimulatorService.State stateOrNull(String cardId) {
        return cardId == null ? null : simulator.state(cardId);
    }

    private static String requireCardId(String cardId) {
        if (cardId == null || !cardId.matches(CARD_ID_PATTERN)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "Mã thẻ phải gồm 16 ký tự hex");
        }
        return cardId;
    }
}
