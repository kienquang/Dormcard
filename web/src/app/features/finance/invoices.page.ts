import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { AdminApi } from '../../core/admin.api';
import { errorMessage } from '../../core/error-messages';
import { ToastService } from '../../core/toast.service';
import { Row } from '../../shared/grid/grid-columns';
import { tableColumns } from '../../shared/grid/table-columns';
import { Icon } from '../../shared/ui/icon';
import { ListScreen } from '../../shared/ui/list-screen';
import { INVOICE_FILTERS } from '../list/filter-defs';
import { Modal } from '../../shared/ui/modal';
import { INVOICE_COLUMNS } from '../list/columns';
import { monthRange } from './dates';
import { ReceiptModal } from './receipt-modal';
import { PrintableInvoice, Receipt, invoiceReceipt } from './receipts';

@Component({
  selector: 'app-invoices-page',
  imports: [FormsModule, ListScreen, Modal, Icon, ReceiptModal],
  template: `
    <app-list-screen title="Khoản thu" [filters]="filters" [rows]="rows()" [columns]="columns" (reload)="load()">
      <button screen-action type="button" class="primary" (click)="generating.set(true)">Tính tiền điện nước</button>
    </app-list-screen>
    @if (receipt(); as receipt) {
      <app-receipt-modal [receipt]="receipt" (closed)="closeReceipt()" />
    }
    @if (generating()) {
      <app-modal title="Tính tiền điện nước" (closed)="generating.set(false)">
        <form id="generate-form" class="modal-form" (ngSubmit)="generate()">
          <label class="form-row">
            <span class="field-label">Kỳ <span class="req">*</span></span>
            <input type="month" name="period" [(ngModel)]="period" />
          </label>
          <p class="hint">
            Tiêu thụ = chỉ số kỳ này trừ chỉ số tháng trước. Tiền phòng chia đều cho người đang ở. Cần có đơn giá và chỉ số
            hai tháng. Chạy lại không tạo trùng.
          </p>
        </form>
        <button modal-footer type="submit" form="generate-form" class="primary" [disabled]="!period">
          <app-icon name="save" />Tính
        </button>
        <button modal-footer type="button" (click)="generating.set(false)"><app-icon name="close" />Đóng</button>
      </app-modal>
    }
  `,
})
export class InvoicesPage implements OnInit {
  private readonly api = inject(AdminApi);
  private readonly toast = inject(ToastService);

  protected readonly columns = tableColumns(INVOICE_COLUMNS, [
    {
      icon: 'view',
      label: 'In phiếu',
      run: (row) => this.receipt.set(invoiceReceipt(row as unknown as PrintableInvoice)),
    },
  ]);
  protected readonly receipt = signal<Receipt | null>(null);
  protected readonly filters = INVOICE_FILTERS;
  protected readonly rows = signal<Row[]>([]);
  protected readonly generating = signal(false);
  protected period = monthRange(new Date()).from.slice(0, 7);

  ngOnInit(): void {
    void this.load();
  }

  protected async load(): Promise<void> {
    try {
      this.rows.set(await this.api.list<Row>('/api/invoices'));
    } catch (error) {
      this.toast.error(errorMessage(error));
    }
  }

  protected closeReceipt(): void {
    this.receipt.set(null);
  }

  protected async generate(): Promise<void> {
    try {
      const result = await this.api.generateInvoices(this.period);
      this.generating.set(false);
      this.toast.show(`Đã tạo ${result.created} khoản thu, bỏ qua ${result.skippedRooms} mục thiếu dữ liệu`);
      await this.load();
    } catch (error) {
      this.toast.error(errorMessage(error));
    }
  }
}
