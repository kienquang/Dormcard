import { Component, OnInit, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';

import { AdminApi } from '../../core/admin.api';
import { errorMessage } from '../../core/error-messages';
import { ToastService } from '../../core/toast.service';
import { Row } from '../../shared/grid/grid-columns';
import { tableColumns } from '../../shared/grid/table-columns';
import { ListScreen } from '../../shared/ui/list-screen';
import { CARD_COLUMNS } from '../list/columns';
import { CARD_FILTERS } from '../list/filter-defs';

/** Danh sách thẻ đã phát hành. Mọi thao tác với một thẻ (nạp tiền, PIN, khóa, hủy) nằm ở trang chi tiết thẻ. */
@Component({
  selector: 'app-cards-page',
  imports: [RouterLink, ListScreen],
  template: `
    <app-list-screen title="Thẻ" [filters]="filters" [rows]="rows()" [columns]="columns" (reload)="load()">
      <a screen-action class="button-link" routerLink="/admin/cards/issue">Cấp thẻ mới</a>
      <p screen-note class="hint">Bấm vào một thẻ để xem chi tiết, nạp tiền, đổi PIN, xem giao dịch hoặc khóa thẻ.</p>
    </app-list-screen>
  `,
})
export class CardsPage implements OnInit {
  private readonly api = inject(AdminApi);
  private readonly toast = inject(ToastService);
  private readonly router = inject(Router);

  protected readonly columns = tableColumns(CARD_COLUMNS, [
    { icon: 'view', label: 'Chi tiết thẻ', run: (row) => this.open(row) },
  ]);
  protected readonly filters = CARD_FILTERS;
  protected readonly rows = signal<Row[]>([]);

  ngOnInit(): void {
    void this.load();
  }

  protected async load(): Promise<void> {
    try {
      this.rows.set(await this.api.list<Row>('/api/cards'));
    } catch (error) {
      this.toast.error(errorMessage(error));
    }
  }

  private open(row: Row): void {
    void this.router.navigate(['/admin/cards', row['cardId']]);
  }
}
