import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { AdminApi } from '../../core/admin.api';
import { errorMessage } from '../../core/error-messages';
import { Card } from '../../core/models';
import { ToastService } from '../../core/toast.service';
import { Row } from '../../shared/grid/grid-columns';
import { tableColumns } from '../../shared/grid/table-columns';
import { Icon } from '../../shared/ui/icon';
import { ListScreen } from '../../shared/ui/list-screen';
import { BLACKLIST_FILTERS } from '../list/filter-defs';
import { Modal } from '../../shared/ui/modal';
import { BLACKLIST_COLUMNS } from '../list/columns';

@Component({
  selector: 'app-blacklist-page',
  imports: [FormsModule, ListScreen, Modal, Icon],
  template: `
    <app-list-screen title="Blacklist" [filters]="filters" [rows]="rows()" [columns]="columns" (reload)="load()">
      <button screen-action type="button" class="primary" (click)="startAdding()">
        <app-icon name="add" />Thêm mới
      </button>
    </app-list-screen>
    @if (adding()) {
      <app-modal title="Chặn thẻ" (closed)="adding.set(false)">
        <form id="blacklist-form" class="modal-form" (ngSubmit)="add()">
          <label class="form-row">
            <span class="field-label">Thẻ <span class="req">*</span></span>
            <select name="cardId" [(ngModel)]="cardId">
              <option value="">-- Chọn thẻ --</option>
              @for (card of cards(); track card.cardId) {
                <option [value]="card.cardId">{{ card.cardId }} - {{ card.studentCode }}</option>
              }
            </select>
          </label>
          <label class="form-row">
            <span class="field-label">Lý do <span class="req">*</span></span>
            <input type="text" name="reason" maxlength="200" [(ngModel)]="reason" />
          </label>
        </form>
        <button modal-footer type="submit" form="blacklist-form" class="primary" [disabled]="!cardId || !reason.trim()">
          <app-icon name="save" />Lưu
        </button>
        <button modal-footer type="button" (click)="adding.set(false)"><app-icon name="close" />Đóng</button>
      </app-modal>
    }
  `,
})
export class BlacklistPage implements OnInit {
  private readonly api = inject(AdminApi);
  private readonly toast = inject(ToastService);

  protected readonly columns = tableColumns(BLACKLIST_COLUMNS, [
    { icon: 'close', label: 'Gỡ khỏi blacklist', run: (row) => void this.remove(String(row['cardId'])) },
  ]);
  protected readonly filters = BLACKLIST_FILTERS;
  protected readonly rows = signal<Row[]>([]);
  protected readonly cards = signal<Card[]>([]);
  protected readonly adding = signal(false);
  protected cardId = '';
  protected reason = '';

  ngOnInit(): void {
    void this.load();
  }

  protected async load(): Promise<void> {
    try {
      this.rows.set(await this.api.list<Row>('/api/blacklist'));
    } catch (error) {
      this.toast.error(errorMessage(error));
    }
  }

  protected async startAdding(): Promise<void> {
    this.cardId = '';
    this.reason = '';
    try {
      this.cards.set((await this.api.list<Card>('/api/cards')).filter((card) => !card.blacklisted));
      this.adding.set(true);
    } catch (error) {
      this.toast.error(errorMessage(error));
    }
  }

  protected async add(): Promise<void> {
    try {
      await this.api.post('/api/blacklist', { cardId: this.cardId, reason: this.reason });
      this.adding.set(false);
      this.toast.show('Đã chặn thẻ');
      await this.load();
    } catch (error) {
      this.toast.error(errorMessage(error));
    }
  }

  private async remove(cardId: string): Promise<void> {
    if (!confirm(`Gỡ thẻ ${cardId} khỏi blacklist?`)) {
      return;
    }
    try {
      await this.api.delete(`/api/blacklist/${cardId}`);
      this.toast.show('Đã gỡ');
      await this.load();
    } catch (error) {
      this.toast.error(errorMessage(error));
    }
  }
}
