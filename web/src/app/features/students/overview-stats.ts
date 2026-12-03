/** Số liệu tóm tắt trên đầu hồ sơ. */
export interface AccessStat {
  timestamp: number;
  result: number;
}

export function unpaidTotal(invoices: { amount: number; paid: boolean }[]): number {
  return invoices.filter((invoice) => !invoice.paid).reduce((sum, invoice) => sum + invoice.amount, 0);
}

/** Lượt ra vào và số vi phạm kể từ đầu tháng (theo giờ máy). timestamp là epoch giây. */
export function monthAccess(events: AccessStat[], today = new Date()): { total: number; violations: number } {
  const monthStart = new Date(today.getFullYear(), today.getMonth(), 1).getTime() / 1000;
  const inMonth = events.filter((event) => event.timestamp >= monthStart);
  return { total: inMonth.length, violations: inMonth.filter((event) => event.result === 1).length };
}
