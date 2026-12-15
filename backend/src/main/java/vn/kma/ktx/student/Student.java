package vn.kma.ktx.student;

import java.time.LocalDate;

/** Ho so sinh vien; roomCode va buildingCode lay theo phong dang o (null neu chua xep phong). */
public record Student(long id, String studentCode, String fullName, LocalDate dateOfBirth, String className,
        Long roomId, String roomCode, String buildingCode, LocalDate contractEnd) {

    /** Khong in ho ten, ngay sinh khi ghi log. */
    @Override
    public String toString() {
        return "Student[id=" + id + ", studentCode=" + studentCode + "]";
    }
}
