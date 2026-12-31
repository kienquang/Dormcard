import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

import { Role, TokenPair, User } from './models';

export const LOGIN_URL = '/login';
export const REFRESH_TOKEN_KEY = 'ktx.refreshToken';

const HOME_BY_ROLE: Record<Role, string> = {
  ADMIN: '/admin/dashboard',
  STUDENT: '/student',
  MANAGER: '/admin/dashboard',
  CASHIER: '/admin/invoices',
};

/**
 * Phiên đăng nhập JWT. Access token chỉ nằm trong bộ nhớ; token làm mới nằm trong sessionStorage (mất khi đóng
 * thẻ trình duyệt) để tải lại trang không bị đăng xuất. Token làm mới chỉ dùng một lần nên mọi yêu cầu làm mới
 * đồng thời phải dùng chung một lần gọi.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);

  readonly user = signal<User | null>(null);
  readonly role = computed(() => this.user()?.role ?? null);
  private token: string | null = null;
  private refreshing: Promise<boolean> | null = null;

  accessToken(): string | null {
    return this.token;
  }

  homeUrl(): string {
    const user = this.user();
    if (!user) {
      return LOGIN_URL;
    }
    return user.mustChangePassword ? '/change-password' : HOME_BY_ROLE[user.role];
  }

  async login(username: string, password: string): Promise<void> {
    this.open(await firstValueFrom(this.http.post<TokenPair>('/api/auth/login', { username, password })));
  }

  /** Lấy cặp token mới; false nếu không còn phiên (đã xóa phiên). */
  refresh(): Promise<boolean> {
    this.refreshing ??= this.doRefresh().finally(() => (this.refreshing = null));
    return this.refreshing;
  }

  async restore(): Promise<void> {
    if (sessionStorage.getItem(REFRESH_TOKEN_KEY)) {
      await this.refresh();
    }
  }

  /** Đổi mật khẩu thu hồi mọi phiên cũ, nên đăng nhập lại ngay bằng mật khẩu mới. */
  async changePassword(oldPassword: string, newPassword: string): Promise<void> {
    const username = this.user()?.username ?? '';
    await firstValueFrom(this.http.post('/api/auth/password', { oldPassword, newPassword }));
    await this.login(username, newPassword);
  }

  async logout(): Promise<void> {
    const refreshToken = sessionStorage.getItem(REFRESH_TOKEN_KEY);
    try {
      if (refreshToken) {
        await firstValueFrom(this.http.post('/api/auth/logout', { refreshToken }));
      }
    } finally {
      this.clear();
    }
  }

  clear(): void {
    this.token = null;
    this.user.set(null);
    sessionStorage.removeItem(REFRESH_TOKEN_KEY);
  }

  private async doRefresh(): Promise<boolean> {
    const refreshToken = sessionStorage.getItem(REFRESH_TOKEN_KEY);
    if (!refreshToken) {
      this.clear();
      return false;
    }
    try {
      this.open(await firstValueFrom(this.http.post<TokenPair>('/api/auth/refresh', { refreshToken })));
      return true;
    } catch {
      this.clear();
      return false;
    }
  }

  private open(pair: TokenPair): void {
    this.token = pair.accessToken;
    sessionStorage.setItem(REFRESH_TOKEN_KEY, pair.refreshToken);
    this.user.set(pair.user);
  }
}
