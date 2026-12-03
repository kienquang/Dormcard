import { invoiceFormula, meterText } from './invoice-formula';

const shared = { roomCode: 'A1-101', previousReading: 100, currentReading: 121, quantity: 21, unitPrice: 3000, occupants: 2 };

describe('how an invoice was calculated', () => {
  it('should_show_usage_times_price_split_between_roommates', () => {
    expect(invoiceFormula({ kind: 'ELECTRIC', amount: 31500, detail: shared })).toBe(
      '21 kWh × 3.000 đ = 63.000 đ, chia 2 người = 31.500 đ',
    );
  });

  it('should_show_months_times_room_price_without_splitting', () => {
    const detail = { roomCode: null, previousReading: null, currentReading: null, quantity: 1, unitPrice: 300000, occupants: 1 };

    expect(invoiceFormula({ kind: 'ROOM', amount: 300000, detail })).toBe('1 tháng × 300.000 đ = 300.000 đ');
    expect(meterText(detail)).toBe('');
  });

  it('should_show_meter_readings_of_the_room', () => {
    expect(meterText(shared)).toBe('Phòng A1-101: chỉ số 100 → 121');
  });

  it('should_stay_empty_without_calculation_data', () => {
    expect(invoiceFormula({ kind: 'ELECTRIC', amount: 1, detail: null })).toBe('');
  });
});
