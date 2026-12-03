import { Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

import { NotificationsService } from '../core/notifications.service';

@Component({
  selector: 'app-notification-bell',
  imports: [RouterLink],
  template: `
    <div class="bell">
      <button
        type="button"
        class="icon-button"
        [attr.aria-label]="'Thông báo, ' + service.count() + ' việc đang chờ'"
        [attr.aria-expanded]="open()"
        (click)="toggle()"
      >
        <svg class="icon" viewBox="0 0 24 24" aria-hidden="true">
          <path d="M6 16V11a6 6 0 1 1 12 0v5l2 2H4zM10 21h4" />
        </svg>
        @if (service.count() > 0) {
          <span class="bell-count">{{ service.count() }}</span>
        }
      </button>
      @if (open()) {
        <div class="bell-panel">
          <strong>Việc đang chờ xử lý</strong>
          @for (notice of service.notices(); track notice.key) {
            <a class="bell-item" routerLink="/admin/requests" [queryParams]="{ tab: notice.tab }" (click)="open.set(false)">
              <span>{{ notice.title }}</span>
              <span class="hint">{{ notice.detail }}</span>
            </a>
          } @empty {
            <p class="hint">Không có việc nào đang chờ.</p>
          }
        </div>
      }
    </div>
  `,
})
export class NotificationBell implements OnInit {
  protected readonly service = inject(NotificationsService);
  protected readonly open = signal(false);

  ngOnInit(): void {
    this.service.start();
  }

  protected toggle(): void {
    this.open.update((value) => !value);
    if (this.open()) {
      void this.service.refresh();
    }
  }
}
