import { Component, input, output } from '@angular/core';

export interface IssuedPassword {
  username: string;
  password: string;
}

/** Mật khẩu tạm chỉ được máy chủ trả về một lần nên hiện cho tới khi quản trị bấm đóng. */
@Component({
  selector: 'app-temp-password',
  template: `
    <div class="card notice" role="status">
      <h2>Mật khẩu tạm của {{ issued().username }}</h2>
      <p class="temp-password">{{ issued().password }}</p>
      <p class="hint">Chỉ hiện một lần. Giao cho đúng người; họ phải đổi mật khẩu ở lần đăng nhập đầu.</p>
      <div class="toolbar"><button type="button" (click)="closed.emit()">Đã ghi lại, đóng</button></div>
    </div>
  `,
})
export class TempPassword {
  readonly issued = input.required<IssuedPassword>();
  readonly closed = output<void>();
}
