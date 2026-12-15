import { Transaction } from '../../core/models';
import { monthRange } from '../finance/dates';
import { totalsByService } from './dashboard.page';

function txn(type: 1 | 2, serviceCode: number, amount: number): Transaction {
  return { id: 1, cardId: '0000000000000001', counter: 1, type, serviceCode, amount, balanceAfter: 0, timestamp: 0, terminalId: 1 };
}

describe('dashboard totals and report dates', () => {
  it('should_total_payments_by_service_and_ignore_topups', () => {
    const totals = totalsByService([txn(2, 3, 5_000), txn(2, 3, 7_000), txn(2, 1, 1_000), txn(1, 0, 200_000)]);

    expect(totals).toEqual([
      { service: 'Điện', total: 1_000 },
      { service: 'Giặt là', total: 12_000 },
    ]);
  });

  it('should_return_nothing_when_there_are_no_payments', () => {
    expect(totalsByService([])).toEqual([]);
  });

  it('should_default_the_report_to_the_current_month', () => {
    expect(monthRange(new Date(2026, 0, 5))).toEqual({ from: '2026-01-01', to: '2026-01-05' });
  });
});
