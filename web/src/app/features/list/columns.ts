import { ColDef } from 'ag-grid-community';
import { Invoice, invoiceFormula } from '../finance/invoice-formula';

import {
  ALERT_KIND_LABELS,
  CARD_STATE_LABELS,
  DIRECTION_LABELS,
  METER_KIND_LABELS,
  ROLE_LABELS,
  SERVICE_LABELS,
  TERMINAL_TYPE_LABELS,
  TXN_TYPE_LABELS,
} from '../../core/labels';
import {
  Row,
  dateColumn,
  periodColumn,
  epochColumn,
  isoTimeColumn,
  labelColumn,
  moneyColumn,
  textColumn,
  yesNoColumn,
} from '../../shared/grid/grid-columns';

export const STUDENT_COLUMNS: ColDef<Row>[] = [
  textColumn('studentCode', 'Mã SV'),
  textColumn('fullName', 'Họ tên', { minWidth: 180 }),
  dateColumn('dateOfBirth', 'Ngày sinh'),
  textColumn('className', 'Lớp'),
  textColumn('buildingCode', 'Tòa'),
  textColumn('roomCode', 'Phòng'),
  dateColumn('contractEnd', 'Hạn hợp đồng'),
];

export const BUILDING_COLUMNS: ColDef<Row>[] = [textColumn('code', 'Mã tòa'), textColumn('name', 'Tên tòa')];

export const ROOM_COLUMNS: ColDef<Row>[] = [
  textColumn('buildingCode', 'Tòa'),
  textColumn('code', 'Phòng'),
  textColumn('capacity', 'Sức chứa'),
  textColumn('occupied', 'Đang ở'),
];

export const USER_COLUMNS: ColDef<Row>[] = [
  textColumn('username', 'Tên đăng nhập'),
  labelColumn('role', 'Vai trò', ROLE_LABELS),
  textColumn('studentCode', 'Mã SV'),
  textColumn('fullName', 'Họ tên', { minWidth: 180 }),
  yesNoColumn('mustChangePassword', 'Mật khẩu', 'Chưa đổi mật khẩu tạm', 'Đã đặt riêng'),
  yesNoColumn('disabled', 'Trạng thái', 'Đã khóa', 'Đang hoạt động'),
];

export const CARD_COLUMNS: ColDef<Row>[] = [
  textColumn('cardId', 'Mã thẻ', { minWidth: 170 }),
  textColumn('studentCode', 'Mã SV'),
  textColumn('fullName', 'Họ tên', { minWidth: 170 }),
  labelColumn('state', 'Trạng thái', CARD_STATE_LABELS, (code) => (code === '1' ? 'ok' : code === '2' ? 'warn' : 'off')),
  moneyColumn('balance', 'Số dư'),
  textColumn('lastCounter', 'Counter'),
  yesNoColumn('blacklisted', 'Blacklist'),
];

export const TERMINAL_COLUMNS: ColDef<Row>[] = [
  textColumn('terminalId', 'Mã thiết bị'),
  labelColumn('type', 'Loại', TERMINAL_TYPE_LABELS),
  textColumn('name', 'Tên', { minWidth: 200 }),
  yesNoColumn('active', 'Hoạt động'),
];

export const TRANSACTION_COLUMNS: ColDef<Row>[] = [
  epochColumn('timestamp', 'Thời gian'),
  textColumn('cardId', 'Mã thẻ', { minWidth: 170 }),
  labelColumn('type', 'Loại', TXN_TYPE_LABELS),
  labelColumn('serviceCode', 'Dịch vụ', SERVICE_LABELS),
  moneyColumn('amount', 'Số tiền'),
  moneyColumn('balanceAfter', 'Số dư sau'),
  textColumn('counter', 'Counter'),
  textColumn('terminalId', 'Thiết bị'),
];

export const ACCESS_COLUMNS: ColDef<Row>[] = [
  epochColumn('timestamp', 'Thời gian'),
  textColumn('cardId', 'Mã thẻ', { minWidth: 170 }),
  labelColumn('direction', 'Chiều', DIRECTION_LABELS),
  labelColumn('result', 'Kết quả', { '0': 'Hợp lệ', '1': 'Vi phạm giới nghiêm' }, (code) => (code === '0' ? 'ok' : 'warn')),
  textColumn('gateId', 'Cổng'),
];

export const METER_COLUMNS: ColDef<Row>[] = [
  periodColumn('period', 'Kỳ'),
  textColumn('roomCode', 'Phòng'),
  labelColumn('kind', 'Loại', METER_KIND_LABELS),
  textColumn('reading', 'Chỉ số'),
];

export const TARIFF_COLUMNS: ColDef<Row>[] = [
  labelColumn('kind', 'Loại', METER_KIND_LABELS),
  moneyColumn('unitPrice', 'Đơn giá'),
  periodColumn('validFrom', 'Áp dụng từ kỳ'),
];

export const INVOICE_COLUMNS: ColDef<Row>[] = [
  periodColumn('period', 'Kỳ'),
  textColumn('studentCode', 'Mã SV'),
  textColumn('fullName', 'Họ tên', { minWidth: 170 }),
  labelColumn('kind', 'Loại', METER_KIND_LABELS),
  {
    colId: 'formula',
    headerName: 'Cách tính',
    minWidth: 340,
    valueGetter: ({ data }) => (data ? invoiceFormula(data as unknown as Invoice) : ''),
  },
  moneyColumn('amount', 'Số tiền'),
  yesNoColumn('paid', 'Thanh toán', 'Đã thu', 'Chưa thu'),
];

export const BLACKLIST_COLUMNS: ColDef<Row>[] = [
  textColumn('cardId', 'Mã thẻ', { minWidth: 170 }),
  textColumn('reason', 'Lý do', { minWidth: 220 }),
  isoTimeColumn('addedAt', 'Thời điểm chặn'),
];

export const ALERT_COLUMNS: ColDef<Row>[] = [
  isoTimeColumn('createdAt', 'Thời gian'),
  textColumn('cardId', 'Mã thẻ', { minWidth: 170 }),
  labelColumn('kind', 'Loại cảnh báo', ALERT_KIND_LABELS, () => 'warn'),
  textColumn('detail', 'Chi tiết', { minWidth: 240 }),
];

export const AUDIT_COLUMNS: ColDef<Row>[] = [
  isoTimeColumn('occurredAt', 'Thời gian'),
  textColumn('actor', 'Người thực hiện'),
  textColumn('action', 'Hành động'),
  textColumn('objectType', 'Đối tượng'),
  textColumn('objectId', 'Mã đối tượng'),
  textColumn('description', 'Mô tả', { minWidth: 240 }),
];
