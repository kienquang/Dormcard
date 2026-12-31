package vn.kma.ktx.billing;

import java.util.List;

public interface RoomFeeRepository {
    /** monthlyFee null neu phong chua dat gia. */
    record RoomFee(long roomId, String roomCode, Long monthlyFee, int occupied) {
    }

    /** Sinh vien dang o phong co gia, hop dong con hieu luc trong ky. */
    record Charge(long studentId, String roomCode, long monthlyFee) {
    }

    List<RoomFee> list();

    /** false neu khong co phong. */
    boolean save(long roomId, long monthlyFee);

    /** firstDay: ngay dau ky, dang yyyy-MM-dd. */
    List<Charge> charges(String firstDay);
}
