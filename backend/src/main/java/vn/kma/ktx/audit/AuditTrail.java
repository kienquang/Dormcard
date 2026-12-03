package vn.kma.ktx.audit;

/** Nhat ky nghiep vu: ai da lam gi voi doi tuong nao. Khong ghi gia tri nhay cam vao mo ta. */
public interface AuditTrail {
    void record(String actor, String action, String objectType, String objectId, String description);
}
