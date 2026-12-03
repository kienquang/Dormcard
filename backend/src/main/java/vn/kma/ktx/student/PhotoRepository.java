package vn.kma.ktx.student;

import java.util.Optional;

public interface PhotoRepository {
    Optional<byte[]> find(long studentId);

    void save(long studentId, byte[] jpeg);
}
