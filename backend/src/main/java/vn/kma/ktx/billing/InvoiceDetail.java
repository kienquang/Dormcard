package vn.kma.ktx.billing;

/**
 * Cach tinh mot khoan thu. Dien nuoc: quantity = chi so moi - chi so cu, chia cho occupants nguoi. Tien phong:
 * quantity = so thang, occupants = 1, khong co chi so.
 */
public record InvoiceDetail(String roomCode, Long previousReading, Long currentReading, long quantity,
        long unitPrice, int occupants) {
}
