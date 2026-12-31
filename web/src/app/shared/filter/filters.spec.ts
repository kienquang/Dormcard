import { FilterDef, SelectFilter, applyFilters, lastDaysRange, optionsOf } from './filters';

const rows = [
  { kind: 'A', at: new Date(2026, 10, 30, 23, 25).getTime() },
  { kind: 'B', at: new Date(2026, 11, 1, 0, 0).getTime() },
  { kind: 'A', at: new Date(2026, 11, 1, 22, 0).getTime() },
];
const filters: FilterDef[] = [
  { kind: 'select', key: 'kind', label: 'Loại', value: (row) => row['kind'] as string, labels: { A: 'Zeta' } },
  { kind: 'date', key: 'time', label: 'Ngày', time: (row) => row['at'] as number },
];

describe('table filters', () => {
  it('should_keep_every_row_without_values', () => {
    expect(applyFilters(rows, filters, {}).length).toBe(3);
  });

  it('should_include_the_whole_day_at_both_ends', () => {
    const result = applyFilters(rows, filters, { timeFrom: '2026-12-01', timeTo: '2026-12-01' });

    expect(result).toEqual([rows[1], rows[2]]);
  });

  it('should_combine_filters', () => {
    expect(applyFilters(rows, filters, { kind: 'A', timeFrom: '2026-12-01' })).toEqual([rows[2]]);
  });

  it('should_list_distinct_options_sorted_by_label', () => {
    expect(optionsOf(filters[0] as Extract<FilterDef, { kind: 'select' }>, rows)).toEqual([
      { value: 'B', label: 'B' },
      { value: 'A', label: 'Zeta' },
    ]);
  });

  it('should_build_a_range_ending_today', () => {
    expect(lastDaysRange(7, new Date(2026, 11, 1))).toEqual({ from: '2026-11-25', to: '2026-12-01' });
  });

  it('should_list_every_label_in_declared_order_when_listAll_is_set', () => {
    const filter: SelectFilter = {
      kind: 'select',
      key: 'kind',
      label: 'Loại',
      value: (row) => row['kind'] as string,
      labels: { B: 'Bê', A: 'A' },
      listAll: true,
    };

    expect(optionsOf(filter, [])).toEqual([
      { value: 'B', label: 'Bê' },
      { value: 'A', label: 'A' },
    ]);
  });
});
