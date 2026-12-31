import { Component, computed, inject, input, output, signal } from '@angular/core';

import { AdminApi, UserChange } from '../../core/admin.api';
import { AuthService } from '../../core/auth.service';
import { errorMessage } from '../../core/error-messages';
import { ROLE_LABELS } from '../../core/labels';
import { Role, UserSummary } from '../../core/models';
import { ToastService } from '../../core/toast.service';
import { IssuedPassword, TempPassword } from './temp-password';

const STAFF_ROLES: Role[] = ['ADMIN', 'MANAGER', 'CASHIER'];

/** Khóa, mở khóa, đặt lại mật khẩu và đổi vai trò của một tài khoản. */
@Component({
  selector: 'app-account-actions',
  imports: [TempPassword],
  template: `
    @if (issued(); as issued) {
      <app-temp-password [issued]="issued" (closed)="clearIssued()" />
    }
    @if (isSelf()) {
      <p class="hint">Đây là tài khoản của bạn; dùng "Đổi mật khẩu" ở góc trên, không tự khóa hay đổi quyền được.</p>
    } @else {
      <div class="toolbar">
        <button type="button" [class.danger]="!account().disabled" [disabled]="busy()" (click)="toggleLock()">
          {{ account().disabled ? 'Mở khóa' : 'Khóa tài khoản' }}
        </button>
        <button type="button" [disabled]="busy()" (click)="resetPassword()">Đặt lại mật khẩu</button>
        @if (account().role !== 'STUDENT') {
          <select class="pager-size" aria-label="Vai trò" [disabled]="busy()" (change)="changeRole($event)">
            @for (role of staffRoles; track role) {
              <option [value]="role" [selected]="role === account().role">{{ roleLabels[role] }}</option>
            }
          </select>
        }
      </div>
    }
  `,
})
export class AccountActions {
  readonly account = input.required<UserSummary>();
  readonly changed = output<void>();

  private readonly api = inject(AdminApi);
  private readonly auth = inject(AuthService);
  private readonly toast = inject(ToastService);

  protected readonly staffRoles = STAFF_ROLES;
  protected readonly roleLabels = ROLE_LABELS;
  protected readonly busy = signal(false);
  private readonly issuedFor = signal<(IssuedPassword & { userId: number }) | null>(null);
  /** Đổi sang tài khoản khác thì không còn hiện mật khẩu của tài khoản trước. */
  protected readonly issued = computed(() => {
    const issued = this.issuedFor();
    return issued?.userId === this.account().id ? issued : null;
  });
  protected readonly isSelf = computed(() => this.auth.user()?.id === this.account().id);

  protected clearIssued(): void {
    this.issuedFor.set(null);
  }

  protected toggleLock(): void {
    const lock = !this.account().disabled;
    if (lock && !confirm(`Khóa tài khoản ${this.account().username}?`)) {
      return;
    }
    void this.apply({ disabled: lock }, lock ? 'Đã khóa tài khoản' : 'Đã mở khóa');
  }

  protected resetPassword(): void {
    if (confirm(`Đặt lại mật khẩu của ${this.account().username}? Mật khẩu cũ sẽ không dùng được nữa.`)) {
      void this.apply({ resetPassword: true }, 'Đã đặt lại mật khẩu');
    }
  }

  protected changeRole(event: Event): void {
    const select = event.target as HTMLSelectElement;
    const role = select.value as Role;
    if (!confirm(`Đổi vai trò của ${this.account().username} thành ${ROLE_LABELS[role]}?`)) {
      select.value = this.account().role;
      return;
    }
    void this.apply({ role }, 'Đã đổi vai trò');
  }

  private async apply(change: UserChange, message: string): Promise<void> {
    const { id, username } = this.account();
    this.busy.set(true);
    try {
      const result = await this.api.updateUser(id, change);
      if (result.temporaryPassword) {
        this.issuedFor.set({ userId: id, username, password: result.temporaryPassword });
      }
      this.toast.show(message);
      this.changed.emit();
    } catch (error) {
      this.toast.error(errorMessage(error));
    } finally {
      this.busy.set(false);
    }
  }
}
