import { Component, inject } from '@angular/core';

import { ToastService } from '../core/toast.service';

@Component({
  selector: 'app-toast',
  template: `
    @if (toast.message(); as message) {
      <div id="toast" role="status" aria-live="polite" [class.error]="message.isError">{{ message.text }}</div>
    }
  `,
})
export class Toast {
  protected readonly toast = inject(ToastService);
}
