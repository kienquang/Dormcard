import { AfterViewInit, Component, ElementRef, input, output, viewChild } from '@angular/core';

/**
 * Hộp thoại dùng thẻ dialog của trình duyệt (giữ focus bên trong, nền mờ). Nội dung đặt trực tiếp, các nút chân hộp
 * đánh dấu modal-footer. Bấm ra nền không đóng để khỏi mất dữ liệu đang nhập.
 */
@Component({
  selector: 'app-modal',
  template: `
    <dialog #dialog class="modal" [class.wide]="wide()" [attr.aria-label]="title()" (cancel)="onCancel($event)">
      <header class="modal-header">
        <h2>{{ title() }}</h2>
        <button type="button" class="icon-button" aria-label="Đóng hộp thoại" (click)="closed.emit()">×</button>
      </header>
      <div class="modal-body"><ng-content /></div>
      <footer class="modal-footer"><ng-content select="[modal-footer]" /></footer>
    </dialog>
  `,
})
export class Modal implements AfterViewInit {
  readonly title = input.required<string>();
  /** Hộp rộng cho bảng hoặc hai mặt thẻ. */
  readonly wide = input(false);
  readonly closed = output<void>();
  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');

  ngAfterViewInit(): void {
    this.dialog().nativeElement.showModal();
  }

  /** Phím Esc: để trang cha quyết định gỡ hộp thoại. */
  protected onCancel(event: Event): void {
    event.preventDefault();
    this.closed.emit();
  }
}
