import { Role } from '../core/models';

/** Mục trong menu bên trái. icon là dữ liệu đường vẽ (thuộc tính d) của biểu tượng SVG 24x24. */
export interface NavItem {
  label: string;
  link: string;
  icon: string;
}

/** Nhóm mục, bấm tiêu đề để mở hoặc đóng. */
export interface NavGroup {
  label: string;
  icon: string;
  children: NavItem[];
}

export type NavEntry = NavItem | NavGroup;

export function isGroup(entry: NavEntry): entry is NavGroup {
  return 'children' in entry;
}

/** Nhãn của nhóm chứa đường dẫn đang mở (kể cả trang con như hồ sơ sinh viên), hoặc undefined. */
export function groupOf(nav: NavEntry[], url: string): string | undefined {
  const path = url.split('?')[0];
  return nav
    .filter(isGroup)
    .find((group) => group.children.some((item) => path === item.link || path.startsWith(`${item.link}/`)))?.label;
}

const ICON_DASHBOARD = 'M4 13h6V4H4zM14 20h6V4h-6zM4 20h6v-3H4z';
const ICON_STUDENTS = 'M9 11a3.5 3.5 0 1 0 0-7 3.5 3.5 0 0 0 0 7M2.5 20a6.5 6.5 0 0 1 13 0M16 4.8a3.5 3.5 0 0 1 0 6.4M18 14.2a6.5 6.5 0 0 1 3.5 5.8';
const ICON_BUILDING = 'M4 21V4h10v17M14 9h6v12M8 8h2M8 12h2M8 16h2M3 21h18';
const ICON_ROOM = 'M4 21V3h16v18M2 21h20M15 12h.01';
const ICON_ACCOUNTS = 'M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8M4 21a8 8 0 0 1 16 0';
const ICON_CARD = 'M2.5 6.5h19v11h-19zM2.5 10h19M6 14.5h4';
const ICON_TERMINAL = 'M3 5h18v14H3zM9 12a2 2 0 1 0 0 .01M14 10h4M14 14h4';
const ICON_WALLET = 'M3 7a2 2 0 0 1 2-2h13v3M3 7v11a2 2 0 0 0 2 2h15V8H5a2 2 0 0 1-2-1zM16 14h.01';
const ICON_DOOR = 'M5 21V4l9-1v18M14 5h5v16M3 21h18M11 12h.01';
const ICON_METER = 'M12 21a9 9 0 1 1 9-9M12 12l4-4M3 12h2M12 3v2';
const ICON_INVOICE = 'M6 3h12v18l-3-2-3 2-3-2-3 2zM9 8h6M9 12h6';
const ICON_BLOCK = 'M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18M5.6 5.6l12.8 12.8';
const ICON_ALERT = 'M12 3l10 18H2zM12 10v5M12 18h.01';
const ICON_LOG = 'M8 6h12M8 12h12M8 18h12M4 6h.01M4 12h.01M4 18h.01';
const ICON_SHIELD = 'M12 3l8 3v6c0 4.5-3.4 7.7-8 9-4.6-1.3-8-4.5-8-9V6z';
const ICON_SETTINGS = 'M4 7h10M18 7h2M4 17h4M12 17h8M16 5v4M10 15v4';

export const ADMIN_NAV: NavEntry[] = [
  { label: 'Tổng quan', link: '/admin/dashboard', icon: ICON_DASHBOARD },
  {
    label: 'Quản lý nội trú',
    icon: ICON_BUILDING,
    children: [
      { label: 'Sinh viên', link: '/admin/students', icon: ICON_STUDENTS },
      { label: 'Yêu cầu của sinh viên', link: '/admin/requests', icon: ICON_LOG },
      { label: 'Tòa nhà', link: '/admin/buildings', icon: ICON_BUILDING },
      { label: 'Phòng', link: '/admin/rooms', icon: ICON_ROOM },
    ],
  },
  {
    label: 'Thẻ và thiết bị',
    icon: ICON_CARD,
    children: [
      { label: 'Kho thẻ', link: '/admin/card-stock', icon: ICON_CARD },
      { label: 'Quẹt thẻ', link: '/admin/card-scan', icon: ICON_DOOR },
      { label: 'Thiết bị đầu cuối', link: '/admin/terminals', icon: ICON_TERMINAL },
      { label: 'Blacklist', link: '/admin/blacklist', icon: ICON_BLOCK },
    ],
  },
  {
    label: 'Tài chính',
    icon: ICON_WALLET,
    children: [
      { label: 'Thu tiền theo tháng', link: '/admin/billing', icon: ICON_INVOICE },
      { label: 'Khoản thu', link: '/admin/invoices', icon: ICON_INVOICE },
      { label: 'Giao dịch', link: '/admin/transactions', icon: ICON_WALLET },
      { label: 'Công tơ', link: '/admin/meter-readings', icon: ICON_METER },
      { label: 'Đơn giá', link: '/admin/tariffs', icon: ICON_INVOICE },
      { label: 'Giá phòng', link: '/admin/room-fees', icon: ICON_ROOM },
      { label: 'Báo cáo tháng', link: '/admin/monthly-report', icon: ICON_LOG },
    ],
  },
  {
    label: 'An ninh',
    icon: ICON_SHIELD,
    children: [
      { label: 'Ra vào', link: '/admin/access-logs', icon: ICON_DOOR },
      { label: 'Cảnh báo', link: '/admin/alerts', icon: ICON_ALERT },
    ],
  },
  {
    label: 'Hệ thống',
    icon: ICON_SETTINGS,
    children: [
      { label: 'Tài khoản', link: '/admin/users', icon: ICON_ACCOUNTS },
      { label: 'Nhật ký', link: '/admin/audit', icon: ICON_LOG },
    ],
  },
  {
    label: 'Công cụ phát triển',
    icon: ICON_TERMINAL,
    children: [{ label: 'Bàn thử thẻ ảo', link: '/admin/simulator', icon: ICON_CARD }],
  },
];

/** Quản lý KTX: việc nội trú và an ninh, chỉ xem phần tài chính. */
export const MANAGER_NAV: NavEntry[] = [
  { label: 'Tổng quan', link: '/admin/dashboard', icon: ICON_DASHBOARD },
  {
    label: 'Quản lý nội trú',
    icon: ICON_BUILDING,
    children: [
      { label: 'Sinh viên', link: '/admin/students', icon: ICON_STUDENTS },
      { label: 'Yêu cầu của sinh viên', link: '/admin/requests', icon: ICON_LOG },
      { label: 'Tòa nhà', link: '/admin/buildings', icon: ICON_BUILDING },
      { label: 'Phòng', link: '/admin/rooms', icon: ICON_ROOM },
    ],
  },
  {
    label: 'An ninh',
    icon: ICON_SHIELD,
    children: [
      { label: 'Ra vào', link: '/admin/access-logs', icon: ICON_DOOR },
      { label: 'Cảnh báo', link: '/admin/alerts', icon: ICON_ALERT },
    ],
  },
  {
    label: 'Tra cứu tài chính',
    icon: ICON_WALLET,
    children: [
      { label: 'Khoản thu', link: '/admin/invoices', icon: ICON_INVOICE },
      { label: 'Giao dịch', link: '/admin/transactions', icon: ICON_WALLET },
    ],
  },
];

/** Thu phí: thu tiền, xem giao dịch và nhập chỉ số công tơ. */
export const CASHIER_NAV: NavEntry[] = [
  { label: 'Khoản thu', link: '/admin/invoices', icon: ICON_INVOICE },
  { label: 'Giao dịch', link: '/admin/transactions', icon: ICON_WALLET },
  { label: 'Công tơ', link: '/admin/meter-readings', icon: ICON_METER },
];

/** Khu vực làm việc của nhân viên: cùng một cây route, menu và tên khu vực đổi theo vai trò. */
export const STAFF_AREA: Partial<Record<Role, { brand: string; nav: NavEntry[] }>> = {
  ADMIN: { brand: 'Quản lý ký túc xá', nav: ADMIN_NAV },
  MANAGER: { brand: 'Quản lý KTX', nav: MANAGER_NAV },
  CASHIER: { brand: 'Thu phí ký túc xá', nav: CASHIER_NAV },
};

export const STUDENT_NAV: NavEntry[] = [{ label: 'Hồ sơ của tôi', link: '/student', icon: ICON_STUDENTS }];
