import { Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ColDef } from 'ag-grid-community';

import { AdminApi } from '../../core/admin.api';
import { errorMessage } from '../../core/error-messages';
import { METER_KIND_LABELS } from '../../core/labels';
import { MoneyPipe } from '../../core/money.pipe';
import { ToastService } from '../../core/toast.service';
import { PageHeader } from '../../layout/page-header';
import { FilterBar } from '../../shared/filter/filter-bar';
import { FilterDef, FilterValues, applyFilters } from '../../shared/filter/filters';
import { AppGrid } from '../../shared/grid/app-grid';
import { Row, moneyColumn, textColumn } from '../../shared/grid/grid-columns';
import { tableColumns } from '../../shared/grid/table-columns';
import { Icon } from '../../shared/ui/icon';
import { SearchBox } from '../../shared/ui/search-box';
import { INVOICE_COLUMNS } from '../list/columns';
import { monthRange } from './dates';
import { Invoice } from './invoice-formula';
import { buildingOf, byRoom, byStudent, roomOf, totalsOf } from './invoice-summary';
import { ReceiptModal } from './receipt-modal';
import { PrintableInvoice, Receipt, invoiceReceipt } from './receipts';

type View = 'rooms' | 'students' | 'detail';

const invoiceOf = (row: Row) => row as unknown as Invoice;

const FILTERS: FilterDef[] = [
  { kind: 'select', key: 'building', label: 'Tòa', value: (row) => buildingOf(roomOf(invoiceOf(row))) },
  { kind: 'select', key: 'room', label: 'Phòng', value: (row) => roomOf(invoiceOf(row)) },
  { kind: 'select', key: 'student', label: 'Sinh viên', value: (row) => invoiceOf(row).studentCode },
  { kind: 'select', key: 'kind', label: 'Loại', labels: METER_KIND_LABELS, value: (row) => invoiceOf(row).kind },
];

const ROOM_COLUMNS: ColDef<Row>[] = [
  textColumn('roomCode', 'Phòng'),
  textColumn('students', 'Số SV'),
  textColumn('owingStudents', 'SV còn nợ'),
  moneyColumn('total', 'Phải thu'),
  moneyColumn('paid', 'Đã thu'),
  moneyColumn('remaining', 'Còn lại'),
];

const STUDENT_COLUMNS: ColDef<Row>[] = [
  textColumn('roomCode', 'Phòng'),
  textColumn('studentCode', 'Mã SV'),
  textColumn('fullName', 'Họ tên', { minWidth: 170 }),
  moneyColumn('room', 'Tiền phòng'),
  moneyColumn('electric', 'Điện'),
  moneyColumn('water', 'Nước'),
  moneyColumn('total', 'Tổng'),
  moneyColumn('remaining', 'Còn nợ'),
];

/** Cách tính xem trong phiếu của từng khoản nên bảng chi tiết không cần cột đó. */
const DETAIL_COLUMNS: ColDef<Row>[] = [
  { colId: 'room', headerName: 'Phòng', valueGetter: ({ data }) => (data ? roomOf(invoiceOf(data)) : '') },
  ...INVOICE_COLUMNS.filter((column) => column.colId !== 'formula'),
];

/** Khoản thu xem theo phòng, theo sinh viên hoặc từng khoản, kèm tổng của phần đang lọc. */
@Component({
  selector: 'app-invoices-page',
  imports: [FormsModule, RouterLink, PageHeader, FilterBar, AppGrid, SearchBox, Icon, ReceiptModal, MoneyPipe],
  template: `
    <div class="page">
      <app-page-header title="Khoản thu">
        <button type="button" (click)="load()"><app-icon name="reload" />Tải lại</button>
        <a class="button-link" routerLink="/admin/billing">Thu tiền theo tháng</a>
      </app-page-header>
      <main class="view fill">
        <div class="kpi-grid">
          <div class="kpi"><span class="kpi-label">Phải thu</span><strong>{{ totals().billed | money }}</strong></div>
          <div class="kpi ok"><span class="kpi-label">Đã thu</span><strong>{{ totals().paid | money }}</strong></div>
          <div class="kpi warn"><span class="kpi-label">Còn lại</span><strong>{{ totals().remaining | money }}</strong></div>
          <div class="kpi">
            <span class="kpi-label">Sinh viên còn nợ</span>
            <strong>{{ totals().owingStudents }}/{{ totals().students }}</strong>
          </div>
        </div>
        <div class="card">
          <div class="tabs" role="tablist">
            @for (tab of tabs; track tab.view) {
              <button type="button" role="tab" [class.active]="view() === tab.view" (click)="view.set(tab.view)">
                {{ tab.label }}
              </button>
            }
          </div>
          <div class="screen-tools">
            <label class="filter">
              <span>Kỳ (để trống là mọi kỳ)</span>
              <input type="month" name="period" [ngModel]="selected()" (ngModelChange)="choose($event)" />
            </label>
            <app-filter-bar [filters]="filters" [rows]="rows()" [(values)]="values" />
            <label class="check">
              <input type="checkbox" name="owingOnly" [ngModel]="owingOnly()" (ngModelChange)="owingOnly.set($event)" />
              Chỉ hiện còn nợ
            </label>
            <app-search-box placeholder="Tìm nhanh trong bảng" [(value)]="keyword" />
          </div>
          @if (loaded() && rows().length === 0 && selected()) {
            <p class="hint">
              Kỳ này chưa có khoản thu.
              <button type="button" class="link" (click)="choose('')">Xem mọi kỳ</button>
            </p>
          } @else if (view() !== 'detail') {
            <p class="hint">Bấm một dòng để xem chi tiết hơn.</p>
          }
          <app-grid
            [rowData]="tableRows()"
            [columnDefs]="columns()"
            [quickFilter]="keyword()"
            [clickable]="view() !== 'detail'"
            (rowClicked)="drill($event)"
          />
        </div>
      </main>
    </div>
    @if (receipt(); as receipt) {
      <app-receipt-modal [receipt]="receipt" (closed)="closeReceipt()" />
    }
  `,
})
export class InvoicesPage implements OnInit {
  /** Kỳ truyền qua đường dẫn, ví dụ từ màn Thu tiền theo tháng. */
  readonly period = input<string>();

  private readonly api = inject(AdminApi);
  private readonly toast = inject(ToastService);

  protected readonly tabs: { view: View; label: string }[] = [
    { view: 'rooms', label: 'Theo phòng' },
    { view: 'students', label: 'Theo sinh viên' },
    { view: 'detail', label: 'Từng khoản' },
  ];
  protected readonly filters = FILTERS;
  protected readonly view = signal<View>('rooms');
  protected readonly selected = signal(monthRange(new Date()).from.slice(0, 7));
  protected readonly rows = signal<Row[]>([]);
  protected readonly loaded = signal(false);
  protected readonly values = signal<FilterValues>({});
  protected readonly owingOnly = signal(false);
  protected readonly keyword = signal('');
  protected readonly receipt = signal<Receipt | null>(null);

  private readonly filtered = computed(() =>
    applyFilters(this.rows(), this.filters, this.values()).map(invoiceOf),
  );
  protected readonly totals = computed(() => totalsOf(this.filtered()));

  protected readonly tableRows = computed<Row[]>(() => {
    const invoices = this.filtered();
    const owing = this.owingOnly();
    switch (this.view()) {
      case 'rooms':
        return byRoom(invoices).filter((row) => !owing || row.remaining > 0);
      case 'students':
        return byStudent(invoices).filter((row) => !owing || row.remaining > 0);
      default:
        return invoices.filter((invoice) => !owing || !invoice.paid) as unknown as Row[];
    }
  });

  private readonly detailColumns = tableColumns(DETAIL_COLUMNS, [
    {
      icon: 'view',
      label: 'In phiếu',
      run: (row) => this.receipt.set(invoiceReceipt(row as unknown as PrintableInvoice)),
    },
  ]);
  private readonly roomColumns = tableColumns(ROOM_COLUMNS);
  private readonly studentColumns = tableColumns(STUDENT_COLUMNS);
  protected readonly columns = computed(() => {
    const view = this.view();
    return view === 'rooms' ? this.roomColumns : view === 'students' ? this.studentColumns : this.detailColumns;
  });

  ngOnInit(): void {
    this.selected.set(this.period() ?? this.selected());
    void this.load();
  }

  protected choose(period: string): void {
    this.selected.set(period);
    this.values.set({});
    void this.load();
  }

  protected async load(): Promise<void> {
    const period = this.selected();
    this.loaded.set(false);
    try {
      const rows = await this.api.list<Row>(period ? `/api/invoices?period=${period}` : '/api/invoices');
      if (period === this.selected()) {
        this.rows.set(rows);
        this.loaded.set(true);
      }
    } catch (error) {
      this.toast.error(errorMessage(error));
    }
  }

  /** Phòng mở ra danh sách sinh viên, sinh viên mở ra từng khoản. */
  protected drill(row: Row): void {
    if (this.view() === 'rooms') {
      this.values.update((values) => ({ ...values, room: String(row['roomCode']) }));
      this.view.set('students');
    } else {
      this.values.update((values) => ({ ...values, student: String(row['studentCode']) }));
      this.view.set('detail');
    }
  }

  protected closeReceipt(): void {
    this.receipt.set(null);
  }
}
