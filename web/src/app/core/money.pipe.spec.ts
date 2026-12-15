import { MoneyPipe, formatMoney } from './money.pipe';

describe('formatMoney', () => {
  it('should_group_thousands_with_dots_and_append_dong', () => {
    expect(formatMoney(1250000)).toBe('1.250.000 đ');
  });

  it('should_format_zero', () => {
    expect(formatMoney(0)).toBe('0 đ');
  });

  it('should_not_group_amounts_below_one_thousand', () => {
    expect(formatMoney(500)).toBe('500 đ');
  });
});

describe('MoneyPipe', () => {
  it('should_format_like_formatMoney', () => {
    expect(new MoneyPipe().transform(2000)).toBe('2.000 đ');
  });
});
