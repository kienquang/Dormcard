import { Injectable, signal } from '@angular/core';

const MOBILE_QUERY = '(max-width: 900px)';

/** Trạng thái menu bên trái: thu gọn trên màn hình rộng, trượt ra/vào trên màn hình nhỏ. */
@Injectable({ providedIn: 'root' })
export class LayoutService {
  readonly collapsed = signal(false);
  readonly mobileOpen = signal(false);
  private readonly mobile = window.matchMedia(MOBILE_QUERY);

  toggle(): void {
    (this.mobile.matches ? this.mobileOpen : this.collapsed).update((value) => !value);
  }

  closeMobile(): void {
    this.mobileOpen.set(false);
  }
}
