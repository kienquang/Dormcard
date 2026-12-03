import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { AdminApi } from '../../core/admin.api';
import { errorMessage } from '../../core/error-messages';
import { ALERT_KIND_LABELS } from '../../core/labels';
import { ToastService } from '../../core/toast.service';
import { Row } from '../../shared/grid/grid-columns';
import { tableColumns } from '../../shared/grid/table-columns';
import { Icon } from '../../shared/ui/icon';
import { ListScreen } from '../../shared/ui/list-screen';
import { Modal } from '../../shared/ui/modal';
import { ALERT_COLUMNS } from '../list/columns';
import { ALERT_FILTERS } from '../list/filter-defs';

interface Alert {
  id: number;
  cardId: string | null;
  kind: string;
  detail: string;
}

@Component({
  selector: 'app-alerts-page',
  imports: [FormsModule, ListScreen, Modal, Icon],
  template: `
    <app-list-screen title="Cảnh báo" [rows]="rows()" [columns]="columns" [filters]="filters" (reload)="load()">
      <p screen-note class="hint">Chỉ hiện cảnh báo chưa xử lý. Bấm biểu tượng ở cột Thao tác để đóng.</p>
    </app-list-screen>
    @if (selected(); as alert) {
      <app-modal title="Xử lý cảnh báo" (closed)="selected.set(null)">
        <dl class="info-list">
          <div><dt>Loại</dt><dd>{{ kinds[alert.kind] }}</dd></div>
          <div><dt>Mã thẻ</dt><dd class="mono">{{ alert.cardId }}</dd></div>
          <div><dt>Chi tiết</dt><dd>{{ alert.detail }}</dd></div>
        </dl>
        <form id="alert-form" class="modal-form" (ngSubmit)="resolve(alert)">
          <label class="form-row">
            <span class="field-label">Kết quả xử lý <span class="req">*</span></span>
            <input type="text" name="note" maxlength="200" placeholder="Đã đối chiếu gì, kết luận thế nào" [(ngModel)]="note" />
          </label>
          <label class="field check">
            <input type="checkbox" name="clear" [(ngModel)]="clear" />
            <span>Đã đối soát số dư, gỡ cờ "cần đối soát" của thẻ</span>
          </label>
          <p class="hint">Cờ chỉ được gỡ khi thẻ không còn cảnh báo nào khác đang mở.</p>
        </form>
        <button modal-footer type="submit" form="alert-form" class="primary" [disabled]="!note.trim()">
          <app-icon name="save" />Đóng cảnh báo
        </button>
        <button modal-footer type="button" (click)="selected.set(null)"><app-icon name="close" />Hủy</button>
      </app-modal>
    }
  `,
})
export class AlertsPage implements OnInit {
  private readonly api = inject(AdminApi);
  private readonly toast = inject(ToastService);

  protected readonly kinds = ALERT_KIND_LABELS;
  protected readonly filters = ALERT_FILTERS;
  protected readonly columns = tableColumns(ALERT_COLUMNS, [
    { icon: 'edit', label: 'Xử lý', run: (row) => this.open(row as unknown as Alert) },
  ]);
  protected readonly rows = signal<Row[]>([]);
  protected readonly selected = signal<Alert | null>(null);
  protected note = '';
  protected clear = false;

  ngOnInit(): void {
    void this.load();
  }

  protected async load(): Promise<void> {
    try {
      this.rows.set(await this.api.list<Row>('/api/security-alerts'));
    } catch (error) {
      this.toast.error(errorMessage(error));
    }
  }

  protected open(alert: Alert): void {
    this.note = '';
    this.clear = false;
    this.selected.set(alert);
  }

  protected async resolve(alert: Alert): Promise<void> {
    try {
      const result = (await this.api.post(`/api/security-alerts/${alert.id}/resolve`, {
        note: this.note,
        clearReconciliation: this.clear,
      })) as { reconciliationCleared: boolean; remainingForCard: number };
      this.selected.set(null);
      this.toast.show(
        result.reconciliationCleared
          ? 'Đã đóng cảnh báo và gỡ cờ đối soát'
          : `Đã đóng cảnh báo (thẻ còn ${result.remainingForCard} cảnh báo)`,
      );
      await this.load();
    } catch (error) {
      this.toast.error(errorMessage(error));
    }
  }
}
