/** Chữ viết tắt cho ảnh đại diện: chữ cái đầu của hai từ cuối trong họ tên. */
export function initialsOf(fullName: string): string {
  return fullName
    .trim()
    .split(/\s+/)
    .slice(-2)
    .map((word) => word.charAt(0).toUpperCase())
    .join('');
}

export { viDate } from '../../shared/format';

/** Hợp đồng còn hiệu lực đến hết ngày contractEnd. */
export function isExpired(contractEnd: string, today = new Date()): boolean {
  const pad = (value: number) => String(value).padStart(2, '0');
  const iso = `${today.getFullYear()}-${pad(today.getMonth() + 1)}-${pad(today.getDate())}`;
  return contractEnd < iso;
}
