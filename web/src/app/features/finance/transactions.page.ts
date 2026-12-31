import { Component, OnInit, computed, inject, signal } from '@angular/core';

import { AdminApi } from '../../core/admin.api';
import { AuthService } from '../../core/auth.service';
import { errorMessage } from '../../core/error-messages';
import { Card, Page } from '../../core/models';
import { ToastService } from '../../core/toast.service';
import { FilterValues, lastDaysRange } from '../../shared/filter/filters';
import { Row } from '../../shared/grid/grid-columns';
import { tableColumns } from '../../shared/grid/table-columns';
import { ListScreen } from '../../shared/ui/list-screen';
import { TRANSACTION_COLUMNS } from '../list/columns';
import { TRANSACTION_FILTERS } from '../list/filter-defs';
import { viDate } from '../../shared/format';
import { ReceiptModal } from './receipt-modal';
import { PaidTransaction, Receipt, transactionReceipt } from './receipts';

/** Số ngày xuất báo cáo khi chưa chọn khoảng ngày trên bộ lọc. */
const DEFAULT_REPORT_DAYS = 30;

@Component({
  selector: 'app-transactions-page',
  imports: [ListScreen, ReceiptModal],
  template: `
    <app-list-screen
      title="Giao dịch"
      [rows]="rows()"
      [columns]="columns"
      [filters]="filters"
      [total]="total()"
      [(values)]="values"
      (reload)="load()"
    >
      @if (isAdmin) {
        <button screen-action type="button" class="primary" (click)="exportXlsx()">Xuất Excel</button>
      }
      @if (isAdmin) {
        <p screen-note class="hint">
          Xuất Excel lấy mọi giao dịch từ {{ date(range().from) }} đến {{ date(range().to) }} (chỉ theo ngày, không theo bộ lọc khác).
        </p>
      }
    </app-list-screen>
    @if (receipt(); as receipt) {
      <app-receipt-modal [receipt]="receipt" (closed)="closeReceipt()" />
    }
  `,
})
export class TransactionsPage implements OnInit {
  private readonly api = inject(AdminApi);
  private readonly toast = inject(ToastService);
  /** Báo cáo Excel chỉ dành cho quản trị. */
  protected readonly isAdmin = inject(AuthService).role() === 'ADMIN';

  protected readonly columns = tableColumns(TRANSACTION_COLUMNS, [
    { icon: 'view', label: 'In biên lai', run: (row) => void this.showReceipt(row as unknown as PaidTransaction) },
  ]);
  protected readonly receipt = signal<Receipt | null>(null);
  protected readonly filters = TRANSACTION_FILTERS;
  protected readonly date = viDate;
  protected readonly rows = signal<Row[]>([]);
  protected readonly total = signal(0);
  protected readonly values = signal<FilterValues>({});
  /** Khoảng ngày của báo cáo: theo bộ lọc, thiếu đầu nào thì lấy 30 ngày gần nhất. */
  protected readonly range = computed(() => {
    const fallback = lastDaysRange(DEFAULT_REPORT_DAYS);
    const values = this.values();
    return { from: values['timestampFrom'] || fallback.from, to: values['timestampTo'] || fallback.to };
  });

  ngOnInit(): void {
    void this.load();
  }

  protected async load(): Promise<void> {
    try {
      const page = await this.api.get<Page<Row>>('/api/transactions?size=100');
      this.rows.set(page.items);
      this.total.set(page.total);
    } catch (error) {
      this.toast.error(errorMessage(error));
    }
  }

  protected closeReceipt(): void {
    this.receipt.set(null);
  }

  private async showReceipt(txn: PaidTransaction): Promise<void> {
    try {
      const card = await this.api.get<Card>(`/api/cards/${txn.cardId}`);
      this.receipt.set(transactionReceipt(txn, `${card.studentCode} - ${card.fullName}`));
    } catch (error) {
      this.toast.error(errorMessage(error));
    }
  }

  protected async exportXlsx(): Promise<void> {
    const { from, to } = this.range();
    try {
      const file = await this.api.transactionReport(from, to);
      const link = document.createElement('a');
      link.href = URL.createObjectURL(file);
      link.download = `giao-dich-${from}-${to}.xlsx`;
      link.click();
      URL.revokeObjectURL(link.href);
    } catch (error) {
      this.toast.error(errorMessage(error));
    }
  }
}
