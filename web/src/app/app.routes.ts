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
import { STAFF_AREA, STUDENT_NAV } from './layout/nav';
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
    canActivate: [roleGuard('ADMIN', 'MANAGER', 'CASHIER'), agReadyGuard],
    data: { byRole: STAFF_AREA },
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'dashboard' },
      {
        // Việc nội trú và an ninh: quản trị và quản lý KTX.
        path: '',
        canActivate: [roleGuard('ADMIN', 'MANAGER')],
        children: [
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
          {
            path: 'requests',
            loadComponent: () => import('./features/requests/requests.page').then((m) => m.RequestsPage),
          },
          list('access-logs', 'Ra vào', '/api/access-logs?size=100', ACCESS_COLUMNS, ACCESS_FILTERS),
          { path: 'alerts', loadComponent: () => import('./features/security/alerts.page').then((m) => m.AlertsPage) },
        ],
      },
      {
        // Tra cứu khoản thu và giao dịch: ba vai trò đều xem được.
        path: '',
        canActivate: [roleGuard('ADMIN', 'MANAGER', 'CASHIER')],
        children: [
          {
            path: 'transactions',
            loadComponent: () => import('./features/finance/transactions.page').then((m) => m.TransactionsPage),
          },
          {
            path: 'invoices',
            loadComponent: () => import('./features/finance/invoices.page').then((m) => m.InvoicesPage),
          },
        ],
      },
      {
        path: '',
        canActivate: [roleGuard('ADMIN', 'CASHIER')],
        children: [catalog('meter-readings', 'Công tơ', '/api/meter-readings', METER_COLUMNS, METER_CATALOG, METER_FILTERS)],
      },
      {
        // Cấu hình, thẻ, tài chính và hệ thống: chỉ quản trị.
        path: '',
        canActivate: [roleGuard('ADMIN')],
        children: [
          { path: 'users', loadComponent: () => import('./features/users/users.page').then((m) => m.UsersPage) },
          {
            path: 'card-stock',
            loadComponent: () => import('./features/cards/card-stock.page').then((m) => m.CardStockPage),
          },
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
          catalog('tariffs', 'Đơn giá', '/api/tariffs', TARIFF_COLUMNS, TARIFF_CATALOG, TARIFF_FILTERS),
          {
            path: 'billing',
            loadComponent: () => import('./features/finance/billing-period.page').then((m) => m.BillingPeriodPage),
          },
          {
            path: 'blacklist',
            loadComponent: () => import('./features/security/blacklist.page').then((m) => m.BlacklistPage),
          },
          {
            path: 'room-fees',
            loadComponent: () => import('./features/finance/room-fees.page').then((m) => m.RoomFeesPage),
          },
          {
            path: 'monthly-report',
            loadComponent: () => import('./features/finance/monthly-report.page').then((m) => m.MonthlyReportPage),
          },
          { path: 'audit', loadComponent: () => import('./features/security/audit.page').then((m) => m.AuditPage) },
        ],
      },
      { path: '**', redirectTo: 'dashboard' },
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
