import { initialsOf, isExpired, viDate } from './profile';

describe('student profile helpers', () => {
  it('should_take_initials_from_the_last_two_words', () => {
    expect(initialsOf('  Phạm Văn Hùng ')).toBe('VH');
  });

  it('should_take_one_initial_for_a_single_word', () => {
    expect(initialsOf('Hùng')).toBe('H');
  });

  it('should_format_an_api_date_for_display', () => {
    expect(viDate('2004-10-16')).toBe('16/10/2004');
  });

  it('should_keep_the_contract_valid_on_its_last_day', () => {
    expect(isExpired('2026-11-25', new Date(2026, 10, 25, 23, 0))).toBeFalse();
  });

  it('should_expire_the_contract_the_day_after', () => {
    expect(isExpired('2026-11-24', new Date(2026, 10, 25))).toBeTrue();
  });
});
