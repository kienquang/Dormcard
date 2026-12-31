package vn.kma.ktx.report;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.kma.ktx.access.AccessService;
import vn.kma.ktx.wallet.LedgerRepository;
import vn.kma.ktx.web.ApiException;

@RestController
@RequestMapping("/api/reports")
@PreAuthorize("hasRole('ADMIN')")
class ReportController {
    private static final Logger LOG = LoggerFactory.getLogger(ReportController.class);
    private static final String XLSX_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final long MAX_DAYS = 366;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
    private static final List<String> HEADER = List.of("Thời gian", "Mã thẻ", "Loại", "Dịch vụ", "Số tiền",
            "Số dư sau", "Counter", "Thiết bị");
    private static final List<String> SERVICES = List.of("Nạp ví", "Điện", "Nước", "Giặt là", "Căng tin", "Khác");

    private final SummaryRepository summaries;
    private final LedgerRepository ledger;
    private final Clock clock;

    ReportController(SummaryRepository summaries, LedgerRepository ledger, Clock clock) {
        this.summaries = summaries;
        this.ledger = ledger;
        this.clock = clock;
    }

    @GetMapping("/summary")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    SummaryRepository.Summary summary() {
        LocalDate firstOfMonth = LocalDate.now(clock.withZone(AccessService.LOCAL_ZONE)).withDayOfMonth(1);
        return summaries.summary(epochOf(firstOfMonth));
    }

    /** Ngay tinh theo gio dia phuong, gom ca ngay to. */
    @GetMapping("/transactions")
    ResponseEntity<byte[]> transactions(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam String format) {
        if (!"xlsx".equals(format)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "FORMAT_NOT_SUPPORTED", "Hiện chỉ xuất được xlsx");
        }
        long days = ChronoUnit.DAYS.between(from, to);
        if (days < 0 || days >= MAX_DAYS) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DATES", "Khoảng ngày không hợp lệ (tối đa 1 năm)");
        }
        List<List<Object>> rows = ledger.between(epochOf(from), epochOf(to.plusDays(1))).stream()
                .map(ReportController::row).toList();
        LOG.info("Xuat bao cao giao dich, from={}, to={}, rows={}", from, to, rows.size());
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(XLSX_TYPE))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("giao-dich-" + from + "-" + to + ".xlsx").build().toString())
                .body(XlsxWriter.write(HEADER, rows));
    }

    private static long epochOf(LocalDate date) {
        return date.atStartOfDay(AccessService.LOCAL_ZONE).toEpochSecond();
    }

    private static List<Object> row(LedgerRepository.Transaction txn) {
        String time = TIME.format(Instant.ofEpochSecond(txn.timestamp()).atZone(AccessService.LOCAL_ZONE));
        return List.of(time, txn.cardId(), txn.type() == 1 ? "Nạp tiền" : "Thanh toán",
                SERVICES.get(txn.serviceCode()), txn.amount(), txn.balanceAfter(), txn.counter(), txn.terminalId());
    }
}
