import { BillingPreview, issueText } from './billing-preview';
import { Invoice } from './invoice-formula';
import { roomBills, roomFormula } from './room-bill';

const detail = (roomCode: string | null) => ({
  roomCode, previousReading: 100, currentReading: 121, quantity: 21, unitPrice: 3000, occupants: 2,
});

const PREVIEW: BillingPreview = {
  period: '2026-12', occupiedRooms: 1, roomsWithReadings: 0, kinds: [], issues: [],
  lines: [{ studentId: 1, kind: 'ELECTRIC', amount: 31500, detail: detail('A1-101') }],
  residents: [
    { studentId: 1, studentCode: 'SV1', fullName: 'A', roomCode: 'A1-101' },
    { studentId: 2, studentCode: 'SV2', fullName: 'B', roomCode: 'A1-102' },
  ],
};

const OLD_ROOM_FEE: Invoice = {
  id: 1, studentId: 1, studentCode: 'SV1', fullName: 'A', kind: 'ROOM', period: '2026-12', amount: 500000,
  paid: false, paidTransactionId: null, detail: null,
};

describe('room bill', () => {
  it('should_merge_created_and_planned_items_of_a_room', () => {
    const [room] = roomBills([OLD_ROOM_FEE], PREVIEW);

    expect(room.amounts).toEqual({ ROOM: 500000, ELECTRIC: 31500, WATER: 0 });
    expect([room.total, room.owing, room.planned]).toEqual([531500, 500000, 1]);
  });

  it('should_keep_an_occupied_room_that_has_nothing_yet', () => {
    expect(roomBills([], PREVIEW).map((room) => room.roomCode)).toEqual(['A1-101', 'A1-102']);
  });

  it('should_explain_how_the_room_amount_was_calculated', () => {
    const [room] = roomBills([], PREVIEW);

    expect(roomFormula('ELECTRIC', room.items)).toContain('Chỉ số 100 → 121: 21 kWh');
  });

  it('should_say_which_month_still_needs_a_reading', () => {
    const issue = { roomCode: 'A1-101', kind: 'WATER', reason: 'NO_PREVIOUS_READING' };

    expect(issueText(issue, '2027-01')).toBe('Cần nhập chỉ số nước tháng 12/2026');
  });
});
