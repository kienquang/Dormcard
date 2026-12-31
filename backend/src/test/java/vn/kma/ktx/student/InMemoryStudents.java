package vn.kma.ktx.student;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

/** Kho ho so gia trong bo nho. Chi co phong 1, suc chua 1. */
public final class InMemoryStudents implements StudentRepository {
    private final Map<Long, Student> byId = new LinkedHashMap<>();

    public void clear() {
        byId.clear();
    }

    @Override
    public StudentPage search(String query, int page, int size) {
        List<Student> matches = byId.values().stream()
                .filter(student -> student.studentCode().contains(query) || student.fullName().contains(query))
                .toList();
        return new StudentPage(matches.stream().skip((long) page * size).limit(size).toList(), matches.size());
    }

    @Override
    public StudentPage searchUnhoused(String query, LocalDate notBefore, int page, int size) {
        List<Student> matches = byId.values().stream()
                .filter(student -> student.roomId() == null && !student.contractEnd().isBefore(notBefore))
                .filter(student -> student.studentCode().contains(query) || student.fullName().contains(query))
                .toList();
        return new StudentPage(matches.stream().skip((long) page * size).limit(size).toList(), matches.size());
    }

    @Override
    public Optional<Student> findById(long id) {
        return Optional.ofNullable(byId.get(id));
    }

    @Override
    public boolean existsById(long id) {
        return byId.containsKey(id);
    }

    @Override
    public boolean codeTaken(String studentCode, Long excludedId) {
        return byId.values().stream().anyMatch(student -> student.studentCode().equals(studentCode)
                && (excludedId == null || student.id() != excludedId));
    }

    @Override
    public OptionalInt freePlaces(long roomId, Long excludedId) {
        if (roomId != 1) {
            return OptionalInt.empty();
        }
        long taken = byId.values().stream()
                .filter(student -> Long.valueOf(1).equals(student.roomId()))
                .filter(student -> excludedId == null || student.id() != excludedId)
                .count();
        return OptionalInt.of(1 - (int) taken);
    }

    @Override
    public long insert(StudentInput input) {
        long id = byId.size() + 1L;
        update(id, input);
        return id;
    }

    @Override
    public void update(long id, StudentInput input) {
        byId.put(id, new Student(id, input.studentCode(), input.fullName(), input.dateOfBirth(), input.className(),
                input.roomId(), null, null, input.contractEnd()));
    }
}
