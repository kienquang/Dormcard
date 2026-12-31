import { Component, computed, effect, input, output, signal } from '@angular/core';
import { AgGridAngular } from 'ag-grid-angular';
import {
  ColDef,
  GridApi,
  GridReadyEvent,
  RowClassParams,
  RowClickedEvent,
  RowDoubleClickedEvent,
  RowSelectionOptions,
} from 'ag-grid-community';

import { pageItems } from './page-items';

const PAGE_SIZE_OPTIONS = [10, 20, 50, 100];
const DEFAULT_PAGE_SIZE = 20;

/**
 * Bảng dữ liệu dùng chung (AG Grid) cho mọi màn hình của cổng quản trị và cổng sinh viên, để cách lọc, sắp xếp,
 * phân trang và giao diện thống nhất. Dữ liệu nạp sẵn ở phía trình duyệt; ô tìm nhanh truyền qua quickFilter.
 */
@Component({
  selector: 'app-grid',
  // Bảng phân trang lấp phần còn lại của màn hình và cuộn bên trong; bảng không phân trang cao theo số dòng.
  host: { '[class.fill-grid]': 'pagination()' },
  imports: [AgGridAngular],
  template: `
    <ag-grid-angular
      [rowData]="rowData()"
      [columnDefs]="columnDefs()"
      [defaultColDef]="defaultColDef"
      [pagination]="pagination()"
      [paginationPageSize]="size()"
      [suppressPaginationPanel]="true"
      [quickFilterText]="quickFilter()"
      [suppressCellFocus]="true"
      [getRowClass]="rowClassOf"
      [rowSelection]="selection()"
      [domLayout]="pagination() ? 'normal' : 'autoHeight'"
      (gridReady)="onGridReady($event)"
      (paginationChanged)="syncPager()"
      (selectionChanged)="onSelectionChanged()"
      (rowClicked)="onRowClicked($event)"
      (rowDoubleClicked)="onRowDoubleClicked($event)"
    />
    @if (pagination() && total() > 0) {
      <div class="grid-pager">
        <span>Hiển thị <b>{{ firstRow() }} - {{ lastRow() }}</b> trên tổng số <b>{{ total() }}</b> kết quả</span>
        <nav class="pager-controls" aria-label="Phân trang">
          <button type="button" class="pager-btn" aria-label="Trang trước" [disabled]="page() <= 1" (click)="goTo(page() - 1)">‹</button>
          @for (item of items(); track $index) {
            @if (item === 'gap-start' || item === 'gap-end') {
              <span class="pager-gap" aria-hidden="true">…</span>
            } @else {
              <button
                type="button"
                class="pager-btn"
                [class.active]="item === page()"
                [attr.aria-current]="item === page() ? 'page' : null"
                (click)="goTo(item)"
              >{{ item }}</button>
            }
          }
          <button type="button" class="pager-btn" aria-label="Trang sau" [disabled]="page() >= totalPages()" (click)="goTo(page() + 1)">›</button>
          <select class="pager-size" aria-label="Số dòng mỗi trang" [value]="size()" (change)="changeSize($event)">
            @for (option of pageSizeOptions; track option) {
              <option [value]="option" [selected]="option === size()">{{ option }} / trang</option>
            }
          </select>
          <label class="pager-jump">Đến trang
            <input type="text" inputmode="numeric" aria-label="Đến trang" (keydown.enter)="jump($event)" />
          </label>
        </nav>
      </div>
    }
  `,
})
export class AppGrid<T> {
  readonly rowData = input<T[]>([]);
  readonly columnDefs = input.required<ColDef<T>[]>();
  readonly quickFilter = input('');
  readonly pagination = input(true);
  readonly pageSize = input(DEFAULT_PAGE_SIZE);
  /** Hàng bấm được (con trỏ tay, tô sáng khi rê chuột). */
  readonly clickable = input(false);
  /** Lớp CSS thêm cho từng hàng, ví dụ để tô đỏ phiếu quá hạn. */
  readonly rowClass = input<(row: T) => string | undefined>();

  /** Hiện ô tick ở đầu mỗi dòng và ô chọn tất cả ở tiêu đề. */
  readonly selectable = input(false);
  /** Dòng nào không được tick (ô bị khóa, không bị chọn khi bấm chọn tất cả). Mặc định mọi dòng đều tick được. */
  readonly rowSelectable = input<(row: T) => boolean>(() => true);

  readonly rowClicked = output<T>();
  readonly selectionChanged = output<T[]>();
  readonly rowDoubleClicked = output<T>();

  protected readonly pageSizeOptions = PAGE_SIZE_OPTIONS;

  protected readonly selection = computed<RowSelectionOptions<T> | undefined>(() => {
    const canSelect = this.rowSelectable();
    return this.selectable()
      ? {
          mode: 'multiRow',
          checkboxes: true,
          headerCheckbox: true,
          // Chỉ tick được bằng ô vuông, bấm vào dòng vẫn dành cho xem chi tiết.
          enableClickSelection: false,
          selectAll: 'filtered',
          isRowSelectable: (node) => (node.data ? canSelect(node.data) : false),
        }
      : undefined;
  });

  /** Số dòng mỗi trang đang chọn; khởi tạo từ pageSize nhưng người dùng đổi được trên thanh phân trang. */
  protected readonly size = signal(DEFAULT_PAGE_SIZE);
  protected readonly page = signal(1);
  protected readonly totalPages = signal(0);
  protected readonly total = signal(0);
  protected readonly firstRow = computed(() => (this.total() === 0 ? 0 : (this.page() - 1) * this.size() + 1));
  protected readonly lastRow = computed(() => Math.min(this.page() * this.size(), this.total()));
  protected readonly items = computed(() => pageItems(this.page(), this.totalPages()));

  private api?: GridApi<T>;

  constructor() {
    effect(() => this.size.set(this.pageSize()));
  }

  protected onGridReady(event: GridReadyEvent<T>): void {
    this.api = event.api;
    this.syncPager();
  }

  /** Đọc lại vị trí phân trang từ AG Grid (đổi trang, lọc, sắp xếp, nạp dữ liệu đều gọi vào đây). */
  protected syncPager(): void {
    if (!this.api) {
      return;
    }
    this.page.set(this.api.paginationGetCurrentPage() + 1);
    this.totalPages.set(this.api.paginationGetTotalPages());
    this.total.set(this.api.paginationGetRowCount());
  }

  protected onSelectionChanged(): void {
    this.selectionChanged.emit(this.api?.getSelectedRows() ?? []);
  }

  protected goTo(page: number): void {
    this.api?.paginationGoToPage(Math.min(Math.max(page, 1), this.totalPages()) - 1);
  }

  protected changeSize(event: Event): void {
    this.size.set(Number((event.target as HTMLSelectElement).value));
  }

  protected jump(event: Event): void {
    const input = event.target as HTMLInputElement;
    const page = Number.parseInt(input.value, 10);
    if (Number.isFinite(page)) {
      this.goTo(page);
    }
    input.value = '';
  }
  protected readonly defaultColDef: ColDef<T> = {
    // Không để AG tự suy ra kiểu dữ liệu: cột boolean sẽ bị vẽ thành checkbox và bỏ qua valueFormatter.
    cellDataType: false,
    sortable: true,
    filter: true,
    resizable: true,
    flex: 1,
    minWidth: 100,
  };

  protected readonly rowClassOf = (params: RowClassParams<T>): string | undefined => {
    const classes = [this.clickable() ? 'row-clickable' : '', params.data ? this.rowClass()?.(params.data) ?? '' : ''];
    return classes.filter(Boolean).join(' ') || undefined;
  };

  protected onRowClicked(event: RowClickedEvent<T>): void {
    if (event.data && this.clickable()) {
      this.rowClicked.emit(event.data);
    }
  }

  protected onRowDoubleClicked(event: RowDoubleClickedEvent<T>): void {
    if (event.data) {
      this.rowDoubleClicked.emit(event.data);
    }
  }
}
