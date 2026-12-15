import { Route, Routes } from '@angular/router';
import { ColDef } from 'ag-grid-community';

import { agReadyGuard, guestGuard, homeGuard, loggedInGuard, roleGuard } from './core/guards';
import {
  ACCESS_COLUMNS,
  BUILDING_COLUMNS,
  METER_COLUMNS,
  ROOM_COLUMNS,
  TARIFF_COLUMNS,
  TERMINAL_COLUMNS,
} from './features/list/columns';
import {
  ACCESS_FILTERS,
  METER_FILTERS,
  ROOM_FILTERS,
  TARIFF_FILTERS,
  TERMINAL_FILTERS,
} from './features/list/filter-defs';
import { FilterDef } from './shared/filter/filters';
import {
  BUILDING_CATALOG,
  CatalogConfig,
  METER_CATALOG,
  ROOM_CATALOG,
  TARIFF_CATALOG,
  TERMINAL_CATALOG,
} from './features/catalog/catalog';
import { ADMIN_NAV, STUDENT_NAV, TERMINAL_NAV } from './layout/nav';
import { Shell } from './layout/shell';
import { Row } from './shared/grid/grid-columns';

/** Một màn danh sách: đường dẫn, tiêu đề, API nguồn và cột. */
function list(path: string, title: string, source: string, columns: ColDef<Row>[], filters: FilterDef[]): Route {
  return {
    path,
    data: { title, source, columns, filters },
    loadComponent: () => import('./features/list/list.page').then((m) => m.ListPage),
  };
}

/** Một màn danh mục có thêm, xem, sửa trong hộp thoại. */
function catalog(
  path: string,
  title: string,
  source: string,
  columns: ColDef<Row>[],
  config: CatalogConfig,
  filters: FilterDef[] = [],
): Route {
  return {
    path,
    data: { title, source, columns, config, filters },
    loadComponent: () => import('./features/catalog/catalog.page').then((m) => m.CatalogPage),
  };
}

const placeholder = () => import('./features/placeholder/placeholder.page').then((m) => m.PlaceholderPage);

export const routes: Routes = [
  {
    path: 'login',
    canActivate: [guestGuard],
    loadComponent: () => import('./features/auth/login.page').then((m) => m.LoginPage),
  },
  {
    path: 'change-password',
    canActivate: [loggedInGuard],
    loadComponent: () => import('./features/auth/change-password.page').then((m) => m.ChangePasswordPage),
  },
  {
    path: 'admin',
    component: Shell,
    canActivate: [roleGuard('ADMIN'), agReadyGuard],
    data: { brand: 'Quản lý ký túc xá', nav: ADMIN_NAV },
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'dashboard' },
      {
        path: 'dashboard',
        loadComponent: () => import('./features/dashboard/dashboard.page').then((m) => m.DashboardPage),
      },
      {
        path: 'students',
        loadComponent: () => import('./features/students/students.page').then((m) => m.StudentsPage),
      },
      {
        path: 'students/:id',
        loadComponent: () => import('./features/students/student-detail.page').then((m) => m.StudentDetailPage),
      },
      catalog('buildings', 'Tòa nhà', '/api/buildings', BUILDING_COLUMNS, BUILDING_CATALOG),
      catalog('rooms', 'Phòng', '/api/rooms', ROOM_COLUMNS, ROOM_CATALOG, ROOM_FILTERS),
      { path: 'requests', loadComponent: () => import('./features/requests/requests.page').then((m) => m.RequestsPage) },
      { path: 'users', loadComponent: () => import('./features/users/users.page').then((m) => m.UsersPage) },
      { path: 'cards', loadComponent: () => import('./features/cards/cards.page').then((m) => m.CardsPage) },
      {
        path: 'card-scan',
        loadComponent: () => import('./features/cards/card-scan.page').then((m) => m.CardScanPage),
      },
      {
        path: 'cards/issue',
        loadComponent: () => import('./features/cards/card-issue.page').then((m) => m.CardIssuePage),
      },
      {
        path: 'cards/:id',
        loadComponent: () => import('./features/cards/card-detail.page').then((m) => m.CardDetailPage),
      },
      {
        path: 'simulator',
        loadComponent: () => import('./features/simulator/simulator.page').then((m) => m.SimulatorPage),
      },
      catalog('terminals', 'Thiết bị đầu cuối', '/api/terminals', TERMINAL_COLUMNS, TERMINAL_CATALOG, TERMINAL_FILTERS),
      {
        path: 'transactions',
        loadComponent: () => import('./features/finance/transactions.page').then((m) => m.TransactionsPage),
      },
      list('access-logs', 'Ra vào', '/api/access-logs?size=100', ACCESS_COLUMNS, ACCESS_FILTERS),
      catalog('meter-readings', 'Công tơ', '/api/meter-readings', METER_COLUMNS, METER_CATALOG, METER_FILTERS),
      catalog('tariffs', 'Đơn giá', '/api/tariffs', TARIFF_COLUMNS, TARIFF_CATALOG, TARIFF_FILTERS),
      { path: 'invoices', loadComponent: () => import('./features/finance/invoices.page').then((m) => m.InvoicesPage) },
      {
        path: 'blacklist',
        loadComponent: () => import('./features/security/blacklist.page').then((m) => m.BlacklistPage),
      },
      { path: 'alerts', loadComponent: () => import('./features/security/alerts.page').then((m) => m.AlertsPage) },
      {
        path: 'room-fees',
        loadComponent: () => import('./features/finance/room-fees.page').then((m) => m.RoomFeesPage),
      },
      {
        path: 'monthly-report',
        loadComponent: () => import('./features/finance/monthly-report.page').then((m) => m.MonthlyReportPage),
      },
      { path: 'audit', loadComponent: () => import('./features/security/audit.page').then((m) => m.AuditPage) },
      { path: '**', redirectTo: 'dashboard' },
    ],
  },
  {
    // Phần của P4: thêm màn phát hành, cổng, thu phí vào features/terminal và khai báo route con tại đây.
    path: 'terminal',
    component: Shell,
    canActivate: [roleGuard('GUARD', 'CASHIER')],
    data: { brand: 'Thiết bị đầu cuối', nav: TERMINAL_NAV },
    children: [
      {
        path: '',
        pathMatch: 'full',
        data: { title: 'Thiết bị đầu cuối', message: 'Các màn hình cổng và thu phí do P4 phát triển.' },
        loadComponent: placeholder,
      },
    ],
  },
  {
    path: 'student',
    component: Shell,
    canActivate: [roleGuard('STUDENT'), agReadyGuard],
    data: { brand: 'Sinh viên', nav: STUDENT_NAV },
    children: [
      {
        path: '',
        pathMatch: 'full',
        loadComponent: () => import('./features/portal/student-home.page').then((m) => m.StudentHomePage),
      },
    ],
  },
  { path: '', pathMatch: 'full', canActivate: [homeGuard], children: [] },
  { path: '**', canActivate: [homeGuard], children: [] },
];
