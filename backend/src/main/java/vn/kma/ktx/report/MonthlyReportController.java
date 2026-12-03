package vn.kma.ktx.report;

import jakarta.validation.constraints.Pattern;
import java.time.YearMonth;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.kma.ktx.access.AccessService;

@RestController
@RequestMapping("/api/reports")
@PreAuthorize("hasRole('ADMIN')")
class MonthlyReportController {
    private static final Logger LOG = LoggerFactory.getLogger(MonthlyReportController.class);

    private final MonthlyReportRepository reports;

    MonthlyReportController(MonthlyReportRepository reports) {
        this.reports = reports;
    }

    @GetMapping("/monthly")
    MonthlyReportRepository.Monthly monthly(
            @RequestParam @Pattern(regexp = "\\d{4}-(0[1-9]|1[0-2])") String period) {
        YearMonth month = YearMonth.parse(period);
        LOG.debug("Lap bao cao thang, period={}", period);
        return reports.monthly(period, startOf(month), startOf(month.plusMonths(1)));
    }

    private static long startOf(YearMonth month) {
        return month.atDay(1).atStartOfDay(AccessService.LOCAL_ZONE).toEpochSecond();
    }
}
