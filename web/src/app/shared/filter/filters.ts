import { Row } from '../grid/grid-columns';

/** Lọc theo một giá trị chọn từ danh sách; các lựa chọn lấy từ chính dữ liệu đang có. */
export interface SelectFilter {
  kind: 'select';
  key: string;
  label: string;
  value: (row: Row) => string | null | undefined;
  /** Tên hiển thị của từng mã; mã không có trong đây thì hiện nguyên. */
  labels?: Record<string, string>;
  /** Cách hiển thị giá trị không có trong labels; khi có thì sắp lựa chọn theo giá trị gốc, mới trước. */
  format?: (value: string) => string;
  /** Luôn liệt kê mọi mã trong labels theo thứ tự khai báo, kể cả mã chưa có dòng nào. */
  listAll?: boolean;
}

/** Lọc theo khoảng ngày, gồm cả hai đầu, theo giờ máy. */
export interface DateFilter {
  kind: 'date';
  key: string;
  label: string;
  /** Thời điểm của dòng, mili giây. */
  time: (row: Row) => number | null;
}

export type FilterDef = SelectFilter | DateFilter;

/** Giá trị đang chọn: select dùng key, khoảng ngày dùng key + 'From' và key + 'To' (yyyy-MM-dd). */
export type FilterValues = Partial<Record<string, string>>;

export interface Option {
  value: string;
  label: string;
}

export function optionsOf(filter: SelectFilter, rows: Row[]): Option[] {
  if (filter.listAll && filter.labels) {
    return Object.entries(filter.labels).map(([value, label]) => ({ value, label }));
  }
  const values = new Set<string>();
  for (const row of rows) {
    const value = filter.value(row);
    if (value !== null && value !== undefined && value !== '') {
      values.add(value);
    }
  }
  return [...values]
    .map((value) => ({ value, label: filter.labels?.[value] ?? filter.format?.(value) ?? value }))
    .sort((a, b) =>
      filter.format ? b.value.localeCompare(a.value) : a.label.localeCompare(b.label, 'vi', { numeric: true }),
    );
}

const startOfDay = (day: string) => new Date(`${day}T00:00:00`).getTime();
const endOfDay = (day: string) => new Date(`${day}T23:59:59.999`).getTime();

function matches(row: Row, filter: FilterDef, values: FilterValues): boolean {
  if (filter.kind === 'select') {
    const wanted = values[filter.key];
    return !wanted || filter.value(row) === wanted;
  }
  const from = values[`${filter.key}From`];
  const to = values[`${filter.key}To`];
  if (!from && !to) {
    return true;
  }
  const time = filter.time(row);
  return time !== null && (!from || time >= startOfDay(from)) && (!to || time <= endOfDay(to));
}

export function applyFilters(rows: Row[], filters: FilterDef[], values: FilterValues): Row[] {
  return rows.filter((row) => filters.every((filter) => matches(row, filter, values)));
}

const pad = (value: number) => String(value).padStart(2, '0');
export const isoDay = (date: Date) => `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;

/** Khoảng gồm days ngày gần nhất, kết thúc hôm nay. */
export function lastDaysRange(days: number, today = new Date()): { from: string; to: string } {
  const start = new Date(today.getFullYear(), today.getMonth(), today.getDate() - (days - 1));
  return { from: isoDay(start), to: isoDay(today) };
}
