import { ColDef, ICellRendererParams, ValueFormatterParams } from 'ag-grid-community';

import { labelOf } from '../../core/labels';
import { formatMoney } from '../../core/money.pipe';
import { viDate, viPeriod } from '../format';

export type Row = Record<string, unknown>;
export type Tone = 'ok' | 'warn' | 'off';

const DATE_TIME = new Intl.DateTimeFormat('vi-VN', { dateStyle: 'short', timeStyle: 'short' });
const MILLIS_PER_SECOND = 1000;

function formatted(field: string, headerName: string, format: (value: unknown) => string): ColDef<Row> {
  const text = (value: unknown) => (value === null || value === undefined ? '' : format(value));
  return {
    field,
    headerName,
    valueFormatter: (params: ValueFormatterParams<Row>) => text(params.value),
    // Ô tìm nhanh so với chữ đang hiển thị, không phải mã hay chuỗi gốc.
    getQuickFilterText: (params) => text(params.value),
  };
}

/** Ngày yyyy-MM-dd của API hiển thị dd/MM/yyyy. */
export function dateColumn(field: string, headerName: string): ColDef<Row> {
  return formatted(field, headerName, (value) => viDate(String(value)));
}

/** Kỳ yyyy-MM hiển thị MM/yyyy; sắp xếp vẫn theo chuỗi gốc nên đúng thứ tự thời gian. */
export function periodColumn(field: string, headerName: string): ColDef<Row> {
  return formatted(field, headerName, (value) => viPeriod(String(value)));
}

export function textColumn(field: string, headerName: string, extra: ColDef<Row> = {}): ColDef<Row> {
  return { field, headerName, ...extra };
}

export function moneyColumn(field: string, headerName: string): ColDef<Row> {
  return {
    ...formatted(field, headerName, (value) => formatMoney(Number(value))),
    filter: 'agNumberColumnFilter',
    type: 'rightAligned',
  };
}

/** Mã hiển thị bằng nhãn tiếng Việt, tô màu theo nhóm. */
export function labelColumn(
  field: string,
  headerName: string,
  labels: Record<string, string>,
  toneOf?: (code: string) => Tone,
): ColDef<Row> {
  const column = formatted(field, headerName, (value) => labelOf(labels, String(value)));
  if (!toneOf) {
    return column;
  }
  return {
    ...column,
    cellRenderer: (params: ICellRendererParams<Row>) => {
      if (params.value === null || params.value === undefined) {
        return '';
      }
      const pill = document.createElement('span');
      pill.className = `status-pill ${toneOf(String(params.value))}`;
      pill.textContent = params.valueFormatted ?? '';
      return pill;
    },
  };
}

export function yesNoColumn(field: string, headerName: string, yes = 'Có', no = 'Không'): ColDef<Row> {
  return formatted(field, headerName, (value) => (value ? yes : no));
}

/** Thời điểm trên thẻ: epoch giây UTC, hiển thị theo giờ máy. */
export function epochColumn(field: string, headerName: string): ColDef<Row> {
  return formatted(field, headerName, (value) => DATE_TIME.format(Number(value) * MILLIS_PER_SECOND));
}

export function isoTimeColumn(field: string, headerName: string): ColDef<Row> {
  return formatted(field, headerName, (value) => DATE_TIME.format(new Date(String(value))));
}
