package vn.kma.ktx.residency;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import vn.kma.ktx.audit.AuditTrail;
import vn.kma.ktx.residency.ResidencyRepository.Type;
import vn.kma.ktx.student.Student;
import vn.kma.ktx.student.StudentInput;
import vn.kma.ktx.student.StudentRepository;
import vn.kma.ktx.web.ApiException;

class ResidencyServiceTest {
    private static final LocalDate END = LocalDate.of(2027, 6, 30);

    private final StudentRepository students = mock(StudentRepository.class);
    private final ResidencyRepository residency = mock(ResidencyRepository.class);
    /** 01/12/2026 10:00 theo gio Viet Nam. */
    private final ResidencyService service = new ResidencyService(students, residency, mock(AuditTrail.class),
            Clock.fixed(Instant.parse("2026-12-01T03:00:00Z"), ZoneOffset.UTC));

    private void student(Long roomId) {
        when(students.findById(1)).thenReturn(Optional.of(new Student(1, "SV1", "A", LocalDate.of(2004, 1, 1), "C",
                roomId, null, null, END)));
        when(students.freePlaces(anyLong(), any())).thenReturn(OptionalInt.of(1));
    }

    private StudentInput saved() {
        ArgumentCaptor<StudentInput> input = ArgumentCaptor.forClass(StudentInput.class);
        verify(students).update(anyLong(), input.capture());
        return input.getValue();
    }

    private String codeOf(Type type, Long roomId, LocalDate end) {
        String code = assertThrows(ApiException.class,
                () -> service.apply("admin", 1, type, roomId, end, null)).code();
        verify(students, never()).update(anyLong(), any());
        return code;
    }

    @Test
    void should_check_out_by_clearing_the_room_and_ending_the_contract_yesterday() {
        student(5L);

        service.apply("admin", 1, Type.CHECK_OUT, null, null, " về quê ");

        assertEquals(null, saved().roomId());
        assertEquals(LocalDate.of(2026, 11, 30), saved().contractEnd());
        verify(residency).add(new ResidencyRepository.NewEvent(1, Type.CHECK_OUT, 5L, null, END,
                LocalDate.of(2026, 11, 30), "về quê", "admin"));
    }

    @Test
    void should_transfer_to_another_room_keeping_the_contract() {
        student(5L);

        service.apply("admin", 1, Type.TRANSFER, 6L, null, null);

        assertEquals(6L, saved().roomId());
        assertEquals(END, saved().contractEnd());
    }

    @Test
    void should_refuse_a_full_room() {
        student(null);
        when(students.freePlaces(6, 1L)).thenReturn(OptionalInt.of(0));

        assertEquals("ROOM_FULL", codeOf(Type.CHECK_IN, 6L, null));
    }

    @Test
    void should_refuse_check_in_when_already_in_a_room() {
        student(5L);

        assertEquals("ALREADY_IN_ROOM", codeOf(Type.CHECK_IN, 6L, null));
    }

    @Test
    void should_refuse_a_renewal_that_does_not_extend() {
        student(5L);

        assertEquals("INVALID_RENEWAL", codeOf(Type.RENEW, null, END));
    }

    @Test
    void should_refuse_check_out_without_a_room() {
        student(null);

        assertEquals("NOT_IN_ROOM", codeOf(Type.CHECK_OUT, null, null));
    }
}
