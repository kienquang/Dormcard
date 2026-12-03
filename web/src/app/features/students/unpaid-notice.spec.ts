import { Card } from '../../core/models';
import { paymentHint } from './unpaid-notice';

describe('payment hint for unpaid invoices', () => {
  const card = { state: 1, balance: 100000, blacklisted: false } as Card;

  it('should_say_the_balance_is_enough', () => {
    expect(paymentHint(card, 100000)).toContain('đủ để đóng');
  });

  it('should_say_how_much_is_missing', () => {
    expect(paymentHint(card, 131500)).toContain('còn thiếu 31.500');
  });

  it('should_warn_about_a_blocked_card', () => {
    expect(paymentHint({ ...card, blacklisted: true }, 1)).toContain('không dùng được');
  });

  it('should_ask_for_a_card_when_there_is_none', () => {
    expect(paymentHint(undefined, 1)).toContain('chưa có thẻ');
  });
});
