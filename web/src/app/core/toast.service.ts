import { Injectable, signal } from '@angular/core';

export interface ToastMessage {
  text: string;
  isError: boolean;
}

const TOAST_MILLIS = 4000;

/** Thông báo ngắn ở cuối màn hình, tự ẩn sau vài giây. */
@Injectable({ providedIn: 'root' })
export class ToastService {
  readonly message = signal<ToastMessage | null>(null);
  private timer: ReturnType<typeof setTimeout> | undefined;

  show(text: string, isError = false): void {
    this.message.set({ text, isError });
    clearTimeout(this.timer);
    this.timer = setTimeout(() => this.message.set(null), TOAST_MILLIS);
  }

  error(text: string): void {
    this.show(text, true);
  }
}
