import { DatePipe } from '@angular/common';
import { Component, OnInit, computed, inject, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { AdminApi } from '../../core/admin.api';
import { errorMessage } from '../../core/error-messages';
import { Room, Student } from '../../core/models';
import { ToastService } from '../../core/toast.service';
import { viDate } from '../../shared/format';
import { Icon } from '../../shared/ui/icon';
import { Modal } from '../../shared/ui/modal';

type ResidencyType = 'CHECK_IN' | 'RENEW' | 'TRANSFER' | 'CHECK_OUT';

interface ResidencyEvent {
  id: number;
  type: ResidencyType;
  fromRoom: string | null;
  toRoom: string | null;
  oldEnd: string;
  newEnd: string;
  note: string | null;
  createdBy: string;
  createdAt: string;
}

const TYPE_LABELS: Record<ResidencyType, string> = {
  CHECK_IN: 'Nhận phòng',
  RENEW: 'Gia hạn',
  TRANSFER: 'Chuyển phòng',
  CHECK_OUT: 'Trả phòng',
};

/** Thao tác hợp đồng nội trú và lịch sử của một sinh viên. */
@Component({
  selector: 'app-residency-modal',
  imports: [DatePipe, FormsModule, Modal, Icon],
  template: `
    <app-modal [title]="'Nội trú - ' + student().studentCode" [wide]="true" (closed)="closed.emit()">
      <form id="residency-form" class="modal-form" (ngSubmit)="apply()">
        <label class="form-row">
          <span class="field-label">Thao tác</span>
          <select name="type" [ngModel]="type()" (ngModelChange)="type.set($event)">
            @for (option of types(); track option) {
              <option [ngValue]="option">{{ labels[option] }}</option>
            }
          </select>
        </label>
        @if (type() === 'CHECK_IN' || type() === 'TRANSFER') {
          <label class="form-row">
            <span class="field-label">Phòng <span class="req">*</span></span>
            <select name="roomId" [(ngModel)]="roomId">
              <option [ngValue]="null">-- Chọn phòng còn chỗ --</option>
              @for (room of freeRooms(); track room.id) {
                <option [ngValue]="room.id">{{ room.buildingCode }}-{{ room.code }} ({{ room.occupied }}/{{ room.capacity }})</option>
              }
            </select>
          </label>
        }
        @if (type() === 'CHECK_IN' || type() === 'RENEW') {
          <label class="form-row">
            <span class="field-label">Hạn hợp đồng @if (type() === 'RENEW') { <span class="req">*</span> }</span>
            <input type="date" name="contractEnd" [(ngModel)]="contractEnd" />
          </label>
        }
        <label class="form-row">
          <span class="field-label">Ghi chú</span>
          <input type="text" name="note" maxlength="200" [(ngModel)]="note" />
        </label>
        @if (type() === 'CHECK_OUT') {
          <p class="hint">
            Trả phòng đặt hạn hợp đồng về hôm qua nên cổng chặn ngay. Khoản thu chưa trả vẫn còn; thẻ không tự hủy,
            hãy khóa hoặc hủy ở màn Thẻ.
          </p>
        } @else {
          <p class="hint">Đổi hạn hợp đồng hoặc phòng thì thẻ cần được ghi lại tại thiết bị phát hành.</p>
        }
        @if (error()) {
          <p class="error-text" role="alert">{{ error() }}</p>
        }
      </form>

      <h3>Lịch sử</h3>
      @for (event of history(); track event.id) {
        <div class="line">
          <span class="when">{{ event.createdAt | date: 'dd/MM/yyyy' }}</span>
          <span>
            <b>{{ labels[event.type] }}</b>
            @if (event.fromRoom !== event.toRoom) { · phòng {{ event.fromRoom || 'không' }} → {{ event.toRoom || 'không' }} }
            @if (event.oldEnd !== event.newEnd) { · hạn {{ date(event.oldEnd) }} → {{ date(event.newEnd) }} }
            @if (event.note) { · {{ event.note }} }
          </span>
          <span class="value">{{ event.createdBy }}</span>
        </div>
      } @empty {
        <p class="hint">Chưa có lịch sử.</p>
      }

      <button modal-footer type="submit" form="residency-form" class="primary" [disabled]="busy()">
        <app-icon name="save" />Thực hiện
      </button>
      <button modal-footer type="button" (click)="closed.emit()"><app-icon name="close" />Đóng</button>
    </app-modal>
  `,
})
export class ResidencyModal implements OnInit {
  readonly student = input.required<Student>();
  readonly changed = output<void>();
  readonly closed = output<void>();

  private readonly api = inject(AdminApi);
  private readonly toast = inject(ToastService);

  protected readonly labels = TYPE_LABELS;
  protected readonly date = viDate;
  /** Chỉ đưa ra thao tác hợp với việc đang có phòng hay không. */
  protected readonly types = computed<ResidencyType[]>(() =>
    this.student().roomId === null ? ['CHECK_IN', 'RENEW'] : ['TRANSFER', 'RENEW', 'CHECK_OUT'],
  );
  protected readonly type = signal<ResidencyType>('RENEW');
  protected readonly history = signal<ResidencyEvent[]>([]);
  private readonly rooms = signal<Room[]>([]);
  protected readonly freeRooms = computed(() =>
    this.rooms().filter((room) => room.occupied < room.capacity && room.id !== this.student().roomId),
  );
  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected roomId: number | null = null;
  protected contractEnd = '';
  protected note = '';

  ngOnInit(): void {
    this.type.set(this.types()[0]);
    void this.load();
  }

  protected async apply(): Promise<void> {
    this.busy.set(true);
    this.error.set('');
    try {
      await this.api.post(`/api/students/${this.student().id}/residency`, {
        type: this.type(),
        roomId: this.roomId,
        contractEnd: this.contractEnd || null,
        note: this.note,
      });
      this.toast.show(`Đã ${TYPE_LABELS[this.type()].toLowerCase()}`);
      this.changed.emit();
      this.closed.emit();
    } catch (error) {
      this.error.set(errorMessage(error));
    } finally {
      this.busy.set(false);
    }
  }

  private async load(): Promise<void> {
    try {
      const [history, rooms] = await Promise.all([
        this.api.list<ResidencyEvent>(`/api/students/${this.student().id}/residency`),
        this.api.rooms(),
      ]);
      this.history.set(history);
      this.rooms.set(rooms);
    } catch (error) {
      this.error.set(errorMessage(error));
    }
  }
}
