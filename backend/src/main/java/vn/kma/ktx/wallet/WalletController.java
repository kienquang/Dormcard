package vn.kma.ktx.wallet;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.kma.ktx.receipt.Receipt;
import vn.kma.ktx.receipt.ReceiptType;
import vn.kma.ktx.web.Hex;
import vn.kma.ktx.web.PageResult;

@RestController
@RequestMapping("/api")
class WalletController {
    private static final long MAX_UINT = 0xFFFF_FFFFL;
    private static final long MAX_MONEY = 50_000_000L;

    record TopupTokenRequest(@NotNull @Min(1) @Max(MAX_MONEY) Long amount,
            @NotNull @Min(1) @Max(MAX_UINT) Long terminalId) {
    }

    record ReceiptRequest(@NotNull @Min(1) @Max(2) Integer type,
            @NotNull @Pattern(regexp = Hex.CARD_ID) String cardId,
            @NotNull @Min(1) @Max(MAX_UINT) Long counter,
            @NotNull @Min(1) @Max(MAX_MONEY) Long amount,
            @NotNull @Min(0) @Max(5) Integer serviceCode,
            @NotNull @Min(0) @Max(MAX_UINT) Long timestamp,
            @NotNull @Min(0) @Max(MAX_UINT) Long terminalId,
            @NotNull @Min(0) @Max(MAX_MONEY) Long balanceAfter,
            @NotNull @Pattern(regexp = Hex.RSA_BLOCK) String signature,
            Long invoiceId) {

        Receipt toReceipt() {
            return new Receipt(type == 1 ? ReceiptType.TOPUP : ReceiptType.PAY, Hex.bytes(cardId), counter, amount,
                    serviceCode, timestamp, terminalId, balanceAfter, Hex.bytes(signature));
        }
    }

    private final LedgerService service;
    private final LedgerRepository ledger;

    WalletController(LedgerService service, LedgerRepository ledger) {
        this.service = service;
        this.ledger = ledger;
    }

    @PostMapping("/cards/{cardId}/topup-tokens")
    @PreAuthorize("hasRole('CASHIER')")
    @ResponseStatus(HttpStatus.CREATED)
    LedgerService.TopupToken topupToken(@AuthenticationPrincipal Jwt token, @PathVariable String cardId,
            @Valid @RequestBody TopupTokenRequest request) {
        return service.topupToken(token.getSubject(), Hex.cardId(cardId), request.amount(),
                request.terminalId());
    }

    @PostMapping("/transactions")
    @PreAuthorize("hasRole('CASHIER')")
    @ResponseStatus(HttpStatus.CREATED)
    LedgerRepository.Transaction submit(@AuthenticationPrincipal Jwt token,
            @Valid @RequestBody ReceiptRequest request) {
        return service.submit(token.getSubject(), request.toReceipt(), request.invoiceId());
    }

    @GetMapping("/transactions")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'CASHIER')")
    PageResult<LedgerRepository.Transaction> list(@RequestParam(required = false) String cardId,
            @RequestParam(required = false) Long studentId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(PageResult.MAX_SIZE) int size) {
        return ledger.page(cardId == null ? null : Hex.cardId(cardId), studentId, page, size);
    }

    @GetMapping("/security-alerts")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    List<LedgerRepository.Alert> alerts() {
        return ledger.openAlerts();
    }
}
