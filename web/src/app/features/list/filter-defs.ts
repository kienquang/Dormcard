import {
  ALERT_KIND_LABELS,
  DIRECTION_LABELS,
  METER_KIND_LABELS,
  ROLE_LABELS,
  SERVICE_LABELS,
  TERMINAL_TYPE_LABELS,
  TXN_TYPE_LABELS,
} from '../../core/labels';
import { FilterDef, isoDay } from '../../shared/filter/filters';
import { viPeriod } from '../../shared/format';
import { Row } from '../../shared/grid/grid-columns';
import { CARD_STATUS_LABELS, PRESENCE_LABELS } from '../students/student-cards';

/** Bộ lọc của từng màn danh sách. */
const MILLIS = 1000;

const pick = (key: string, label: string, labels?: Record<string, string>): FilterDef => ({
  kind: 'select',
  key,
  label,
  labels,
  value: (row) => (row[key] === null || row[key] === undefined ? null : String(row[key])),
});

/** Kỳ yyyy-MM hiển thị MM/yyyy. */
const period = (key: string, label: string): FilterDef => ({
  kind: 'select',
  key,
  label,
  format: viPeriod,
  value: (row) => (row[key] ? String(row[key]) : null),
});

const choice = (
  key: string,
  label: string,
  value: (row: Row) => string,
  labels: Record<string, string>,
  listAll = false,
): FilterDef => ({
  kind: 'select',
  key,
  label,
  value,
  labels,
  listAll,
});

const yesNo = (key: string, label: string, yes: string, no: string): FilterDef =>
  choice(key, label, (row) => (row[key] ? 'yes' : 'no'), { yes, no });

/** field là epoch giây (thời điểm trên thẻ). */
const epochDate = (key: string): FilterDef => ({
  kind: 'date',
  key,
  label: 'Ngày',
  time: (row) => (typeof row[key] === 'number' ? (row[key] as number) * MILLIS : null),
});

const isoDate = (key: string): FilterDef => ({
  kind: 'date',
  key,
  label: 'Ngày',
  time: (row) => (row[key] ? new Date(String(row[key])).getTime() : null),
});

export const STUDENT_FILTERS: FilterDef[] = [
  pick('buildingCode', 'Tòa'),
  choice('room', 'Phòng', (row) => (row['roomCode'] ? `${row['buildingCode']}-${row['roomCode']}` : 'Chưa xếp'), {}),
  pick('className', 'Lớp'),
  choice('contract', 'Hợp đồng', (row) => (String(row['contractEnd']) < isoDay(new Date()) ? 'expired' : 'valid'), {
    valid: 'Còn hạn',
    expired: 'Hết hạn',
  }),
  choice('cardStatus', 'Trạng thái thẻ', (row) => String(row['cardStatus']), CARD_STATUS_LABELS, true),
  choice('presence', 'Vị trí', (row) => String(row['presence']), PRESENCE_LABELS, true),
  yesNo('needsReconciliation', 'Đối soát thẻ', 'Cần đối soát', 'Không'),
];

export const ROOM_FILTERS: FilterDef[] = [
  pick('buildingCode', 'Tòa'),
  choice('availability', 'Tình trạng', (row) => (Number(row['occupied']) < Number(row['capacity']) ? 'free' : 'full'), {
    free: 'Còn chỗ',
    full: 'Đã đầy',
  }),
];

export const USER_FILTERS: FilterDef[] = [
  pick('role', 'Vai trò', ROLE_LABELS),
  yesNo('disabled', 'Trạng thái', 'Đã khóa', 'Đang hoạt động'),
  yesNo('mustChangePassword', 'Mật khẩu', 'Chưa đổi mật khẩu tạm', 'Đã đặt riêng'),
];

export const TERMINAL_FILTERS: FilterDef[] = [
  pick('type', 'Loại', TERMINAL_TYPE_LABELS),
  yesNo('active', 'Trạng thái', 'Đang hoạt động', 'Ngừng'),
];

export const TRANSACTION_FILTERS: FilterDef[] = [
  epochDate('timestamp'),
  pick('type', 'Loại', TXN_TYPE_LABELS),
  pick('serviceCode', 'Dịch vụ', SERVICE_LABELS),
  pick('cardId', 'Mã thẻ'),
];

export const ACCESS_FILTERS: FilterDef[] = [
  epochDate('timestamp'),
  pick('direction', 'Chiều', DIRECTION_LABELS),
  pick('result', 'Kết quả', { '0': 'Hợp lệ', '1': 'Vi phạm giới nghiêm' }),
  pick('cardId', 'Mã thẻ'),
];

export const METER_FILTERS: FilterDef[] = [
  period('period', 'Kỳ'),
  pick('roomCode', 'Phòng'),
  pick('kind', 'Loại', METER_KIND_LABELS),
];

export const TARIFF_FILTERS: FilterDef[] = [pick('kind', 'Loại', METER_KIND_LABELS)];

export const INVOICE_FILTERS: FilterDef[] = [
  period('period', 'Kỳ'),
  pick('kind', 'Loại', METER_KIND_LABELS),
  yesNo('paid', 'Thanh toán', 'Đã thu', 'Chưa thu'),
];

export const BLACKLIST_FILTERS: FilterDef[] = [isoDate('addedAt')];

export const ALERT_FILTERS: FilterDef[] = [isoDate('createdAt'), pick('kind', 'Loại cảnh báo', ALERT_KIND_LABELS)];

export const AUDIT_FILTERS: FilterDef[] = [
  isoDate('occurredAt'),
  pick('action', 'Hành động'),
  pick('objectType', 'Đối tượng'),
  pick('actor', 'Người thực hiện'),
];
