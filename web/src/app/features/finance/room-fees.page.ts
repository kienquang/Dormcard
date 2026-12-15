import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { AdminApi } from '../../core/admin.api';
import { errorMessage } from '../../core/error-messages';
import { ToastService } from '../../core/toast.service';
import { Row, moneyColumn, textColumn } from '../../shared/grid/grid-columns';
import { tableColumns } from '../../shared/grid/table-columns';
import { Icon } from '../../shared/ui/icon';
import { ListScreen } from '../../shared/ui/list-screen';
import { Modal } from '../../shared/ui/modal';
import { monthRange } from './dates';

interface RoomFee {
  roomId: number;
  roomCode: string;
  monthlyFee: number | null;
}

@Component({
  selector: 'app-room-fees-page',
  imports: [FormsModule, ListScreen, Modal, Icon],
  template: `
    <app-list-screen title="Giá phòng" [rows]="rows()" [columns]="columns" (reload)="load()">
      <button screen-action type="button" class="primary" (click)="generating.set(true)">Tạo tiền phòng theo kỳ</button>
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
    @if (generating()) {
      <app-modal title="Tạo tiền phòng" (closed)="generating.set(false)">
        <form id="room-generate-form" class="modal-form" (ngSubmit)="generate()">
          <label class="form-row">
            <span class="field-label">Kỳ <span class="req">*</span></span>
            <input type="month" name="period" [(ngModel)]="period" />
          </label>
          <p class="hint">
            Tạo cho người đang ở phòng có giá và hợp đồng còn hiệu lực trong kỳ. Mỗi người trả trọn tháng. Chạy lại
            không tạo trùng.
          </p>
        </form>
        <button modal-footer type="submit" form="room-generate-form" class="primary" [disabled]="!period">
          <app-icon name="save" />Tạo
        </button>
        <button modal-footer type="button" (click)="generating.set(false)"><app-icon name="close" />Đóng</button>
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
  protected readonly generating = signal(false);
  protected fee: number | null = null;
  protected period = monthRange(new Date()).from.slice(0, 7);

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

  protected async generate(): Promise<void> {
    try {
      const result = (await this.api.post('/api/room-fees/generate', { period: this.period })) as { created: number };
      this.generating.set(false);
      this.toast.show(`Đã tạo ${result.created} khoản tiền phòng`);
    } catch (error) {
      this.toast.error(errorMessage(error));
    }
  }
}
