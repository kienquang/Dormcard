/** Dữ liệu xem trước của một kỳ thu và cách gom các chỗ bị bỏ qua thành câu dễ đọc. */
import { viPeriod } from '../../shared/format';
import { InvoiceDetail } from './invoice-formula';

export interface PlannedLine {
  studentId: number;
  kind: string;
  amount: number;
  detail: InvoiceDetail;
}

export interface Resident {
  studentId: number;
  studentCode: string;
  fullName: string;
  roomCode: string;
}

export interface KindSummary {
  kind: string;
  newInvoices: number;
  newAmount: number;
  existing: number;
}

export interface BillingIssue {
  roomCode: string;
  kind: string;
  reason: string;
}

export interface BillingPreview {
  period: string;
  occupiedRooms: number;
  roomsWithReadings: number;
  kinds: KindSummary[];
  issues: BillingIssue[];
  /** Khoản sẽ tạo, chưa ghi vào hệ thống. */
  lines: PlannedLine[];
  residents: Resident[];
}

const REASONS: Record<string, string> = {
  NO_READING: 'Chưa nhập chỉ số kỳ này',
  NO_PREVIOUS_READING: 'Thiếu chỉ số tháng trước',
  NO_USAGE: 'Chỉ số không tăng nên không thu',
  NO_OCCUPANT: 'Có chỉ số nhưng phòng không có người',
  NO_TARIFF: 'Chưa có đơn giá cho kỳ này',
  AMOUNT_TOO_LARGE: 'Số tiền vượt 50.000.000, cần kiểm tra chỉ số',
  NO_ROOM_FEE: 'Chưa đặt giá phòng',
  CONTRACT_ENDED: 'Có người hết hạn hợp đồng, không thu tiền phòng của người đó',
};

const METER_NAMES: Record<string, string> = { ELECTRIC: 'điện', WATER: 'nước' };

export interface IssueGroup {
  reason: string;
  label: string;
  /** Ví dụ "A1-101 (điện, nước)". */
  rooms: string[];
}

export function previousPeriod(period: string): string {
  const [year, month] = period.split('-').map(Number);
  return month === 1 ? `${year - 1}-12` : `${year}-${String(month - 1).padStart(2, '0')}`;
}

/** Lý do một khoản của phòng chưa tính được, nói rõ cần nhập số của tháng nào. */
export function issueText(issue: BillingIssue, period: string): string {
  const meter = METER_NAMES[issue.kind];
  if (issue.reason === 'NO_PREVIOUS_READING') {
    return `Cần nhập chỉ số ${meter} tháng ${viPeriod(previousPeriod(period))}`;
  }
  if (issue.reason === 'NO_READING') {
    return `Chưa nhập chỉ số ${meter} tháng ${viPeriod(period)}`;
  }
  return REASONS[issue.reason] ?? issue.reason;
}

export function groupIssues(issues: BillingIssue[]): IssueGroup[] {
  const groups = new Map<string, Map<string, string[]>>();
  for (const issue of issues) {
    const rooms = groups.get(issue.reason) ?? new Map<string, string[]>();
    const meters = rooms.get(issue.roomCode) ?? [];
    if (METER_NAMES[issue.kind]) {
      meters.push(METER_NAMES[issue.kind]);
    }
    rooms.set(issue.roomCode, meters);
    groups.set(issue.reason, rooms);
  }
  return [...groups].map(([reason, rooms]) => ({
    reason,
    label: REASONS[reason] ?? reason,
    rooms: [...rooms]
      .sort(([a], [b]) => a.localeCompare(b, 'vi', { numeric: true }))
      .map(([room, meters]) => (meters.length > 0 ? `${room} (${meters.join(', ')})` : room)),
  }));
}
