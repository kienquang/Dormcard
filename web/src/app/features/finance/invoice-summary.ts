/** Gộp khoản thu để nhìn theo phòng, theo sinh viên và tính tổng; không gọi API nên kiểm thử được riêng. */
import { Invoice } from './invoice-formula';

export const UNKNOWN_ROOM = 'Không rõ phòng';

/** Phòng ghi trên khoản thu lúc tạo (dạng tòa-phòng); khoản cũ có thể không lưu. */
export function roomOf(invoice: Pick<Invoice, 'detail'>): string {
  return invoice.detail?.roomCode ?? UNKNOWN_ROOM;
}

export function buildingOf(roomCode: string): string {
  const dash = roomCode.lastIndexOf('-');
  return dash > 0 ? roomCode.slice(0, dash) : UNKNOWN_ROOM;
}

export interface Totals {
  billed: number;
  paid: number;
  remaining: number;
  students: number;
  owingStudents: number;
}

const sum = (invoices: Invoice[]) => invoices.reduce((total, invoice) => total + invoice.amount, 0);

export function totalsOf(invoices: Invoice[]): Totals {
  const unpaid = invoices.filter((invoice) => !invoice.paid);
  const billed = sum(invoices);
  const remaining = sum(unpaid);
  return {
    billed,
    paid: billed - remaining,
    remaining,
    students: new Set(invoices.map((invoice) => invoice.studentId)).size,
    owingStudents: new Set(unpaid.map((invoice) => invoice.studentId)).size,
  };
}

function groupBy<K>(invoices: Invoice[], key: (invoice: Invoice) => K): Map<K, Invoice[]> {
  const groups = new Map<K, Invoice[]>();
  for (const invoice of invoices) {
    const group = groups.get(key(invoice));
    if (group) {
      group.push(invoice);
    } else {
      groups.set(key(invoice), [invoice]);
    }
  }
  return groups;
}

export type StudentSummary = {
  studentId: number;
  studentCode: string;
  fullName: string;
  roomCode: string;
  room: number;
  electric: number;
  water: number;
  total: number;
  remaining: number;
};

export function byStudent(invoices: Invoice[]): StudentSummary[] {
  return [...groupBy(invoices, (invoice) => invoice.studentId).values()]
    .map((own) => {
      const kind = (code: string) => sum(own.filter((invoice) => invoice.kind === code));
      const totals = totalsOf(own);
      return {
        studentId: own[0].studentId,
        studentCode: own[0].studentCode,
        fullName: own[0].fullName,
        roomCode: own.map(roomOf).find((code) => code !== UNKNOWN_ROOM) ?? UNKNOWN_ROOM,
        room: kind('ROOM'),
        electric: kind('ELECTRIC'),
        water: kind('WATER'),
        total: totals.billed,
        remaining: totals.remaining,
      };
    })
    .sort((a, b) => a.studentCode.localeCompare(b.studentCode));
}

export type RoomSummary = {
  roomCode: string;
  students: number;
  owingStudents: number;
  total: number;
  paid: number;
  remaining: number;
};

export function byRoom(invoices: Invoice[]): RoomSummary[] {
  return [...groupBy(invoices, roomOf)]
    .map(([roomCode, own]) => {
      const totals = totalsOf(own);
      return {
        roomCode,
        students: totals.students,
        owingStudents: totals.owingStudents,
        total: totals.billed,
        paid: totals.paid,
        remaining: totals.remaining,
      };
    })
    .sort((a, b) => a.roomCode.localeCompare(b.roomCode, 'vi', { numeric: true }));
}
