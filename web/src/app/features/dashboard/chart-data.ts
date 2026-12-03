/** Chuyển dữ liệu API thành dữ liệu cho biểu đồ tổng quan. timestamp là epoch giây, tính ngày theo giờ máy. */
export const CHART_DAYS = 7;
const TOPUP = 1;

export interface DayMoney {
  day: string;
  topup: number;
  spend: number;
}

export interface DayAccess {
  day: string;
  valid: number;
  violation: number;
}

export interface BuildingUsage {
  building: string;
  occupied: number;
  free: number;
}

const pad = (value: number) => String(value).padStart(2, '0');
const label = (date: Date) => `${pad(date.getDate())}/${pad(date.getMonth() + 1)}`;

/** Nhãn dd/MM của CHART_DAYS ngày gần nhất, cũ trước, ngày hôm nay cuối cùng. */
export function lastDays(today: Date): string[] {
  return Array.from({ length: CHART_DAYS }, (_, index) =>
    label(new Date(today.getFullYear(), today.getMonth(), today.getDate() - (CHART_DAYS - 1 - index))),
  );
}

const dayOf = (timestamp: number) => label(new Date(timestamp * 1000));
const isRecent = (timestamp: number, today: Date) =>
  timestamp * 1000 >= new Date(today.getFullYear(), today.getMonth(), today.getDate() - (CHART_DAYS - 1)).getTime();

export function dailyMoney(
  transactions: { type: number; amount: number; timestamp: number }[],
  today = new Date(),
): DayMoney[] {
  const recent = transactions.filter((txn) => isRecent(txn.timestamp, today));
  const sum = (day: string, topup: boolean) =>
    recent
      .filter((txn) => dayOf(txn.timestamp) === day && (txn.type === TOPUP) === topup)
      .reduce((total, txn) => total + txn.amount, 0);
  return lastDays(today).map((day) => ({ day, topup: sum(day, true), spend: sum(day, false) }));
}

export function dailyAccess(events: { result: number; timestamp: number }[], today = new Date()): DayAccess[] {
  const recent = events.filter((event) => isRecent(event.timestamp, today));
  const count = (day: string, result: number) =>
    recent.filter((event) => dayOf(event.timestamp) === day && event.result === result).length;
  return lastDays(today).map((day) => ({ day, valid: count(day, 0), violation: count(day, 1) }));
}

/** Số chỗ đang ở và còn trống của từng tòa. */
export function buildingUsage(rooms: { buildingCode: string; capacity: number; occupied: number }[]): BuildingUsage[] {
  const totals = new Map<string, BuildingUsage>();
  for (const room of rooms) {
    const row = totals.get(room.buildingCode) ?? { building: room.buildingCode, occupied: 0, free: 0 };
    row.occupied += room.occupied;
    row.free += Math.max(room.capacity - room.occupied, 0);
    totals.set(room.buildingCode, row);
  }
  return [...totals.values()].sort((a, b) => a.building.localeCompare(b.building));
}
