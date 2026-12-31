import { HttpClient } from '@angular/common/http';
import { Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { ColDef } from 'ag-grid-community';
import { firstValueFrom } from 'rxjs';

import { errorMessage } from '../../core/error-messages';
import { Room } from '../../core/models';
import { ToastService } from '../../core/toast.service';
import { PageHeader } from '../../layout/page-header';
import { FilterBar } from '../../shared/filter/filter-bar';
import { FilterDef, FilterValues, applyFilters } from '../../shared/filter/filters';
import { RowAction } from '../../shared/grid/action-cell';
import { AppGrid } from '../../shared/grid/app-grid';
import { Row } from '../../shared/grid/grid-columns';
import { tableColumns } from '../../shared/grid/table-columns';
import { Icon } from '../../shared/ui/icon';
import { SearchBox } from '../../shared/ui/search-box';
import { RoomAssignModal } from '../rooms/room-assign-modal';
import { RoomAutoAssignModal } from '../rooms/room-auto-assign-modal';
import { CatalogConfig } from './catalog';
import { CatalogModal } from './catalog-modal';

interface OpenItem {
  item: Row | null;
  readOnly: boolean;
}

/** Màn danh mục (tòa, phòng, thiết bị, công tơ, đơn giá); tiêu đề, API, cột và trường nhập lấy từ data của route. */
@Component({
  selector: 'app-catalog-page',
  imports: [PageHeader, AppGrid, Icon, SearchBox, FilterBar, CatalogModal, RoomAssignModal, RoomAutoAssignModal],
  template: `
    <div class="page">
      <app-page-header [title]="title()">
        @if (config().assignStudents) {
          <button type="button" (click)="assigning.set('auto')">Xếp phòng tự động</button>
        }
        <button type="button" (click)="load()"><app-icon name="reload" />Tải lại</button>
        <button type="button" class="primary" (click)="open(null)"><app-icon name="add" />Thêm mới</button>
      </app-page-header>
      <main class="view fill">
        <div class="card">
          <div class="screen-tools">
            <app-filter-bar [filters]="filters()" [rows]="rows()" [(values)]="values" />
            <app-search-box placeholder="Tìm nhanh trong bảng" [(value)]="keyword" />
          </div>
          <app-grid
            [rowData]="visible()"
            [columnDefs]="tableDefs()"
            [quickFilter]="keyword"
            (rowDoubleClicked)="open($event, true)"
          />
        </div>
      </main>
    </div>
    @if (assigning(); as target) {
      @if (target === 'auto') {
        <app-room-auto-assign-modal (closed)="endAssign($event)" />
      } @else {
        <app-room-assign-modal [room]="target" (closed)="endAssign($event)" />
      }
    }
    @if (opened(); as opened) {
      <app-catalog-modal
        [config]="config()"
        [source]="source()"
        [item]="opened.item"
        [readOnly]="opened.readOnly"
        (saved)="onSaved()"
        (closed)="close()"
      />
    }
  `,
})
export class CatalogPage implements OnInit {
  readonly title = input.required<string>();
  readonly source = input.required<string>();
  readonly columns = input.required<ColDef<Row>[]>();
  readonly config = input.required<CatalogConfig>();
  readonly filters = input.required<FilterDef[]>();

  private readonly http = inject(HttpClient);
  private readonly toast = inject(ToastService);
  protected readonly rows = signal<Row[]>([]);
  protected readonly opened = signal<OpenItem | null>(null);
  /** Hộp xếp phòng đang mở: 'auto' là tự động, một phòng là chọn tay sinh viên cho phòng đó. */
  protected readonly assigning = signal<Room | 'auto' | null>(null);
  protected readonly tableDefs = computed(() => {
    const view: RowAction = { icon: 'view', label: 'Xem', run: (row) => this.open(row, true) };
    const edit: RowAction = { icon: 'edit', label: 'Sửa', run: (row) => this.open(row) };
    const assign: RowAction = {
      icon: 'add',
      label: 'Xếp sinh viên vào phòng',
      run: (row) => this.assigning.set(row as unknown as Room),
    };
    const actions = this.config().editable === false ? [view] : [view, edit];
    return tableColumns(this.columns(), this.config().assignStudents ? [...actions, assign] : actions);
  });
  protected readonly values = signal<FilterValues>({});
  protected readonly visible = computed(() => applyFilters(this.rows(), this.filters(), this.values()));
  protected keyword = '';

  ngOnInit(): void {
    void this.load();
  }

  protected async load(): Promise<void> {
    try {
      this.rows.set(await firstValueFrom(this.http.get<Row[]>(this.source())));
    } catch (error) {
      this.toast.error(errorMessage(error));
    }
  }

  protected open(item: Row | null, readOnly = false): void {
    this.opened.set({ item, readOnly });
  }

  protected close(): void {
    this.opened.set(null);
  }

  protected endAssign(assigned: number): void {
    this.assigning.set(null);
    if (assigned > 0) {
      void this.load();
    }
  }

  protected onSaved(): void {
    this.close();
    this.toast.show('Đã lưu');
    void this.load();
  }
}
