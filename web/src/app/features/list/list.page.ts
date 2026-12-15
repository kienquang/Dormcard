import { HttpClient } from '@angular/common/http';
import { Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { ColDef } from 'ag-grid-community';
import { firstValueFrom } from 'rxjs';

import { errorMessage } from '../../core/error-messages';
import { Page } from '../../core/models';
import { ToastService } from '../../core/toast.service';
import { FilterDef } from '../../shared/filter/filters';
import { Row } from '../../shared/grid/grid-columns';
import { tableColumns } from '../../shared/grid/table-columns';
import { ListScreen } from '../../shared/ui/list-screen';

/**
 * Màn hình danh sách chỉ đọc dùng chung: tiêu đề, đường dẫn API, cột và bộ lọc lấy từ data của route. API có phân
 * trang trả {items,total}, API khác trả mảng.
 */
@Component({
  selector: 'app-list-page',
  imports: [ListScreen],
  template: `
    <app-list-screen
      [title]="title()"
      [rows]="rows()"
      [columns]="tableDefs()"
      [filters]="filters()"
      [total]="total()"
      (reload)="load()"
    />
  `,
})
export class ListPage implements OnInit {
  readonly title = input.required<string>();
  readonly source = input.required<string>();
  readonly columns = input.required<ColDef<Row>[]>();
  readonly filters = input.required<FilterDef[]>();

  private readonly http = inject(HttpClient);
  private readonly toast = inject(ToastService);
  protected readonly rows = signal<Row[]>([]);
  protected readonly total = signal(0);
  protected readonly tableDefs = computed(() => tableColumns(this.columns()));

  ngOnInit(): void {
    void this.load();
  }

  protected async load(): Promise<void> {
    try {
      const body = await firstValueFrom(this.http.get<Row[] | Page<Row>>(this.source()));
      this.rows.set(Array.isArray(body) ? body : body.items);
      this.total.set(Array.isArray(body) ? body.length : body.total);
    } catch (error) {
      this.toast.error(errorMessage(error));
    }
  }
}
