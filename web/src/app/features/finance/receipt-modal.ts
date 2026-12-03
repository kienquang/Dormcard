import { Component, input, output } from '@angular/core';

import { Icon } from '../../shared/ui/icon';
import { Modal } from '../../shared/ui/modal';
import { PrintDoc } from '../../shared/print/print-doc';
import { Receipt } from './receipts';

@Component({
  selector: 'app-receipt-modal',
  imports: [Modal, PrintDoc, Icon],
  template: `
    <app-modal title="Xem trước khi in" [wide]="true" (closed)="closed.emit()">
      <app-print-doc [title]="receipt().title" [number]="receipt().number" [lines]="receipt().lines" />
      <button modal-footer type="button" class="primary" (click)="print()">In / lưu PDF</button>
      <button modal-footer type="button" (click)="closed.emit()"><app-icon name="close" />Đóng</button>
    </app-modal>
  `,
})
export class ReceiptModal {
  readonly receipt = input.required<Receipt>();
  readonly closed = output<void>();

  protected print(): void {
    window.print();
  }
}
