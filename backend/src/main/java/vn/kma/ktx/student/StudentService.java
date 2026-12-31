package vn.kma.ktx.student;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.kma.ktx.access.AccessService;
import vn.kma.ktx.audit.AuditTrail;
import vn.kma.ktx.web.ApiException;

@Service
public class StudentService {
    private static final Logger LOG = LoggerFactory.getLogger(StudentService.class);
    /** Gioi han theo truong tren the (muc 6 cua hop dong APDU). */
    private static final int MAX_NAME_BYTES = 48;
    private static final int MAX_CLASS_BYTES = 32;
    private static final String OBJECT_TYPE = "STUDENT";

    private final StudentRepository students;
    private final AuditTrail audit;
    private final Clock clock;

    public StudentService(StudentRepository students, AuditTrail audit, Clock clock) {
        this.students = students;
        this.audit = audit;
        this.clock = clock;
    }

    public StudentPage search(String query, int page, int size) {
        StudentPage result = students.search(query == null ? "" : query.trim(), page, size);
        LOG.debug("Tim sinh vien, page={}, size={}, total={}", page, size, result.total());
        return result;
    }

    /** Sinh vien chua co phong va hop dong chua het han: nhung nguoi co the xep vao phong. */
    public StudentPage searchUnhoused(String query, int page, int size) {
        LocalDate today = LocalDate.now(clock.withZone(AccessService.LOCAL_ZONE));
        StudentPage result = students.searchUnhoused(query == null ? "" : query.trim(), today, page, size);
        LOG.debug("Tim sinh vien chua co phong, page={}, size={}, total={}", page, size, result.total());
        return result;
    }

    public Student get(long id) {
        return students.findById(id).orElseThrow(StudentService::notFound);
    }

    @Transactional
    public Student create(String actor, StudentInput input) {
        StudentInput clean = validated(input, null);
        long id = students.insert(clean);
        audit.record(actor, "CREATE_STUDENT", OBJECT_TYPE, String.valueOf(id),
                "Thêm hồ sơ sinh viên " + clean.studentCode());
        LOG.info("Da them sinh vien, studentId={}, actor={}", id, actor);
        return get(id);
    }

    @Transactional
    public Student update(String actor, long id, StudentInput input) {
        if (!students.existsById(id)) {
            throw notFound();
        }
        StudentInput clean = validated(input, id);
        students.update(id, clean);
        audit.record(actor, "UPDATE_STUDENT", OBJECT_TYPE, String.valueOf(id),
                "Cập nhật hồ sơ sinh viên " + clean.studentCode());
        LOG.info("Da cap nhat sinh vien, studentId={}, actor={}", id, actor);
        return get(id);
    }

    private StudentInput validated(StudentInput input, Long id) {
        String code = input.studentCode().trim().toUpperCase(Locale.ROOT);
        String fullName = input.fullName().trim();
        String className = input.className() == null || input.className().isBlank() ? null : input.className().trim();
        if (bytes(fullName) > MAX_NAME_BYTES) {
            throw invalid("NAME_TOO_LONG", "Họ tên tối đa 48 byte");
        }
        if (className != null && bytes(className) > MAX_CLASS_BYTES) {
            throw invalid("CLASS_TOO_LONG", "Tên lớp tối đa 32 byte");
        }
        if (!input.dateOfBirth().isBefore(LocalDate.now(clock))
                || !input.contractEnd().isAfter(input.dateOfBirth())) {
            throw invalid("INVALID_DATES", "Ngày sinh hoặc hạn hợp đồng không hợp lệ");
        }
        if (input.roomId() != null) {
            requireFreePlace(input.roomId(), id);
        }
        if (students.codeTaken(code, id)) {
            LOG.warn("Trung ma sinh vien");
            throw new ApiException(HttpStatus.CONFLICT, "STUDENT_CODE_TAKEN", "Mã sinh viên đã tồn tại");
        }
        return new StudentInput(code, fullName, input.dateOfBirth(), className, input.roomId(), input.contractEnd());
    }

    private void requireFreePlace(long roomId, Long studentId) {
        int free = students.freePlaces(roomId, studentId)
                .orElseThrow(() -> invalid("ROOM_NOT_FOUND", "Không có phòng này"));
        if (free <= 0) {
            throw invalid("ROOM_FULL", "Phòng đã đủ người");
        }
    }

    private static int bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8).length;
    }

    private static ApiException invalid(String code, String message) {
        LOG.warn("Ho so sinh vien khong hop le, code={}", code);
        return new ApiException(HttpStatus.BAD_REQUEST, code, message);
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "STUDENT_NOT_FOUND", "Không tìm thấy sinh viên");
    }
}
