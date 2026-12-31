package vn.kma.ktx.me;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.kma.ktx.access.AccessRepository;
import vn.kma.ktx.auth.AuthService;
import vn.kma.ktx.billing.BillingRepository;
import vn.kma.ktx.billing.InvoiceDetailRepository;
import vn.kma.ktx.billing.InvoiceView;
import vn.kma.ktx.billing.NoticeRepository;
import vn.kma.ktx.card.BlacklistService;
import vn.kma.ktx.card.Card;
import vn.kma.ktx.card.CardService;
import vn.kma.ktx.student.PhotoService;
import vn.kma.ktx.student.Student;
import vn.kma.ktx.student.StudentService;
import vn.kma.ktx.wallet.LedgerRepository;
import vn.kma.ktx.web.ApiException;
import vn.kma.ktx.web.Hex;
import vn.kma.ktx.web.PageResult;

/** Du lieu cua chinh sinh vien dang dang nhap: ma sinh vien lay tu tai khoan, khong nhan tu client. */
@RestController
@RequestMapping("/api/me")
@PreAuthorize("hasRole('STUDENT')")
class MeController {
    private final AuthService auth;
    private final StudentService students;
    private final CardService cards;
    private final LedgerRepository ledger;
    private final AccessRepository access;
    private final BillingRepository billing;
    private final BlacklistService blacklist;
    private final PhotoService photos;
    private final InvoiceDetailRepository invoiceDetails;
    private final NoticeRepository notices;

    MeController(AuthService auth, StudentService students, CardService cards, LedgerRepository ledger,
            AccessRepository access, BillingRepository billing, BlacklistService blacklist,
            PhotoService photos, InvoiceDetailRepository invoiceDetails,
            NoticeRepository notices) {
        this.auth = auth;
        this.students = students;
        this.cards = cards;
        this.ledger = ledger;
        this.access = access;
        this.billing = billing;
        this.blacklist = blacklist;
        this.photos = photos;
        this.invoiceDetails = invoiceDetails;
        this.notices = notices;
    }

    @GetMapping("/profile")
    Student profile(@AuthenticationPrincipal Jwt token) {
        return students.get(studentId(token));
    }

    @GetMapping(value = "/photo", produces = org.springframework.http.MediaType.IMAGE_JPEG_VALUE)
    byte[] photo(@AuthenticationPrincipal Jwt token) {
        return photos.get(studentId(token));
    }

    @GetMapping("/cards")
    List<Card.View> myCards(@AuthenticationPrincipal Jwt token) {
        return cards.list(studentId(token));
    }

    @GetMapping("/transactions")
    PageResult<LedgerRepository.Transaction> transactions(@AuthenticationPrincipal Jwt token,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(PageResult.MAX_SIZE) int size) {
        return ledger.page(null, studentId(token), page, size);
    }

    @GetMapping("/access-logs")
    PageResult<AccessRepository.Event> accessLogs(@AuthenticationPrincipal Jwt token,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(PageResult.MAX_SIZE) int size) {
        return access.page(null, studentId(token), false, page, size);
    }

    @GetMapping("/invoices")
    List<InvoiceView> invoices(@AuthenticationPrincipal Jwt token) {
        long studentId = studentId(token);
        return InvoiceView.of(billing.invoices(null, false, studentId), invoiceDetails.find(studentId));
    }

    @GetMapping("/notices")
    List<NoticeRepository.Notice> myNotices(@AuthenticationPrincipal Jwt token) {
        return notices.byStudent(studentId(token));
    }

    @PostMapping("/cards/{cardId}/report-lost")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reportLost(@AuthenticationPrincipal Jwt token, @PathVariable String cardId) {
        blacklist.reportLost(token.getSubject(), Hex.cardId(cardId));
    }

    private long studentId(Jwt token) {
        Long studentId = auth.requireUser(token.getSubject()).studentId();
        if (studentId == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Tài khoản không gắn hồ sơ sinh viên");
        }
        return studentId;
    }
}
