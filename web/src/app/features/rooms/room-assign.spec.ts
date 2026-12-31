import { Room, Student } from '../../core/models';
import { freePlaces, planAssignment } from './room-assign';

function student(id: number, code: string, className: string | null = 'CT7C'): Student {
  return {
    id, studentCode: code, fullName: code, dateOfBirth: '2004-01-01', className, roomId: null,
    contractEnd: '2027-06-30', roomCode: null, buildingCode: null,
  };
}

function room(id: number, building: string, code: string, capacity: number, occupied = 0): Room {
  return { id, buildingId: 1, buildingCode: building, code, capacity, occupied };
}

describe('room assignment plan', () => {
  it('should_fill_rooms_in_order_of_building_and_code', () => {
    const plan = planAssignment(
      [student(1, 'A'), student(2, 'B'), student(3, 'C')],
      [room(2, 'A1', 'P102', 2), room(1, 'A1', 'P101', 1)],
    );

    expect(plan.map((p) => p.room?.id)).toEqual([1, 2, 2]);
  });

  it('should_use_only_the_free_places_of_a_partly_filled_room', () => {
    const plan = planAssignment([student(1, 'A'), student(2, 'B')], [room(1, 'A1', 'P101', 4, 3), room(2, 'A1', 'P102', 4)]);

    expect(plan.map((p) => p.room?.id)).toEqual([1, 2]);
  });

  it('should_leave_students_without_a_room_when_seats_run_out', () => {
    const plan = planAssignment([student(1, 'A'), student(2, 'B')], [room(1, 'A1', 'P101', 1)]);

    expect(plan.map((p) => p.room?.id ?? null)).toEqual([1, null]);
  });

  it('should_keep_classmates_together', () => {
    const plan = planAssignment([student(1, 'A1', 'CT8'), student(2, 'A2', 'CT7'), student(3, 'A3', 'CT8')], [room(1, 'A1', 'P101', 3)]);

    expect(plan.map((p) => p.student.className)).toEqual(['CT7', 'CT8', 'CT8']);
  });

  it('should_count_no_free_places_in_a_full_room', () => {
    expect(freePlaces(room(1, 'A1', 'P101', 2, 2))).toBe(0);
  });
});
