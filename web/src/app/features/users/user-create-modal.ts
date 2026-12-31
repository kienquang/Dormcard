import { Component, OnInit, inject, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { AdminApi } from '../../core/admin.api';
import { errorMessage } from '../../core/error-messages';
import { ROLE_LABELS } from '../../core/labels';
import { Role, Student } from '../../core/models';
import { Icon } from '../../shared/ui/icon';
import { Modal } from '../../shared/ui/modal';
import { IssuedPassword, TempPassword } from './temp-password';

/** Hộp thoại tạo tài khoản; tạo xong thì hiện mật khẩu tạm ngay trong hộp. */
@Component({
  selector: 'app-user-create-modal',
  imports: [FormsModule, Modal, Icon, TempPassword],
  template: `
    <app-modal title="Thêm tài khoản" (closed)="closed.emit()">
      @if (issued(); as issued) {
        <app-temp-password [issued]="issued" (closed)="closed.emit()" />
      } @else {
        <form id="user-form" class="modal-form" (ngSubmit)="create()">
          <label class="form-row">
            <span class="field-label">Vai trò <span class="req">*</span></span>
            <select name="role" [(ngModel)]="role">
              @for (option of roles; track option) {
                <option [value]="option">{{ roleLabels[option] }}</option>
              }
            </select>
          </label>
          @if (role === 'STUDENT') {
            <label class="form-row">
              <span class="field-label">Sinh viên <span class="req">*</span></span>
              <select name="studentId" [ngModel]="studentId" (ngModelChange)="pickStudent($event)">
                <option [ngValue]="null">-- Chọn sinh viên chưa có tài khoản --</option>
                @for (student of students(); track student.id) {
                  <option [ngValue]="student.id">{{ student.studentCode }} - {{ student.fullName }}</option>
                }
              </select>
            </label>
          }
          <label class="form-row">
            <span class="field-label">Tên đăng nhập <span class="req">*</span></span>
            <input type="text" name="username" maxlength="64" autocomplete="off" [(ngModel)]="username" />
          </label>
          @if (error()) {
            <p class="error-text" role="alert">{{ error() }}</p>
          }
        </form>
      }
      <!-- Nút chân hộp phải nằm ngoài khối nhiều phần tử thì mới vào đúng ô modal-footer. -->
      @if (!issued()) {
        <button
          modal-footer
          type="submit"
          form="user-form"
          class="primary"
          [disabled]="busy() || !username.trim() || (role === 'STUDENT' && studentId === null)"
        >
          <app-icon name="save" />Lưu
        </button>
      }
      <button modal-footer type="button" (click)="closed.emit()"><app-icon name="close" />Đóng</button>
    </app-modal>
  `,
})
export class UserCreateModal implements OnInit {
  /** Hồ sơ đã có tài khoản, không cho chọn lại. */
  readonly takenStudentIds = input<(number | null)[]>([]);
  readonly created = output<void>();
  readonly closed = output<void>();

  private readonly api = inject(AdminApi);
  protected readonly roles: Role[] = ['STUDENT', 'ADMIN', 'MANAGER', 'CASHIER'];
  protected readonly roleLabels = ROLE_LABELS;
  protected readonly students = signal<Student[]>([]);
  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected readonly issued = signal<IssuedPassword | null>(null);
  protected role: Role = 'STUDENT';
  protected studentId: number | null = null;
  protected username = '';

  ngOnInit(): void {
    void this.loadStudents();
  }

  /** Gợi ý tên đăng nhập là mã sinh viên viết thường. */
  protected pickStudent(id: number | null): void {
    this.studentId = id;
    const student = this.students().find((item) => item.id === id);
    if (student) {
      this.username = student.studentCode.toLowerCase();
    }
  }

  protected async create(): Promise<void> {
    this.busy.set(true);
    this.error.set('');
    try {
      const studentId = this.role === 'STUDENT' ? this.studentId : null;
      const result = await this.api.createUser(this.username.trim(), this.role, studentId);
      this.issued.set({ username: result.user.username, password: result.temporaryPassword ?? '' });
      this.created.emit();
    } catch (error) {
      this.error.set(errorMessage(error));
    } finally {
      this.busy.set(false);
    }
  }

  private async loadStudents(): Promise<void> {
    try {
      const taken = new Set(this.takenStudentIds());
      this.students.set((await this.api.students()).items.filter((student) => !taken.has(student.id)));
    } catch (error) {
      this.error.set(errorMessage(error));
    }
  }
}
