package vn.kma.ktx.billing;

import java.util.Map;

public interface InvoiceDetailRepository {
    /** Gan cach tinh cho khoan thu vua tao (xac dinh boi sinh vien, loai, ky). */
    void save(long studentId, String kind, String period, InvoiceDetail detail);

    /** Theo id khoan thu; studentId null thi lay tat ca. */
    Map<Long, InvoiceDetail> find(Long studentId);
}
