import { Invoice } from './invoice-formula';
import { UNKNOWN_ROOM, buildingOf, byRoom, byStudent, totalsOf } from './invoice-summary';

const invoice = (studentId: number, kind: string, amount: number, paid: boolean, roomCode: string | null): Invoice => ({
  id: amount,
  studentId,
  studentCode: `SV${studentId}`,
  fullName: 'A',
  kind,
  period: '2026-12',
  amount,
  paid,
  paidTransactionId: null,
  detail: roomCode === null ? null : {
    roomCode, previousReading: null, currentReading: null, quantity: 1, unitPrice: amount, occupants: 1,
  },
});

const INVOICES = [
  invoice(1, 'ROOM', 300, true, 'A1-101'),
  invoice(1, 'ELECTRIC', 50, false, 'A1-101'),
  invoice(2, 'WATER', 20, true, 'A1-101'),
  invoice(3, 'ROOM', 400, false, null),
];

describe('invoice summaries', () => {
  it('should_total_money_and_count_students_who_still_owe', () => {
    expect(totalsOf(INVOICES)).toEqual({ billed: 770, paid: 320, remaining: 450, students: 3, owingStudents: 2 });
  });

  it('should_put_each_student_on_one_line_with_every_kind', () => {
    expect(byStudent(INVOICES)[0]).toEqual({
      studentId: 1, studentCode: 'SV1', fullName: 'A', roomCode: 'A1-101',
      room: 300, electric: 50, water: 0, total: 350, remaining: 50,
    });
  });

  it('should_group_rooms_and_keep_invoices_without_a_room_apart', () => {
    expect(byRoom(INVOICES)).toEqual([
      { roomCode: 'A1-101', students: 2, owingStudents: 1, total: 370, paid: 320, remaining: 50 },
      { roomCode: UNKNOWN_ROOM, students: 1, owingStudents: 1, total: 400, paid: 0, remaining: 400 },
    ]);
  });

  it('should_read_the_building_from_the_room_code', () => {
    expect([buildingOf('A1-101'), buildingOf(UNKNOWN_ROOM)]).toEqual(['A1', UNKNOWN_ROOM]);
  });
});
