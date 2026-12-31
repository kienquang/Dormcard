import { Room } from '../../core/models';
import { IMPORT_HEADERS, parseStudentSheet, toIsoDay } from './students-import';

const TODAY = '2026-12-13';
const HEADER = ['Mã sinh viên *', 'Họ tên *', 'Ngày sinh * (dd/mm/yyyy)', 'Lớp', 'Tòa', 'Phòng', 'Hạn hợp đồng * (dd/mm/yyyy)'];
const ROOMS: Room[] = [
  { id: 7, buildingId: 1, buildingCode: 'A1', code: '101', capacity: 2, occupied: 1 },
  { id: 8, buildingId: 1, buildingCode: 'A1', code: '102', capacity: 4, occupied: 0 },
];

function sheetOf(...rows: unknown[][]): unknown[][] {
  return [HEADER, ...rows];
}

const GOOD = ['SV001', 'Nguyễn Văn An', '15/01/2005', 'CT7C', 'A1', '101', '30/06/2027'];

describe('reading a day cell', () => {
  it('should_accept_dd_mm_yyyy_text', () => {
    expect(toIsoDay('5/1/2005')).toBe('2005-01-05');
  });

  it('should_accept_an_excel_date_object', () => {
    expect(toIsoDay(new Date(Date.UTC(2005, 0, 15)))).toBe('2005-01-15');
  });

  it('should_reject_an_impossible_day', () => {
    expect(toIsoDay('31/02/2005')).toBeNull();
  });

  it('should_reject_empty_and_unknown_text', () => {
    expect(toIsoDay('')).toBeNull();
    expect(toIsoDay('hôm qua')).toBeNull();
  });
});

describe('reading the student sheet', () => {
  it('should_turn_a_valid_row_into_a_student_with_the_room_id', () => {
    const { rows } = parseStudentSheet(sheetOf(GOOD), ROOMS, TODAY);

    expect(rows[0].errors).toEqual([]);
    expect(rows[0].input).toEqual({
      studentCode: 'SV001',
      fullName: 'Nguyễn Văn An',
      dateOfBirth: '2005-01-15',
      className: 'CT7C',
      roomId: 7,
      contractEnd: '2027-06-30',
    });
  });

  it('should_refuse_a_file_without_the_template_header', () => {
    const parsed = parseStudentSheet([['a', 'b'], GOOD], ROOMS, TODAY);

    expect(parsed.headerError).not.toBeNull();
    expect(parsed.rows).toEqual([]);
  });

  it('should_know_every_expected_header', () => {
    expect(IMPORT_HEADERS.length).toBe(7);
  });

  it('should_skip_rows_that_are_completely_empty', () => {
    const { rows } = parseStudentSheet(sheetOf(GOOD, ['', '', '', '', '', '', ''], [null, null]), ROOMS, TODAY);

    expect(rows.length).toBe(1);
  });

  it('should_keep_the_line_number_of_the_excel_file', () => {
    const { rows } = parseStudentSheet(sheetOf(GOOD, ['', '', '', '', '', '', ''], ['SV002', 'B', '1/1/2005', '', '', '', '1/1/2027']), ROOMS, TODAY);

    expect(rows.map((row) => row.line)).toEqual([2, 4]);
  });

  it('should_report_a_missing_required_value', () => {
    const { rows } = parseStudentSheet(sheetOf(['', '', '', 'x', '', '', '']), ROOMS, TODAY);

    expect(rows[0].errors.length).toBeGreaterThanOrEqual(4);
  });

  it('should_reject_a_student_code_with_accents_or_too_long', () => {
    const { rows } = parseStudentSheet(sheetOf(['SVĐ1', ...GOOD.slice(1)], ['A'.repeat(13), ...GOOD.slice(1)]), ROOMS, TODAY);

    expect(rows[0].errors).toContain('Mã sinh viên phải gồm 1-12 chữ hoặc số, không dấu');
    expect(rows[1].errors).toContain('Mã sinh viên phải gồm 1-12 chữ hoặc số, không dấu');
  });

  it('should_flag_a_duplicate_code_inside_the_file_ignoring_case', () => {
    const { rows } = parseStudentSheet(sheetOf(GOOD, ['sv001', 'B', '1/1/2005', '', '', '', '1/1/2027']), ROOMS, TODAY);

    expect(rows[1].errors).toContain('Mã sinh viên bị trùng trong file');
  });

  it('should_reject_a_birthday_that_is_not_in_the_past', () => {
    const { rows } = parseStudentSheet(sheetOf(['SV1', 'A', '13/12/2026', '', '', '', '30/06/2027']), ROOMS, TODAY);

    expect(rows[0].errors).toContain('Ngày sinh phải trong quá khứ');
  });

  it('should_reject_a_contract_that_ends_before_the_birthday', () => {
    const { rows } = parseStudentSheet(sheetOf(['SV1', 'A', '15/01/2005', '', '', '', '01/01/2004']), ROOMS, TODAY);

    expect(rows[0].errors).toContain('Hạn hợp đồng phải sau ngày sinh');
  });

  it('should_reject_a_name_longer_than_48_bytes', () => {
    const { rows } = parseStudentSheet(sheetOf(['SV1', 'Ơ'.repeat(25), '15/01/2005', '', '', '', '30/06/2027']), ROOMS, TODAY);

    expect(rows[0].errors).toContain('Họ tên tối đa 48 byte');
  });

  it('should_leave_the_room_empty_when_building_and_room_are_both_blank', () => {
    const { rows } = parseStudentSheet(sheetOf(['SV1', 'A', '15/01/2005', '', '', '', '30/06/2027']), ROOMS, TODAY);

    expect(rows[0].errors).toEqual([]);
    expect(rows[0].input.roomId).toBeNull();
  });

  it('should_require_both_building_and_room_when_one_is_filled', () => {
    const { rows } = parseStudentSheet(sheetOf(['SV1', 'A', '15/01/2005', '', 'A1', '', '30/06/2027']), ROOMS, TODAY);

    expect(rows[0].errors).toContain('Tòa và Phòng phải điền cả hai hoặc bỏ trống cả hai');
  });

  it('should_report_a_room_that_does_not_exist', () => {
    const { rows } = parseStudentSheet(sheetOf(['SV1', 'A', '15/01/2005', '', 'Z9', '999', '30/06/2027']), ROOMS, TODAY);

    expect(rows[0].errors).toContain('Không có phòng Z9-999');
  });

  it('should_stop_filling_a_room_once_the_valid_rows_use_up_its_seats', () => {
    const second = ['SV2', 'B', '1/1/2005', '', 'A1', '101', '1/1/2027'];
    const third = ['SV3', 'C', '1/1/2005', '', 'A1', '101', '1/1/2027'];

    const { rows } = parseStudentSheet(sheetOf(GOOD, second, third), ROOMS, TODAY);

    expect(rows[0].errors).toEqual([]);
    expect(rows[1].errors).toContain('Phòng A1-101 đã đủ chỗ');
    expect(rows[2].errors).toContain('Phòng A1-101 đã đủ chỗ');
  });
});
