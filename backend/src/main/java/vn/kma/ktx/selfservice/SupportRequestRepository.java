package vn.kma.ktx.selfservice;

import java.util.List;
import java.util.Optional;

public interface SupportRequestRepository {
    long insert(long studentId, String type, String note);

    /** studentId null = moi sinh vien; moi nhat truoc. */
    List<SupportRequest> list(Long studentId);

    Optional<SupportRequest> find(long id);

    /** Doi trang thai chi khi dang o trang thai from; false neu nguoi khac da doi truoc. */
    boolean transition(long id, String from, String to, String response, String actor);
}
