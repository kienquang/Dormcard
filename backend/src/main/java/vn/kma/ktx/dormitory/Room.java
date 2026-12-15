package vn.kma.ktx.dormitory;

/** occupied la so sinh vien dang duoc xep vao phong. */
public record Room(long id, long buildingId, String buildingCode, String code, int capacity, int occupied) {
}
