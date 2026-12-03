import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';

import { AuthService } from '../../core/auth.service';
import { errorMessage } from '../../core/error-messages';
import { PasswordInput } from '../../shared/password-input';

@Component({
  selector: 'app-login',
  imports: [FormsModule, PasswordInput],
  template: `
    <div class="auth-page">
      <form class="card auth-card" (ngSubmit)="submit()">
        <div class="auth-brand">
          <div>
            <h1>Quản lý ký túc xá</h1>
            <p class="hint">Đăng nhập để tiếp tục</p>
          </div>
        </div>
        <label class="field">
          <span class="field-label">Tên đăng nhập</span>
          <input type="text" name="username" autocomplete="username" maxlength="64" [(ngModel)]="username" />
        </label>
        <label class="field">
          <span class="field-label">Mật khẩu</span>
          <app-password-input name="password" label="Mật khẩu" [(value)]="password" />
        </label>
        @if (error()) {
          <p class="error-text" role="alert">{{ error() }}</p>
        }
        <button type="submit" class="primary" [disabled]="busy() || !username.trim() || !password">Đăng nhập</button>
      </form>
    </div>
  `,
})
export class LoginPage {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  protected username = '';
  protected password = '';
  protected readonly busy = signal(false);
  protected readonly error = signal('');

  protected async submit(): Promise<void> {
    this.busy.set(true);
    this.error.set('');
    try {
      await this.auth.login(this.username.trim(), this.password);
      this.password = '';
      await this.router.navigateByUrl(this.auth.homeUrl());
    } catch (error) {
      this.error.set(errorMessage(error));
    } finally {
      this.busy.set(false);
    }
  }
}
