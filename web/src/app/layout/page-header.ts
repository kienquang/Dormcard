import { Component, inject, input } from '@angular/core';
import { Router, RouterLink } from '@angular/router';

import { AuthService, LOGIN_URL } from '../core/auth.service';
import { ROLE_LABELS } from '../core/labels';
import { LayoutService } from './layout.service';
import { NotificationBell } from './notification-bell';

/**
 * Đầu trang gồm hai hàng: thanh trên (nút menu, người dùng) và thanh trang (đường dẫn bên trái, nút thao tác của trang
 * là nội dung con bên phải).
 */
@Component({
  selector: 'app-page-header',
  imports: [RouterLink, NotificationBell],
  template: `
    <header class="header">
      <button type="button" class="icon-button" aria-label="Thu gọn hoặc mở menu" (click)="layout.toggle()">
        <svg class="icon" viewBox="0 0 24 24" aria-hidden="true"><path d="M4 6h16M4 12h10M4 18h16" /></svg>
      </button>
      <div class="header-right">
        @if (auth.user(); as user) {
          <div class="user-menu">
            @if (user.role === 'ADMIN') {
              <app-notification-bell />
            }
            <span class="user-name">{{ user.username }}</span>
            <span class="chip">{{ roleLabels[user.role] }}</span>
            <a routerLink="/change-password">Đổi mật khẩu</a>
            <button type="button" (click)="logout()">Đăng xuất</button>
          </div>
        }
      </div>
    </header>
    <div class="page-bar">
      <nav class="breadcrumb" aria-label="Đường dẫn">
        <span>Ký túc xá</span>
        <span class="sep"></span>
        <span class="current">{{ title() }}</span>
      </nav>
      <div class="page-actions"><div class="action-group"><ng-content /></div></div>
    </div>
  `,
})
export class PageHeader {
  readonly title = input.required<string>();
  protected readonly layout = inject(LayoutService);
  protected readonly auth = inject(AuthService);
  protected readonly roleLabels = ROLE_LABELS;
  private readonly router = inject(Router);

  protected async logout(): Promise<void> {
    try {
      await this.auth.logout();
    } catch {
      // Phiên phía trình duyệt đã được xóa; máy chủ không phản hồi thì token cũ tự hết hạn.
    }
    await this.router.navigate([LOGIN_URL]);
  }
}
