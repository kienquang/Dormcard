/** Một ô trên thanh phân trang: số trang, hoặc dấu "…" thay cho các trang bị ẩn. */
export type PageItem = number | 'gap-start' | 'gap-end';

const SIBLINGS = 2;
const FULL_LIST_LIMIT = 7;

/**
 * Danh sách ô của thanh phân trang kiểu Ant Design: luôn có trang đầu và trang cuối, quanh trang hiện tại có
 * {@link SIBLINGS} trang mỗi bên, phần còn lại thu gọn thành "…".
 */
export function pageItems(current: number, totalPages: number): PageItem[] {
  if (totalPages <= FULL_LIST_LIMIT) {
    return Array.from({ length: totalPages }, (_, index) => index + 1);
  }
  const start = Math.max(2, current - SIBLINGS);
  const end = Math.min(totalPages - 1, current + SIBLINGS);
  const items: PageItem[] = [1];
  if (start > 2) {
    items.push('gap-start');
  }
  for (let page = start; page <= end; page++) {
    items.push(page);
  }
  if (end < totalPages - 1) {
    items.push('gap-end');
  }
  items.push(totalPages);
  return items;
}
