import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { AdminApi } from '../../core/admin.api';
import { errorMessage } from '../../core/error-messages';
import { METER_KIND_LABELS, SERVICE_LABELS } from '../../core/labels';
import { MoneyPipe, formatMoney } from '../../core/money.pipe';
import { ToastService } from '../../core/toast.service';
import { PageHeader } from '../../layout/page-header';
import { viPeriod } from '../../shared/format';
import { PrintDoc } from '../../shared/print/print-doc';
import { monthRange } from './dates';

const TOPUP = 1;

interface Monthly {
  period: string;
  transactions: { type: number; serviceCode: number; count: number; amount: number }[];
  invoices: { kind: string; count: number; amount: number; paidCount: number; paidAmount: number }[];
  entries: number;
  violations: number;
}

/** Mã máy chủ dùng trong báo cáo cho lần ghi chuyển số dư, để không tính thành tiền nạp mới. */
const TRANSFER_SERVICE_CODE = 9;

@Component({
  selector: 'app-monthly-report-page',
  imports: [FormsModule, PageHeader, PrintDoc, MoneyPipe],
  template: `
    <div class="page">
      <app-page-header title="Báo cáo tháng">
        <button type="button" class="primary" [disabled]="!report()" (click)="print()">In / lưu PDF</button>
      </app-page-header>
      <main class="view">
        <div class="card">
          <label class="filter">
            <span>Kỳ báo cáo</span>
            <input type="month" name="period" [ngModel]="period" (ngModelChange)="choose($event)" />
          </label>
        </div>
        @if (report(); as r) {
          <div class="card">
            <app-print-doc
              [title]="'BÁO CÁO THÁNG ' + periodLabel(r.period)"
              [number]="'BC-' + r.period"
              [signatures]="false"
              [lines]="[
                { label: 'Tổng nạp vào thẻ', value: money(topup()) },
                { label: 'Tổng thanh toán', value: money(spend()) },
                { label: 'Lượt ra vào', value: '' + r.entries },
                { label: 'Vi phạm giới nghiêm', value: '' + r.violations }
              ]"
            >
              <h2>Giao dịch theo dịch vụ</h2>
              <table>
                <thead><tr><th>Loại</th><th>Số giao dịch</th><th>Số tiền</th></tr></thead>
                <tbody>
                  @for (line of r.transactions; track $index) {
                    <tr>
                      <td>{{ line.type === topupType ? (line.serviceCode === transferCode ? 'Chuyển số dư từ thẻ cũ' : 'Nạp tiền') : services[line.serviceCode] }}</td>
                      <td>{{ line.count }}</td>
                      <td>{{ line.amount | money }}</td>
                    </tr>
                  } @empty {
                    <tr><td colspan="3">Không có giao dịch</td></tr>
                  }
                </tbody>
              </table>
              <h2>Khoản thu trong kỳ</h2>
              <table>
                <thead><tr><th>Khoản</th><th>Phải thu</th><th>Đã thu</th><th>Còn lại</th></tr></thead>
                <tbody>
                  @for (line of r.invoices; track line.kind) {
                    <tr>
                      <td>{{ kinds[line.kind] }}</td>
                      <td>{{ line.amount | money }} ({{ line.count }})</td>
                      <td>{{ line.paidAmount | money }} ({{ line.paidCount }})</td>
                      <td>{{ line.amount - line.paidAmount | money }}</td>
                    </tr>
                  } @empty {
                    <tr><td colspan="4">Không có khoản thu</td></tr>
                  }
                </tbody>
              </table>
            </app-print-doc>
          </div>
        }
      </main>
    </div>
  `,
})
export class MonthlyReportPage implements OnInit {
  private readonly api = inject(AdminApi);
  private readonly toast = inject(ToastService);
  protected readonly topupType = TOPUP;
  protected readonly services = SERVICE_LABELS;
  protected readonly transferCode = TRANSFER_SERVICE_CODE;
  protected readonly kinds = METER_KIND_LABELS;
  protected readonly periodLabel = viPeriod;
  protected readonly money = formatMoney;
  protected readonly report = signal<Monthly | null>(null);
  protected period = monthRange(new Date()).from.slice(0, 7);

  protected readonly topup = computed(() => this.total(true));
  protected readonly spend = computed(() => this.total(false));

  ngOnInit(): void {
    void this.load();
  }

  protected choose(period: string): void {
    this.period = period;
    void this.load();
  }

  protected print(): void {
    window.print();
  }

  private total(topup: boolean): number {
    return (this.report()?.transactions ?? [])
      .filter((line) => (line.type === TOPUP) === topup && line.serviceCode !== TRANSFER_SERVICE_CODE)
      .reduce((sum, line) => sum + line.amount, 0);
  }

  private async load(): Promise<void> {
    if (!this.period) {
      return;
    }
    try {
      this.report.set(await this.api.get<Monthly>(`/api/reports/monthly?period=${this.period}`));
    } catch (error) {
      this.toast.error(errorMessage(error));
    }
  }
}
