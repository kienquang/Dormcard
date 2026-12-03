import { formatMoney } from '../../core/money.pipe';

export interface InvoiceDetail {
  roomCode: string | null;
  previousReading: number | null;
  currentReading: number | null;
  quantity: number;
  unitPrice: number;
  occupants: number;
}

export interface Invoice {
  id: number;
  studentId: number;
  studentCode: string;
  fullName: string;
  kind: string;
  period: string;
  amount: number;
  paid: boolean;
  paidTransactionId: number | null;
  detail: InvoiceDetail | null;
}

const UNITS: Record<string, string> = { ELECTRIC: 'kWh', WATER: 'm³', ROOM: 'tháng' };

/**
 * Cách tính một khoản thu bằng chữ, ví dụ "21 kWh × 3.000 đ = 63.000 đ, chia 2 người = 31.500 đ". Chuỗi rỗng nếu khoản
 * thu không có dữ liệu tính.
 */
export function invoiceFormula(invoice: Pick<Invoice, 'kind' | 'amount' | 'detail'>): string {
  const detail = invoice.detail;
  if (!detail) {
    return '';
  }
  const product = detail.quantity * detail.unitPrice;
  const base = `${detail.quantity} ${UNITS[invoice.kind] ?? ''} × ${formatMoney(detail.unitPrice)} = ${formatMoney(product)}`;
  return detail.occupants > 1
    ? `${base}, chia ${detail.occupants} người = ${formatMoney(invoice.amount)}`
    : base;
}

/** Chỉ số công tơ cũ và mới, chỉ có với điện nước. */
export function meterText(detail: InvoiceDetail | null): string {
  if (!detail || detail.previousReading === null || detail.currentReading === null) {
    return '';
  }
  const room = detail.roomCode ? `Phòng ${detail.roomCode}: ` : '';
  return `${room}chỉ số ${detail.previousReading} → ${detail.currentReading}`;
}
