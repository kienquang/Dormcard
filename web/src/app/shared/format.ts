/** Định dạng ngày kiểu Việt Nam từ chuỗi của API, không qua Date để khỏi lệch múi giờ. */

/** yyyy-MM-dd thành dd/MM/yyyy. */
export function viDate(isoDate: string): string {
  return isoDate.split('-').reverse().join('/');
}

/** Kỳ yyyy-MM thành MM/yyyy. */
export function viPeriod(period: string): string {
  return viDate(period);
}
