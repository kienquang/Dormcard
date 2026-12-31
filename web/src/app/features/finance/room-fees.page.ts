import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';

import { AdminApi } from '../../core/admin.api';
import { errorMessage } from '../../core/error-messages';
import { ToastService } from '../../core/toast.service';
import { Row, moneyColumn, textColumn } from '../../shared/grid/grid-columns';
import { tableColumns } from '../../shared/grid/table-columns';
import { Icon } from '../../shared/ui/icon';
import { ListScreen } from '../../shared/ui/list-screen';
import { Modal } from '../../shared/ui/modal';

interface RoomFee {
  roomId: number;
  roomCode: string;
  monthlyFee: number | null;
}

@Component({
  selector: 'app-room-fees-page',
  imports: [FormsModule, RouterLink, ListScreen, Modal, Icon],
  template: `
    <app-list-screen title="Giá phòng" [rows]="rows()" [columns]="columns" (reload)="load()">
      <a screen-action class="button-link" routerLink="/admin/billing">Thu tiền theo tháng</a>
      <p screen-note class="hint">Giá tính cho mỗi người một tháng. Phòng chưa đặt giá thì không tạo khoản thu.</p>
    </app-list-screen>
    @if (editing(); as room) {
      <app-modal [title]="'Giá phòng ' + room.roomCode" (closed)="editing.set(null)">
        <form id="fee-form" class="modal-form" (ngSubmit)="save(room)">
          <label class="form-row">
            <span class="field-label">Đồng/người/tháng <span class="req">*</span></span>
            <input type="number" min="1" max="50000000" name="fee" [(ngModel)]="fee" />
          </label>
        </form>
        <button modal-footer type="submit" form="fee-form" class="primary" [disabled]="!fee">
          <app-icon name="save" />Lưu
        </button>
        <button modal-footer type="button" (click)="editing.set(null)"><app-icon name="close" />Đóng</button>
      </app-modal>
    }
  `,
})
export class RoomFeesPage implements OnInit {
  private readonly api = inject(AdminApi);
  private readonly toast = inject(ToastService);

  protected readonly columns = tableColumns(
    [textColumn('roomCode', 'Phòng'), moneyColumn('monthlyFee', 'Giá/người/tháng'), textColumn('occupied', 'Đang ở')],
    [{ icon: 'edit', label: 'Đặt giá', run: (row) => this.edit(row as unknown as RoomFee) }],
  );
  protected readonly rows = signal<Row[]>([]);
  protected readonly editing = signal<RoomFee | null>(null);
  protected fee: number | null = null;

  ngOnInit(): void {
    void this.load();
  }

  protected async load(): Promise<void> {
    try {
      this.rows.set(await this.api.list<Row>('/api/room-fees'));
    } catch (error) {
      this.toast.error(errorMessage(error));
    }
  }

  protected edit(room: RoomFee): void {
    this.fee = room.monthlyFee;
    this.editing.set(room);
  }

  protected async save(room: RoomFee): Promise<void> {
    try {
      await this.api.put(`/api/room-fees/${room.roomId}`, { monthlyFee: this.fee });
      this.editing.set(null);
      this.toast.show('Đã lưu giá phòng');
      await this.load();
    } catch (error) {
      this.toast.error(errorMessage(error));
    }
  }

}
