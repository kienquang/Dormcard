import { viDate, viPeriod } from './format';

describe('Vietnamese date formats', () => {
  it('should_format_an_iso_date', () => {
    expect(viDate('2027-06-30')).toBe('30/06/2027');
  });

  it('should_format_a_billing_period', () => {
    expect(viPeriod('2026-11')).toBe('11/2026');
  });
});
