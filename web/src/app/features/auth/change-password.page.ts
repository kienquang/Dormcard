import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';

import { AuthService, LOGIN_URL } from '../../core/auth.service';
import { errorMessage } from '../../core/error-messages';
import { ToastService } from '../../core/toast.service';
import { PasswordInput } from '../../shared/password-input';

const MIN_LENGTH = 10;

@Component({
  selector: 'app-change-password',
  imports: [FormsModule, PasswordInput],
  template: `
    <div class="auth-page">
      <form class="card auth-card" (ngSubmit)="submit()">
        <h2>Đổi mật khẩu</h2>
        @if (auth.user()?.mustChangePassword) {
          <p class="hint">Bạn đang dùng mật khẩu tạm. Hãy đặt mật khẩu mới để tiếp tục.</p>
        }
        <label class="field">
          <span class="field-label">Mật khẩu hiện tại</span>
          <app-password-input name="old" label="Mật khẩu hiện tại" [(value)]="oldPassword" />
        </label>
        <label class="field">
          <span class="field-label">Mật khẩu mới (từ {{ minLength }} ký tự)</span>
          <app-password-input name="new" label="Mật khẩu mới" autocomplete="new-password" [(value)]="newPassword" />
        </label>
        <label class="field">
          <span class="field-label">Nhập lại mật khẩu mới</span>
          <app-password-input name="confirm" label="Nhập lại mật khẩu mới" autocomplete="new-password" [(value)]="confirmation" />
        </label>
        @if (error()) {
          <p class="error-text" role="alert">{{ error() }}</p>
        }
        <button type="submit" class="primary" [disabled]="busy() || !oldPassword || !newPassword">Đổi mật khẩu</button>
        <button type="button" (click)="cancel()">{{ auth.user()?.mustChangePassword ? 'Đăng xuất' : 'Quay lại' }}</button>
      </form>
    </div>
  `,
})
export class ChangePasswordPage {
  protected readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly toast = inject(ToastService);
  protected readonly minLength = MIN_LENGTH;
  protected oldPassword = '';
  protected newPassword = '';
  protected confirmation = '';
  protected readonly busy = signal(false);
  protected readonly error = signal('');

  protected async submit(): Promise<void> {
    if (this.newPassword.length < MIN_LENGTH) {
      this.error.set(`Mật khẩu mới phải từ ${MIN_LENGTH} ký tự`);
      return;
    }
    if (this.newPassword !== this.confirmation) {
      this.error.set('Hai lần nhập mật khẩu mới không giống nhau');
      return;
    }
    this.busy.set(true);
    this.error.set('');
    try {
      await this.auth.changePassword(this.oldPassword, this.newPassword);
      this.toast.show('Đã đổi mật khẩu');
      await this.router.navigateByUrl(this.auth.homeUrl());
    } catch (error) {
      this.error.set(errorMessage(error));
    } finally {
      this.busy.set(false);
    }
  }

  protected async cancel(): Promise<void> {
    if (!this.auth.user()?.mustChangePassword) {
      await this.router.navigateByUrl(this.auth.homeUrl());
      return;
    }
    await this.auth.logout().catch(() => undefined);
    await this.router.navigate([LOGIN_URL]);
  }
}
