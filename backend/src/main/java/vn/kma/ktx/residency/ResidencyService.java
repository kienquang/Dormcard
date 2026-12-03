package vn.kma.ktx.residency;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.kma.ktx.access.AccessService;
import vn.kma.ktx.audit.AuditTrail;
import vn.kma.ktx.student.Student;
import vn.kma.ktx.student.StudentInput;
import vn.kma.ktx.student.StudentRepository;
import vn.kma.ktx.web.ApiException;

/** Vong doi noi tru. Moi thay doi cap nhat ho so va ghi mot dong lich su trong cung giao dich. */
@Service
public class ResidencyService {
    private static final Logger LOG = LoggerFactory.getLogger(ResidencyService.class);

    private final StudentRepository students;
    private final ResidencyRepository residency;
    private final AuditTrail audit;
    private final Clock clock;

    public ResidencyService(StudentRepository students, ResidencyRepository residency, AuditTrail audit, Clock clock) {
        this.students = students;
        this.residency = residency;
        this.audit = audit;
        this.clock = clock;
    }

    public List<ResidencyRepository.Event> history(long studentId) {
        require(studentId);
        return residency.history(studentId);
    }

    /**
     * CHECK_IN: chua co phong, can roomId. TRANSFER: dang co phong, roomId khac. RENEW: contractEnd muon hon han hien
     * tai. CHECK_OUT: dang co phong; bo phong va dat han la hom qua de cong chan ngay.
     */
    @Transactional
    public void apply(String actor, long studentId, ResidencyRepository.Type type, Long roomId,
            LocalDate contractEnd, String note) {
        Student student = require(studentId);
        LocalDate today = LocalDate.now(clock.withZone(AccessService.LOCAL_ZONE));
        Long newRoom = student.roomId();
        LocalDate newEnd = student.contractEnd();
        switch (type) {
            case CHECK_IN -> {
                if (student.roomId() != null) {
                    throw rejected("ALREADY_IN_ROOM", "Sinh viên đang ở một phòng, hãy dùng chuyển phòng");
                }
                newRoom = requireFreeRoom(roomId, studentId);
                newEnd = contractEnd == null ? student.contractEnd() : contractEnd;
                if (newEnd.isBefore(today)) {
                    throw rejected("CONTRACT_END_PAST", "Hạn hợp đồng phải từ hôm nay trở đi");
                }
            }
            case TRANSFER -> {
                requireRoom(student);
                if (student.roomId().equals(roomId)) {
                    throw rejected("SAME_ROOM", "Sinh viên đang ở chính phòng này");
                }
                newRoom = requireFreeRoom(roomId, studentId);
            }
            case RENEW -> {
                if (contractEnd == null || !contractEnd.isAfter(student.contractEnd()) || contractEnd.isBefore(today)) {
                    throw rejected("INVALID_RENEWAL", "Hạn mới phải muộn hơn hạn hiện tại và chưa qua");
                }
                newEnd = contractEnd;
            }
            case CHECK_OUT -> {
                requireRoom(student);
                newRoom = null;
                LocalDate yesterday = today.minusDays(1);
                newEnd = student.contractEnd().isBefore(yesterday) ? student.contractEnd() : yesterday;
            }
        }
        students.update(studentId, new StudentInput(student.studentCode(), student.fullName(), student.dateOfBirth(),
                student.className(), newRoom, newEnd));
        String text = note == null || note.isBlank() ? null : note.trim();
        residency.add(new ResidencyRepository.NewEvent(studentId, type, student.roomId(), newRoom,
                student.contractEnd(), newEnd, text, actor));
        audit.record(actor, "RESIDENCY_" + type, "STUDENT", String.valueOf(studentId),
                "Nội trú " + student.studentCode() + ": " + type);
        LOG.info("Cap nhat noi tru, studentId={}, type={}, actor={}", studentId, type, actor);
    }

    private long requireFreeRoom(Long roomId, long studentId) {
        if (roomId == null) {
            throw rejected("ROOM_REQUIRED", "Phải chọn phòng");
        }
        int free = students.freePlaces(roomId, studentId)
                .orElseThrow(() -> rejected("ROOM_NOT_FOUND", "Không có phòng này"));
        if (free <= 0) {
            throw rejected("ROOM_FULL", "Phòng đã đủ người");
        }
        return roomId;
    }

    private static void requireRoom(Student student) {
        if (student.roomId() == null) {
            throw rejected("NOT_IN_ROOM", "Sinh viên chưa được xếp phòng");
        }
    }

    private Student require(long studentId) {
        return students.findById(studentId).orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "STUDENT_NOT_FOUND", "Không tìm thấy sinh viên"));
    }

    private static ApiException rejected(String code, String message) {
        LOG.warn("Tu choi thao tac noi tru, code={}", code);
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }
}
