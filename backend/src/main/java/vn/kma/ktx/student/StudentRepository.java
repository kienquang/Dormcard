package vn.kma.ktx.student;

import java.time.LocalDate;
import java.util.Optional;
import java.util.OptionalInt;

public interface StudentRepository {
    /** Tim theo ma SV, ho ten hoac lop (query rong = tat ca), xep theo ma SV. */
    StudentPage search(String query, int page, int size);

    /** Nhu search nhung chi lay sinh vien chua co phong va hop dong con han tu ngay notBefore tro di. */
    StudentPage searchUnhoused(String query, LocalDate notBefore, int page, int size);

    Optional<Student> findById(long id);

    boolean existsById(long id);

    /** true neu ma SV da thuoc ho so khac excludedId (null khi them moi). */
    boolean codeTaken(String studentCode, Long excludedId);

    /**
     * So cho con trong cua phong, khong tinh sinh vien excludedId; rong neu khong co phong. Khoa phong den het giao
     * dich de hai yeu cau khong cung lay cho cuoi.
     */
    OptionalInt freePlaces(long roomId, Long excludedId);

    long insert(StudentInput input);

    void update(long id, StudentInput input);
}
