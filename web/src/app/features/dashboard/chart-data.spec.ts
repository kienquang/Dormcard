import { buildingUsage, dailyAccess, dailyMoney, lastDays } from './chart-data';

const TODAY = new Date(2026, 11, 2, 15, 0);
const at = (month: number, day: number) => new Date(2026, month, day, 12, 0).getTime() / 1000;

describe('dashboard chart data', () => {
  it('should_list_seven_days_ending_today_across_a_month_boundary', () => {
    expect(lastDays(TODAY)).toEqual(['26/11', '27/11', '28/11', '29/11', '30/11', '01/12', '02/12']);
  });

  it('should_split_money_into_topup_and_spend_and_drop_old_days', () => {
    const rows = dailyMoney(
      [
        { type: 1, amount: 100, timestamp: at(11, 2) },
        { type: 2, amount: 30, timestamp: at(11, 2) },
        { type: 2, amount: 999, timestamp: at(10, 25) },
      ],
      TODAY,
    );

    expect(rows[6]).toEqual({ day: '02/12', topup: 100, spend: 30 });
    expect(rows.reduce((total, row) => total + row.spend, 0)).toBe(30);
  });

  it('should_count_valid_and_violating_entries_per_day', () => {
    const rows = dailyAccess(
      [
        { result: 0, timestamp: at(11, 1) },
        { result: 1, timestamp: at(11, 1) },
        { result: 1, timestamp: at(11, 1) },
      ],
      TODAY,
    );

    expect(rows[5]).toEqual({ day: '01/12', valid: 1, violation: 2 });
  });

  it('should_total_occupied_and_free_places_by_building', () => {
    const rows = buildingUsage([
      { buildingCode: 'B1', capacity: 4, occupied: 1 },
      { buildingCode: 'A1', capacity: 2, occupied: 2 },
      { buildingCode: 'B1', capacity: 4, occupied: 4 },
    ]);

    expect(rows).toEqual([
      { building: 'A1', occupied: 2, free: 0 },
      { building: 'B1', occupied: 5, free: 3 },
    ]);
  });
});
