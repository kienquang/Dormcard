import { Component, OnInit, inject, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { AdminApi } from '../../core/admin.api';
import { errorMessage } from '../../core/error-messages';
import { Room, Student, StudentInput } from '../../core/models';
import { Icon } from '../../shared/ui/icon';
import { Modal } from '../../shared/ui/modal';

/** Hộp thoại thêm hoặc sửa hồ sơ; có student thì là sửa. */
@Component({
  selector: 'app-student-form',
  imports: [FormsModule, Modal, Icon],
  template: `
    <app-modal [title]="student() ? 'Cập nhật hồ sơ' : 'Thêm sinh viên'" (closed)="cancelled.emit()">
      <form id="student-form" class="modal-form" (ngSubmit)="save()">
        <label class="form-row">
          <span class="field-label">Mã sinh viên <span class="req">*</span></span>
          <input type="text" name="studentCode" maxlength="12" [(ngModel)]="model.studentCode" />
        </label>
        <label class="form-row">
          <span class="field-label">Họ tên <span class="req">*</span></span>
          <input type="text" name="fullName" maxlength="48" [(ngModel)]="model.fullName" />
        </label>
        <label class="form-row">
          <span class="field-label">Ngày sinh <span class="req">*</span></span>
          <input type="date" name="dateOfBirth" [(ngModel)]="model.dateOfBirth" />
        </label>
        <label class="form-row">
          <span class="field-label">Lớp</span>
          <input type="text" name="className" maxlength="32" [(ngModel)]="model.className" />
        </label>
        <label class="form-row">
          <span class="field-label">Phòng</span>
          <select name="roomId" [(ngModel)]="model.roomId">
            <option [ngValue]="null">Chưa xếp</option>
            @for (room of rooms(); track room.id) {
              <option [ngValue]="room.id" [disabled]="isFull(room)">
                {{ room.buildingCode }}-{{ room.code }} ({{ room.occupied }}/{{ room.capacity }})
              </option>
            }
          </select>
        </label>
        <label class="form-row">
          <span class="field-label">Hạn hợp đồng <span class="req">*</span></span>
          <input type="date" name="contractEnd" [(ngModel)]="model.contractEnd" />
        </label>
        @if (error()) {
          <p class="error-text" role="alert">{{ error() }}</p>
        }
      </form>
      <button
        modal-footer
        type="submit"
        form="student-form"
        class="primary"
        [disabled]="busy() || !model.studentCode || !model.fullName || !model.dateOfBirth || !model.contractEnd"
      >
        <app-icon name="save" />Lưu
      </button>
      <button modal-footer type="button" (click)="cancelled.emit()"><app-icon name="close" />Đóng</button>
    </app-modal>
  `,
})
export class StudentForm implements OnInit {
  readonly student = input<Student | null>(null);
  readonly saved = output<Student>();
  readonly cancelled = output<void>();

  private readonly api = inject(AdminApi);
  protected readonly rooms = signal<Room[]>([]);
  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected model: StudentInput = {
    studentCode: '',
    fullName: '',
    dateOfBirth: '',
    className: '',
    roomId: null,
    contractEnd: '',
  };

  ngOnInit(): void {
    const current = this.student();
    if (current) {
      this.model = {
        studentCode: current.studentCode,
        fullName: current.fullName,
        dateOfBirth: current.dateOfBirth,
        className: current.className ?? '',
        roomId: current.roomId,
        contractEnd: current.contractEnd,
      };
    }
    void this.loadRooms();
  }

  /** Phòng đầy không chọn được, trừ phòng sinh viên này đang ở. */
  protected isFull(room: Room): boolean {
    return room.occupied >= room.capacity && room.id !== this.student()?.roomId;
  }

  protected async save(): Promise<void> {
    this.busy.set(true);
    this.error.set('');
    try {
      this.saved.emit(await this.api.saveStudent(this.model, this.student()?.id));
    } catch (error) {
      this.error.set(errorMessage(error));
    } finally {
      this.busy.set(false);
    }
  }

  private async loadRooms(): Promise<void> {
    try {
      this.rooms.set(await this.api.rooms());
    } catch (error) {
      this.error.set(errorMessage(error));
    }
  }
}
