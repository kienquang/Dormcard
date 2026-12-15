package vn.kma.ktx.selfservice;

import java.util.List;
import java.util.Optional;

public interface TopupOrderRepository {
    long insert(long studentId, long amount);

    /** Lenh chuyen so du: tao o trang thai PAID, cho quet the. */
    long insertTransfer(long studentId, long amount, String sourceCard, String actor);

    /** Counter cua bien nhan da ghi len chip, de bao cao nhan ra lan chuyen so du. */
    void recordCounter(long id, long counter);

    /** studentId null = moi sinh vien; moi nhat truoc. */
    List<TopupOrder> list(Long studentId);

    Optional<TopupOrder> find(long id);

    /** Doi trang thai chi khi dang o trang thai from (chong ghi tien hai lan); appliedCard co the null. */
    boolean transition(long id, String from, String to, String actor, String appliedCard);
}
