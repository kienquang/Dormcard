import { Room, StudentInput } from '../../core/models';

/** Tên cột trong file mẫu; so khớp không phân biệt hoa thường và bỏ phần "*" hay "(dd/mm/yyyy)" phía sau. */
export const IMPORT_HEADERS = ['mã sinh viên', 'họ tên', 'ngày sinh', 'lớp', 'tòa', 'phòng', 'hạn hợp đồng'];

const MAX_NAME_BYTES = 48;
const MAX_CLASS_BYTES = 32;
const CODE_PATTERN = /^[A-Za-z0-9]{1,12}$/;
const DAY_PATTERN = /^(\d{1,2})\/(\d{1,2})\/(\d{4})$/;
const ISO_PATTERN = /^\d{4}-\d{2}-\d{2}$/;

export interface ImportRow {
  /** Số dòng trong file Excel (dòng tiêu đề là 1). */
  line: number;
  input: StudentInput;
  errors: string[];
}

export interface ParsedImport {
  /** Khác null khi file không đúng mẫu, lúc đó rows rỗng. */
  headerError: string | null;
  rows: ImportRow[];
}

const text = (value: unknown): string => (value === null || value === undefined ? '' : String(value).trim());
const bytesOf = (value: string): number => new TextEncoder().encode(value).length;
const pad = (value: number): string => String(value).padStart(2, '0');

function isoOf(year: number, month: number, day: number): string | null {
  const date = new Date(Date.UTC(year, month - 1, day));
  const valid = date.getUTCFullYear() === year && date.getUTCMonth() === month - 1 && date.getUTCDate() === day;
  return valid ? `${year}-${pad(month)}-${pad(day)}` : null;
}

/** Ô ngày: Excel trả về Date (ô định dạng ngày) hoặc chữ dd/mm/yyyy (hoặc yyyy-mm-dd); không hiểu thì null. */
export function toIsoDay(value: unknown): string | null {
  if (value instanceof Date) {
    return Number.isNaN(value.getTime()) ? null : isoOf(value.getUTCFullYear(), value.getUTCMonth() + 1, value.getUTCDate());
  }
  const raw = text(value);
  if (ISO_PATTERN.test(raw)) {
    return isoOf(Number(raw.slice(0, 4)), Number(raw.slice(5, 7)), Number(raw.slice(8, 10)));
  }
  const match = DAY_PATTERN.exec(raw);
  return match ? isoOf(Number(match[3]), Number(match[2]), Number(match[1])) : null;
}

function headerOf(cell: unknown): string {
  return text(cell).split(/[*(]/)[0].trim().toLowerCase();
}

function headerProblem(header: unknown[]): string | null {
  const wrong = IMPORT_HEADERS.some((expected, index) => headerOf(header[index]) !== expected);
  return wrong ? 'File không đúng mẫu: giữ nguyên dòng tiêu đề của file mẫu (Mã sinh viên, Họ tên, Ngày sinh, Lớp, Tòa, Phòng, Hạn hợp đồng).' : null;
}

/** Chỗ còn trống của từng phòng, trừ dần theo các dòng đã nhận trong file. */
function seatsLeft(rooms: Room[]): Map<number, number> {
  return new Map(rooms.map((room) => [room.id, room.capacity - room.occupied]));
}

function roomOf(rooms: Room[], building: string, code: string, seats: Map<number, number>, errors: string[]): number | null {
  if (!building && !code) {
    return null;
  }
  if (!building || !code) {
    errors.push('Tòa và Phòng phải điền cả hai hoặc bỏ trống cả hai');
    return null;
  }
  const room = rooms.find((item) => item.buildingCode.toLowerCase() === building.toLowerCase() && item.code.toLowerCase() === code.toLowerCase());
  if (!room) {
    errors.push(`Không có phòng ${building}-${code}`);
    return null;
  }
  if ((seats.get(room.id) ?? 0) <= 0) {
    errors.push(`Phòng ${building}-${code} đã đủ chỗ`);
    return null;
  }
  return room.id;
}

/**
 * Chuyển bảng Excel (dòng đầu là tiêu đề) thành danh sách sinh viên kèm lỗi từng dòng. Kiểm tra sơ bộ để báo lỗi
 * trước khi nhập; máy chủ vẫn kiểm tra lại (ví dụ mã đã có trong hệ thống).
 */
export function parseStudentSheet(sheet: unknown[][], rooms: Room[], today: string): ParsedImport {
  const problem = sheet.length === 0 ? 'File không có dữ liệu.' : headerProblem(sheet[0]);
  if (problem) {
    return { headerError: problem, rows: [] };
  }
  const seats = seatsLeft(rooms);
  const seen = new Set<string>();
  const rows: ImportRow[] = [];
  sheet.slice(1).forEach((cells, index) => {
    if (cells.every((cell) => text(cell) === '')) {
      return;
    }
    rows.push(parseRow(cells, index + 2, rooms, seats, seen, today));
  });
  return { headerError: null, rows };
}

function parseRow(cells: unknown[], line: number, rooms: Room[], seats: Map<number, number>, seen: Set<string>, today: string): ImportRow {
  const errors: string[] = [];
  const code = text(cells[0]);
  const fullName = text(cells[1]);
  const className = text(cells[3]);
  const dateOfBirth = toIsoDay(cells[2]);
  const contractEnd = toIsoDay(cells[6]);

  if (!CODE_PATTERN.test(code)) {
    errors.push('Mã sinh viên phải gồm 1-12 chữ hoặc số, không dấu');
  } else if (seen.has(code.toUpperCase())) {
    errors.push('Mã sinh viên bị trùng trong file');
  }
  seen.add(code.toUpperCase());
  if (!fullName) {
    errors.push('Thiếu họ tên');
  } else if (bytesOf(fullName) > MAX_NAME_BYTES) {
    errors.push('Họ tên tối đa 48 byte');
  }
  if (className && bytesOf(className) > MAX_CLASS_BYTES) {
    errors.push('Tên lớp tối đa 32 byte');
  }
  if (!dateOfBirth) {
    errors.push('Ngày sinh trống hoặc không đúng dd/mm/yyyy');
  } else if (dateOfBirth >= today) {
    errors.push('Ngày sinh phải trong quá khứ');
  }
  if (!contractEnd) {
    errors.push('Hạn hợp đồng trống hoặc không đúng dd/mm/yyyy');
  } else if (dateOfBirth && contractEnd <= dateOfBirth) {
    errors.push('Hạn hợp đồng phải sau ngày sinh');
  }
  const roomId = roomOf(rooms, text(cells[4]), text(cells[5]), seats, errors);
  if (errors.length === 0 && roomId !== null) {
    seats.set(roomId, (seats.get(roomId) ?? 0) - 1);
  }
  return {
    line,
    errors,
    input: { studentCode: code, fullName, dateOfBirth: dateOfBirth ?? '', className: className || null, roomId, contractEnd: contractEnd ?? '' },
  };
}
