import { AdminApi } from '../../core/admin.api';
import { errorMessage } from '../../core/error-messages';
import { Page, Room, Student } from '../../core/models';

/** Số hồ sơ lấy mỗi lần; máy chủ giới hạn 100. */
const PAGE_SIZE = 100;

export interface Placement {
  student: Student;
  /** Null khi hết chỗ trống. */
  room: Room | null;
}

export interface AssignOutcome {
  studentId: number;
  error: string | null;
}

/** Chỗ còn trống của một phòng. */
export function freePlaces(room: Room): number {
  return Math.max(0, room.capacity - room.occupied);
}

/**
 * Chia tự động: xếp sinh viên cùng lớp gần nhau (theo lớp rồi mã SV) và lấp đầy lần lượt từng phòng còn chỗ theo
 * tòa, mã phòng. Sinh viên không còn chỗ có room là null.
 */
export function planAssignment(students: Student[], rooms: Room[]): Placement[] {
  const ordered = [...students].sort(
    (a, b) => (a.className ?? '').localeCompare(b.className ?? '') || a.studentCode.localeCompare(b.studentCode),
  );
  const seats = [...rooms]
    .sort((a, b) => a.buildingCode.localeCompare(b.buildingCode) || a.code.localeCompare(b.code))
    .flatMap((room) => Array.from({ length: freePlaces(room) }, () => room));
  return ordered.map((student, index) => ({ student, room: seats[index] ?? null }));
}

/** Mọi sinh viên chưa có phòng và còn hạn hợp đồng, lấy hết các trang. */
export async function loadUnhoused(api: AdminApi): Promise<Student[]> {
  const students: Student[] = [];
  let total = 0;
  do {
    const page = await api.get<Page<Student>>(
      `/api/students?unhoused=true&size=${PAGE_SIZE}&page=${Math.floor(students.length / PAGE_SIZE)}`,
    );
    students.push(...page.items);
    total = page.total;
    if (page.items.length === 0) {
      break;
    }
  } while (students.length < total);
  return students;
}

/** Xếp lần lượt từng sinh viên qua API nội trú (nhận phòng) để giữ nguyên kiểm tra và nhật ký của máy chủ. */
export async function assignRooms(
  api: AdminApi,
  placements: Placement[],
  onProgress: (outcome: AssignOutcome) => void,
): Promise<void> {
  for (const { student, room } of placements) {
    if (!room) {
      continue;
    }
    let error: string | null = null;
    try {
      await api.post(`/api/students/${student.id}/residency`, { type: 'CHECK_IN', roomId: room.id });
    } catch (failure) {
      error = errorMessage(failure);
    }
    onProgress({ studentId: student.id, error });
  }
}
