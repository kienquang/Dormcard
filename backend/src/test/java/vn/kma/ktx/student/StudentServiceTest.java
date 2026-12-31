package vn.kma.ktx.student;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import vn.kma.ktx.web.ApiException;

class StudentServiceTest {
    private static final LocalDate BIRTH = LocalDate.of(2004, 10, 16);
    private static final LocalDate END = LocalDate.of(2027, 6, 30);

    private final InMemoryStudents students = new InMemoryStudents();
    private final List<String> audit = new ArrayList<>();
    private final StudentService service = new StudentService(students,
            (actor, action, type, id, description) -> audit.add(actor + " " + action + " " + id),
            Clock.fixed(Instant.parse("2026-11-25T00:00:00Z"), ZoneOffset.UTC));

    private static StudentInput input(String code, String name) {
        return new StudentInput(code, name, BIRTH, "CT7C", null, END);
    }

    private String errorOf(StudentInput input) {
        return assertThrows(ApiException.class, () -> service.create("admin", input)).code();
    }

    @Test
    void should_normalize_and_audit_new_student() {
        Student created = service.create("admin",
                new StudentInput(" ct070322 ", " Phạm Văn Hùng ", BIRTH, "  ", null, END));

        assertEquals("CT070322", created.studentCode());
        assertEquals("Phạm Văn Hùng", created.fullName());
        assertNull(created.className());
        assertEquals(List.of("admin CREATE_STUDENT 1"), audit);
    }

    @Test
    void should_list_only_students_without_a_room() {
        service.create("admin", input("SV1", "A"));
        service.create("admin", new StudentInput("SV2", "B", BIRTH, "CT7C", 1L, END));

        List<String> codes = service.searchUnhoused("", 0, 20).items().stream().map(Student::studentCode).toList();

        assertEquals(List.of("SV1"), codes);
    }

    @Test
    void should_not_list_students_whose_contract_has_ended() {
        service.create("admin", new StudentInput("SV1", "A", BIRTH, "CT7C", null, LocalDate.of(2026, 11, 24)));

        assertEquals(0, service.searchUnhoused("", 0, 20).total());
    }

    @Test
    void should_reject_duplicate_code_ignoring_case() {
        service.create("admin", input("CT070322", "A"));

        assertEquals("STUDENT_CODE_TAKEN", errorOf(input("ct070322", "B")));
    }

    @Test
    void should_accept_name_of_exactly_48_bytes() {
        assertEquals("a".repeat(48), service.create("admin", input("SV1", "a".repeat(48))).fullName());
    }

    @Test
    void should_count_name_length_in_utf8_bytes() {
        // "ễ" chiem 3 byte: 17 ky tu = 51 byte.
        assertEquals("NAME_TOO_LONG", errorOf(input("SV1", "ễ".repeat(17))));
        assertTrue(audit.isEmpty());
    }

    @Test
    void should_reject_birth_date_not_in_the_past() {
        assertEquals("INVALID_DATES",
                errorOf(new StudentInput("SV1", "A", LocalDate.of(2026, 11, 25), null, null, END)));
    }

    @Test
    void should_reject_unknown_room() {
        assertEquals("ROOM_NOT_FOUND", errorOf(new StudentInput("SV1", "A", BIRTH, null, 9L, END)));
    }

    @Test
    void should_reject_a_full_room_but_keep_its_current_occupant() {
        long first = service.create("admin", new StudentInput("SV1", "A", BIRTH, null, 1L, END)).id();

        assertEquals("ROOM_FULL", errorOf(new StudentInput("SV2", "B", BIRTH, null, 1L, END)));
        assertEquals(1L, service.update("admin", first, new StudentInput("SV1", "A", BIRTH, null, 1L, END)).roomId());
    }

    @Test
    void should_keep_own_code_when_updating() {
        long id = service.create("admin", input("SV1", "A")).id();

        assertEquals("B", service.update("admin", id, input("SV1", "B")).fullName());
    }

    @Test
    void should_return_not_found_when_updating_missing_student() {
        ApiException error = assertThrows(ApiException.class, () -> service.update("admin", 7, input("SV1", "A")));

        assertEquals("STUDENT_NOT_FOUND", error.code());
    }
}
