const pad = (value: number) => String(value).padStart(2, '0');

/** Từ ngày đầu tháng đến ngày đã cho, dạng yyyy-MM-dd theo giờ máy. */
export function monthRange(today: Date): { from: string; to: string } {
  const month = `${today.getFullYear()}-${pad(today.getMonth() + 1)}`;
  return { from: `${month}-01`, to: `${month}-${pad(today.getDate())}` };
}
