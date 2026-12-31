import { Card } from '../../core/models';
import { applyFilters } from '../../shared/filter/filters';
import { STUDENT_FILTERS } from '../list/filter-defs';
import { canIssueCard, cardStatusOf, pickCard, presenceOf, withCards, withPresence } from './student-cards';

const TODAY = '2026-12-13';

function card(overrides: Partial<Card> = {}): Card {
  return {
    cardId: 'AAAAAAAAAAAA0001',
    studentId: 1,
    studentCode: 'SV1',
    fullName: 'A',
    state: 1,
    balance: 0,
    lastCounter: 0,
    blacklisted: false,
    needsReconciliation: false,
    ...overrides,
  };
}

describe('student card status', () => {
  it('should_say_none_when_the_student_has_no_card', () => {
    expect(cardStatusOf(null, '2027-06-30', TODAY)).toBe('none');
  });

  it('should_say_active_for_a_working_card_in_a_valid_contract', () => {
    expect(cardStatusOf(card(), '2027-06-30', TODAY)).toBe('active');
  });

  it('should_say_locked_for_a_locked_card', () => {
    expect(cardStatusOf(card({ state: 2 }), '2027-06-30', TODAY)).toBe('locked');
  });

  it('should_say_blocked_for_a_reported_lost_card_even_if_it_is_active', () => {
    expect(cardStatusOf(card({ blacklisted: true }), '2027-06-30', TODAY)).toBe('blocked');
  });

  it('should_say_expired_when_the_contract_has_ended', () => {
    expect(cardStatusOf(card(), '2026-12-12', TODAY)).toBe('expired');
  });

  it('should_still_be_active_on_the_last_day_of_the_contract', () => {
    expect(cardStatusOf(card(), TODAY, TODAY)).toBe('active');
  });

  it('should_say_terminated_before_anything_else', () => {
    expect(cardStatusOf(card({ state: 3, blacklisted: true }), '2020-01-01', TODAY)).toBe('terminated');
  });
});

describe('who can be issued a card', () => {
  it('should_allow_students_without_a_card_or_with_a_cancelled_one', () => {
    expect(canIssueCard('none')).toBeTrue();
    expect(canIssueCard('terminated')).toBeTrue();
  });

  it('should_refuse_students_who_still_hold_a_card', () => {
    for (const status of ['active', 'locked', 'blocked', 'expired']) {
      expect(canIssueCard(status)).toBeFalse();
    }
  });
});

describe('choosing the card to show', () => {
  it('should_prefer_the_card_in_use_over_a_cancelled_one', () => {
    const live = card({ cardId: 'LIVE' });

    expect(pickCard([card({ cardId: 'OLD', state: 3 }), live])).toBe(live);
  });

  it('should_fall_back_to_the_newest_cancelled_card', () => {
    const newest = card({ cardId: 'NEWEST', state: 3 });

    expect(pickCard([newest, card({ cardId: 'OLDEST', state: 3 })])).toBe(newest);
  });

  it('should_ignore_a_blank_card_that_was_never_issued', () => {
    expect(pickCard([card({ state: 0 })])).toBeNull();
  });
});

describe('students with their cards', () => {
  const students = [
    { id: 1, contractEnd: '2027-06-30' },
    { id: 2, contractEnd: '2027-06-30' },
    { id: 3, contractEnd: '2027-06-30' },
  ];
  const cards = [card({ studentId: 1, balance: 70000 }), card({ cardId: 'T', studentId: 2, state: 3 })];

  it('should_attach_the_card_id_status_and_balance_to_each_student', () => {
    const rows = withCards(students, cards, TODAY);

    expect(rows[0]).toEqual(jasmine.objectContaining({ cardId: 'AAAAAAAAAAAA0001', cardStatus: 'active', cardBalance: 70000 }));
    expect(rows[1]).toEqual(jasmine.objectContaining({ cardId: 'T', cardStatus: 'terminated' }));
    expect(rows[2]).toEqual(jasmine.objectContaining({ cardId: null, cardStatus: 'none', cardBalance: null }));
  });

  it('should_filter_the_student_list_by_card_status', () => {
    const rows = withCards(students, cards, TODAY);

    const cancelled = applyFilters(rows, STUDENT_FILTERS, { cardStatus: 'terminated' });
    const without = applyFilters(rows, STUDENT_FILTERS, { cardStatus: 'none' });

    expect(cancelled.map((row) => row['id'])).toEqual([2]);
    expect(without.map((row) => row['id'])).toEqual([3]);
  });
});

describe('presence from the latest gate scan', () => {
  it('should_be_inside_after_an_enter_scan_and_outside_after_an_exit_scan', () => {
    expect(presenceOf(1)).toBe('inside');
    expect(presenceOf(2)).toBe('outside');
  });

  it('should_be_unknown_without_any_scan', () => {
    expect(presenceOf(undefined)).toBe('unknown');
  });

  it('should_attach_presence_by_card_id_and_leave_students_without_card_unknown', () => {
    const rows = withPresence(
      [{ id: 1, cardId: 'AAAAAAAAAAAA0001' }, { id: 2, cardId: null }],
      [{ cardId: 'AAAAAAAAAAAA0001', direction: 1, timestamp: 100 }],
    );

    expect(rows.map((row) => row['presence'])).toEqual(['inside', 'unknown']);
    expect(rows[0]['presenceAt']).toBe(100);
  });
});
