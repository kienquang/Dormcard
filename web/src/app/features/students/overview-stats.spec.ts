import { monthAccess, unpaidTotal } from './overview-stats';

const at = (day: Date) => day.getTime() / 1000;

describe('student overview numbers', () => {
  it('should_sum_only_unpaid_invoices', () => {
    expect(unpaidTotal([{ amount: 31_500, paid: false }, { amount: 10_000, paid: true }])).toBe(31_500);
  });

  it('should_count_entries_and_violations_of_the_current_month_only', () => {
    const events = [
      { timestamp: at(new Date(2026, 11, 1, 0, 0)), result: 1 },
      { timestamp: at(new Date(2026, 11, 3)), result: 0 },
      { timestamp: at(new Date(2026, 10, 30, 23, 59)), result: 1 },
    ];

    expect(monthAccess(events, new Date(2026, 11, 15))).toEqual({ total: 2, violations: 1 });
  });

  it('should_be_zero_without_data', () => {
    expect(monthAccess([])).toEqual({ total: 0, violations: 0 });
    expect(unpaidTotal([])).toBe(0);
  });
});
