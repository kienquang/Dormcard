import { Component, input, model, signal } from '@angular/core';

/** Ô mật khẩu có nút con mắt để hiện/ẩn nội dung đã nhập. */
@Component({
  selector: 'app-password-input',
  template: `
    <input
      [type]="visible() ? 'text' : 'password'"
      [name]="name()"
      [attr.autocomplete]="autocomplete()"
      [attr.aria-label]="label()"
      maxlength="72"
      spellcheck="false"
      autocapitalize="off"
      [value]="value()"
      (input)="value.set($any($event.target).value)"
    />
    <button
      type="button"
      [attr.aria-label]="visible() ? 'Ẩn mật khẩu' : 'Hiện mật khẩu'"
      [attr.title]="visible() ? 'Ẩn mật khẩu' : 'Hiện mật khẩu'"
      [attr.aria-pressed]="visible()"
      (click)="visible.set(!visible())"
    >
      <svg class="icon" viewBox="0 0 24 24" aria-hidden="true">
        <path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12z" />
        <circle cx="12" cy="12" r="3" />
        @if (!visible()) {
          <path d="M3 3l18 18" />
        }
      </svg>
    </button>
  `,
  host: { class: 'password-input' },
})
export class PasswordInput {
  readonly value = model('');
  readonly name = input.required<string>();
  readonly label = input.required<string>();
  readonly autocomplete = input('current-password');
  protected readonly visible = signal(false);
}
