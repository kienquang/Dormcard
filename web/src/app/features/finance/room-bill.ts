/** Hóa đơn gộp của từng phòng trong một kỳ: tiền phòng, điện, nước, cả khoản đã tạo lẫn khoản sắp tạo. */
import { formatMoney } from '../../core/money.pipe';
import { BillingPreview, Resident } from './billing-preview';
import { Invoice, InvoiceDetail } from './invoice-formula';
import { UNKNOWN_ROOM } from './invoice-summary';

export const BILL_KINDS = ['ROOM', 'ELECTRIC', 'WATER'] as const;

export interface BillItem {
  studentId: number;
  kind: string;
  amount: number;
  detail: InvoiceDetail | null;
  /** planned: chưa tạo; unpaid, paid: khoản đã tạo. */
  status: 'planned' | 'unpaid' | 'paid';
}

export interface BillStudent {
  studentId: number;
  studentCode: string;
  fullName: string;
  amounts: Record<string, number>;
  total: number;
  /** Tiền của khoản đã tạo mà chưa đóng. */
  owing: number;
}

export interface RoomBill {
  roomCode: string;
  items: BillItem[];
  students: BillStudent[];
  amounts: Record<string, number>;
  total: number;
  /** Số khoản chưa tạo. */
  planned: number;
  owing: number;
}

const sum = (items: BillItem[]) => items.reduce((total, item) => total + item.amount, 0);

const byKind = (items: BillItem[]): Record<string, number> =>
  Object.fromEntries(BILL_KINDS.map((kind) => [kind, sum(items.filter((item) => item.kind === kind))]));

function studentsOf(items: BillItem[], names: Map<number, Pick<Resident, 'studentCode' | 'fullName'>>): BillStudent[] {
  return [...new Set(items.map((item) => item.studentId))]
    .map((studentId) => {
      const own = items.filter((item) => item.studentId === studentId);
      return {
        studentId,
        studentCode: names.get(studentId)?.studentCode ?? '',
        fullName: names.get(studentId)?.fullName ?? '',
        amounts: byKind(own),
        total: sum(own),
        owing: sum(own.filter((item) => item.status === 'unpaid')),
      };
    })
    .sort((a, b) => a.studentCode.localeCompare(b.studentCode));
}

/**
 * Gộp theo phòng. Khoản tạo trước khi hệ thống lưu mã phòng được xếp theo phòng sinh viên đang ở. Phòng đang có người
 * mà chưa có khoản nào vẫn hiện để thấy còn thiếu gì.
 */
export function roomBills(invoices: Invoice[], preview: BillingPreview): RoomBill[] {
  const currentRoom = new Map(preview.residents.map((resident) => [resident.studentId, resident.roomCode]));
  const names = new Map<number, Pick<Resident, 'studentCode' | 'fullName'>>(
    [...invoices, ...preview.residents].map((person) => [person.studentId, person]),
  );
  const rooms = new Map<string, BillItem[]>(preview.residents.map((resident) => [resident.roomCode, []]));
  const add = (roomCode: string, item: BillItem) => rooms.set(roomCode, [...(rooms.get(roomCode) ?? []), item]);

  for (const invoice of invoices) {
    add(invoice.detail?.roomCode ?? currentRoom.get(invoice.studentId) ?? UNKNOWN_ROOM, {
      studentId: invoice.studentId,
      kind: invoice.kind,
      amount: invoice.amount,
      detail: invoice.detail,
      status: invoice.paid ? 'paid' : 'unpaid',
    });
  }
  for (const line of preview.lines) {
    add(line.detail.roomCode ?? UNKNOWN_ROOM, { ...line, status: 'planned' });
  }

  return [...rooms]
    .map(([roomCode, items]) => ({
      roomCode,
      items,
      students: studentsOf(items, names),
      amounts: byKind(items),
      total: sum(items),
      planned: items.filter((item) => item.status === 'planned').length,
      owing: sum(items.filter((item) => item.status === 'unpaid')),
    }))
    .sort((a, b) => a.roomCode.localeCompare(b.roomCode, 'vi', { numeric: true }));
}

/** Cách tính cả phòng của một loại, ví dụ "100 → 121: 21 kWh × 3.000 đ, chia 2 người". Rỗng nếu chưa có dữ liệu. */
export function roomFormula(kind: string, items: BillItem[]): string {
  const own = items.filter((item) => item.kind === kind);
  const detail = own.find((item) => item.detail)?.detail;
  if (!detail) {
    return '';
  }
  if (kind === 'ROOM') {
    return `${own.length} người × ${formatMoney(detail.unitPrice)}/tháng`;
  }
  const unit = kind === 'ELECTRIC' ? 'kWh' : 'm³';
  const readings =
    detail.previousReading === null ? '' : `Chỉ số ${detail.previousReading} → ${detail.currentReading}: `;
  return `${readings}${detail.quantity} ${unit} × ${formatMoney(detail.unitPrice)}, chia ${detail.occupants} người`;
}
