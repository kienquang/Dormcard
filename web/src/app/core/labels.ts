import { Role } from './models';

export const ROLE_LABELS: Record<Role, string> = {
  ADMIN: 'Quản trị',
  STUDENT: 'Sinh viên',
  MANAGER: 'Quản lý KTX',
  CASHIER: 'Thu phí',
};

export const CARD_STATE_LABELS: Record<string, string> = {
  '0': 'Chưa phát hành',
  '1': 'Đang hoạt động',
  '2': 'Đã khóa',
  '3': 'Đã hủy',
};

export const TXN_TYPE_LABELS: Record<string, string> = { '1': 'Nạp tiền', '2': 'Thanh toán' };

export const SERVICE_LABELS: Record<string, string> = {
  '0': 'Nạp ví',
  '1': 'Điện',
  '2': 'Nước',
  '3': 'Giặt là',
  '4': 'Căng tin',
  '5': 'Khác',
};

export const DIRECTION_LABELS: Record<string, string> = { '1': 'Vào', '2': 'Ra' };

export const METER_KIND_LABELS: Record<string, string> = {
  ELECTRIC: 'Điện',
  WATER: 'Nước',
  ROOM: 'Tiền phòng',
  OTHER: 'Khác',
};

export const TERMINAL_TYPE_LABELS: Record<string, string> = { '1': 'Cổng ra vào', '2': 'Thu phí' };

export const ALERT_KIND_LABELS: Record<string, string> = {
  REPLAY: 'Biên nhận gửi lại',
  MISSING: 'Thiếu biên nhận',
  LEDGER_MISMATCH: 'Lệch sổ cái',
  BAD_SIGNATURE: 'Chữ ký sai',
};

/** Nhãn của mã; mã chưa có nhãn thì hiện nguyên mã. */
export function labelOf(labels: Record<string, string>, code: string): string {
  return labels[code] ?? code;
}
