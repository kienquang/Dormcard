package vn.kma.ktx.simulator;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.kma.ktx.gateway.CardException;
import vn.kma.ktx.gateway.SimulatedCard;
import vn.kma.ktx.web.ApiException;

@RestController
@RequestMapping("/api/simulator")
@PreAuthorize("hasRole('ADMIN')")
@ConditionalOnProperty(name = "ktx.simulator.enabled", havingValue = "true")
class SimulatorController {

    enum Action {
        ISSUE, DESTROY, TOPUP, PAY, PAY_INVOICE, GATE_IN, GATE_OUT, HOLD, SKIP_AHEAD, SEND_HELD, REPLAY, TAMPER,
        BLOCK, UNBLOCK, WRONG_PIN, CHANGE_PIN, UNBLOCK_PUK, WRITE_PROFILE, READ_PROFILE
    }

    record ActionRequest(@NotNull Action action, Long studentId, @Min(1) @Max(50_000_000) Long amount,
            @Min(1) @Max(5) Integer serviceCode, Boolean violation,
            @Pattern(regexp = "[0-9]{6}") String newPin,
            @Pattern(regexp = "[0-9A-Fa-f]{16}") String cardId) {
    }

    /** ok = false khi may chu hoac the tu choi; day la ket qua binh thuong cua cac thu nghiem gian lan. */
    record Outcome(boolean ok, String code, String message, SimulatorService.State state,
            SimulatedCard.Profile profile) {
    }

    record Current(List<SimulatorService.State> cards) {
    }

    private final SimulatorService simulator;

    SimulatorController(SimulatorService simulator) {
        this.simulator = simulator;
    }

    @GetMapping
    Current current() {
        return new Current(simulator.states());
    }

    @PostMapping("/actions")
    Outcome act(@AuthenticationPrincipal Jwt token, @Valid @RequestBody ActionRequest request) {
        try {
            if (request.action() == Action.READ_PROFILE) {
                SimulatedCard.Profile profile = simulator.readProfile(request.cardId());
                return new Outcome(true, null, "Đã đọc hồ sơ từ thẻ", simulator.state(request.cardId()), profile);
            }
            String message = run(token.getSubject(), request);
            return new Outcome(true, null, message, stateAfter(request), null);
        } catch (ApiException e) {
            return new Outcome(false, e.code(), e.getMessage(), simulator.state(request.cardId()), null);
        } catch (CardException e) {
            return new Outcome(false, String.format("SW_%04X", e.statusWord()), e.getMessage(),
                    simulator.state(request.cardId()), null);
        }
    }

    /** Sau khi phat hanh thi tra ve chinh the vua phat hanh de man hinh chon ngay the do. */
    private SimulatorService.State stateAfter(ActionRequest request) {
        if (request.action() == Action.ISSUE) {
            List<SimulatorService.State> all = simulator.states();
            return all.get(all.size() - 1);
        }
        return simulator.state(request.cardId());
    }

    private String run(String actor, ActionRequest request) {
        long amount = request.amount() == null ? 10_000 : request.amount();
        boolean violation = Boolean.TRUE.equals(request.violation());
        String cardId = request.cardId();
        return switch (request.action()) {
            case ISSUE -> simulator.issue(actor, request.studentId() == null ? 0 : request.studentId());
            case DESTROY -> simulator.destroy(cardId, actor);
            case TOPUP -> simulator.topup(cardId, actor, amount);
            case PAY -> simulator.pay(cardId, actor, request.serviceCode() == null ? 5 : request.serviceCode(), amount);
            case PAY_INVOICE -> simulator.payInvoice(cardId, actor);
            case GATE_IN -> simulator.gate(cardId, actor, 1, violation);
            case GATE_OUT -> simulator.gate(cardId, actor, 2, violation);
            case HOLD -> simulator.hold(cardId, amount);
            case SKIP_AHEAD -> simulator.skipAhead(cardId, actor, amount);
            case SEND_HELD -> simulator.sendHeld(cardId, actor);
            case REPLAY -> simulator.replayLast(cardId, actor);
            case TAMPER -> simulator.tamperLast(cardId, actor);
            case BLOCK -> simulator.block(cardId, actor);
            case UNBLOCK -> simulator.unblock(cardId, actor);
            case WRONG_PIN -> simulator.wrongPin(cardId);
            case CHANGE_PIN -> simulator.changePin(cardId, request.newPin());
            case UNBLOCK_PUK -> simulator.unblockWithPuk(cardId, request.newPin() == null ? "123456" : request.newPin());
            case WRITE_PROFILE -> simulator.writeProfile(cardId);
            case READ_PROFILE -> throw new IllegalStateException("Da xu ly rieng");
        };
    }
}
