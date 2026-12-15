import { Component, computed, input, model, output, signal } from '@angular/core';
import { ColDef } from 'ag-grid-community';

import { PageHeader } from '../../layout/page-header';
import { FilterBar } from '../filter/filter-bar';
import { FilterDef, FilterValues, applyFilters } from '../filter/filters';
import { AppGrid } from '../grid/app-grid';
import { Row } from '../grid/grid-columns';
import { Icon } from './icon';
import { SearchBox } from './search-box';

/**
 * Khung màn danh sách: nút Tải lại và các nút riêng (đánh dấu screen-action), bộ lọc bên trái, ô tìm nhanh bên phải,
 * ghi chú riêng (đánh dấu screen-note) và bảng.
 */
@Component({
  selector: 'app-list-screen',
  imports: [PageHeader, AppGrid, Icon, SearchBox, FilterBar],
  template: `
    <div class="page">
      <app-page-header [title]="title()">
        <button type="button" (click)="reload.emit()"><app-icon name="reload" />Tải lại</button>
        <ng-content select="[screen-action]" />
      </app-page-header>
      <main class="view fill">
        <div class="card">
          <div class="screen-tools">
            <app-filter-bar [filters]="filters()" [rows]="rows()" [(values)]="values" />
            <app-search-box placeholder="Tìm nhanh trong bảng" [(value)]="keyword" />
          </div>
          @if (total() > rows().length) {
            <p class="hint">Chỉ lọc trong {{ rows().length }} bản ghi mới nhất trên tổng {{ total() }}.</p>
          }
          <ng-content select="[screen-note]" />
          <app-grid [rowData]="visible()" [columnDefs]="columns()" [quickFilter]="keyword()" />
        </div>
      </main>
    </div>
  `,
})
export class ListScreen {
  readonly title = input.required<string>();
  readonly rows = input.required<Row[]>();
  readonly columns = input.required<ColDef<Row>[]>();
  readonly filters = input<FilterDef[]>([]);
  readonly values = model<FilterValues>({});
  /** Tổng số bản ghi ở máy chủ khi chỉ nạp một phần. */
  readonly total = input(0);
  readonly reload = output<void>();
  protected readonly keyword = signal('');
  protected readonly visible = computed(() => applyFilters(this.rows(), this.filters(), this.values()));
}
