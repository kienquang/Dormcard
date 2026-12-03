/** Yêu cầu hỗ trợ và lệnh nạp online; mã loại và trạng thái do máy chủ trả, nhãn hiển thị nằm ở đây. */
export interface SupportRequest {
  id: number;
  studentId: number;
  studentCode: string;
  fullName: string;
  type: string;
  note: string;
  status: string;
  response: string | null;
  createdAt: string;
}

export interface TopupOrder {
  id: number;
  studentId: number;
  studentCode: string;
  fullName: string;
  amount: number;
  status: string;
  appliedCard: string | null;
  /** Khác null: đây là lệnh chuyển số dư từ thẻ đã hủy. */
  sourceCard: string | null;
  createdAt: string;
}

export const REQUEST_TYPE_LABELS: Record<string, string> = {
  REISSUE_CARD: 'Cấp lại thẻ',
  UNLOCK_PIN: 'Mở khóa PIN',
  CHANGE_ROOM: 'Đổi phòng',
  EXTEND_CONTRACT: 'Gia hạn hợp đồng',
  UPDATE_PROFILE: 'Sửa hồ sơ',
  OTHER: 'Khác',
};

export const REQUEST_STATUS_LABELS: Record<string, string> = {
  PENDING: 'Chờ duyệt',
  APPROVED: 'Đã duyệt, đang xử lý',
  REJECTED: 'Từ chối',
  DONE: 'Hoàn tất',
};

export const ORDER_STATUS_LABELS: Record<string, string> = {
  WAITING_PAYMENT: 'Chờ nộp tiền',
  PAID: 'Đã nhận tiền, chờ quẹt thẻ',
  APPLYING: 'Đang ghi vào thẻ (cần kiểm tra nếu kéo dài)',
  APPLIED: 'Đã vào thẻ',
  CANCELLED: 'Đã hủy',
};

/** Nội dung ghi khi nộp tiền để thu ngân đối chiếu đúng lệnh. */
export function orderReference(order: TopupOrder): string {
  return order.sourceCard ? `Chuyển từ thẻ cũ ${order.sourceCard}` : `KTX${order.id} ${order.studentCode}`;
}
