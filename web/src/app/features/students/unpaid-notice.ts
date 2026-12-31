import { DatePipe } from '@angular/common';
import { Component, computed, input, signal } from '@angular/core';

import { METER_KIND_LABELS } from '../../core/labels';
import { Card } from '../../core/models';
import { MoneyPipe, formatMoney } from '../../core/money.pipe';
import { viPeriod } from '../../shared/format';
import { Invoice, invoiceFormula, meterText } from '../finance/invoice-formula';
import { ReceiptModal } from '../finance/receipt-modal';
import { Receipt, invoiceReceipt } from '../finance/receipts';
import { unpaidTotal } from './overview-stats';

const CARD_ACTIVE = 1;

/** Câu nhắc về thẻ: đóng được ngay hay phải làm gì trước. Số dư là số máy chủ ghi sổ lần gần nhất. */
export function paymentHint(card: Card | undefined, total: number): string {
  if (!card) {
    return 'Bạn chưa có thẻ. Liên hệ ban quản lý ký túc xá để được phát hành thẻ.';
  }
  if (card.blacklisted || card.state !== CARD_ACTIVE) {
    return 'Thẻ của bạn đang không dùng được. Liên hệ ban quản lý ký túc xá trước khi đến đóng tiền.';
  }
  if (card.balance < total) {
    return `Số dư thẻ ${formatMoney(card.balance)}, còn thiếu ${formatMoney(total - card.balance)}. Hãy nạp thêm tiền tại quầy.`;
  }
  return `Số dư thẻ ${formatMoney(card.balance)}, đủ để đóng tất cả.`;
}

export interface PaymentNotice {
  period: string;
  sentAt: string;
}

/** Thông báo đóng tiền trên cổng sinh viên: các khoản chưa thu, cách tính và cách đóng. */
@Component({
  selector: 'app-unpaid-notice',
  imports: [DatePipe, MoneyPipe, ReceiptModal],
  template: `
    <section class="card notice" role="status">
      <h2>Thông báo đóng tiền</h2>
      <p class="notice-total">
        Bạn có <b>{{ ordered().length }}</b> khoản chưa đóng, tổng cộng <strong>{{ total() | money }}</strong>
      </p>
      @for (sent of sentNotices(); track sent.period) {
        <p>
          Ban quản lý đã gửi <b>phiếu báo thu kỳ {{ period(sent.period) }}</b> lúc
          {{ sent.sentAt | date: 'HH:mm dd/MM/yyyy' }}.
        </p>
      }
      <div>
        @for (invoice of ordered(); track invoice.id) {
          <div class="notice-item">
            <div>
              <b>{{ kindLabels[invoice.kind] }} kỳ {{ period(invoice.period) }}</b>
              @if (formula(invoice); as text) {
                <div>{{ text }}</div>
              }
              @if (meter(invoice.detail); as text) {
                <div class="hint">{{ text }}</div>
              }
            </div>
            <strong>{{ invoice.amount | money }}</strong>
            <button type="button" (click)="open(invoice)">Xem phiếu báo thu</button>
          </div>
        }
      </div>
      <p>
        <b>Cách đóng:</b> mang thẻ ký túc xá đến quầy thu phí, thu ngân quẹt thẻ để trừ tiền cho từng khoản. Tiền nằm
        trên thẻ nên không thanh toán được từ trang web.
      </p>
      <p class="hint">{{ hint() }}</p>
    </section>
    @if (receipt(); as receipt) {
      <app-receipt-modal [receipt]="receipt" (closed)="close()" />
    }
  `,
})
export class UnpaidNotice {
  readonly invoices = input.required<Invoice[]>();
  readonly card = input<Card | undefined>();
  readonly notices = input<PaymentNotice[]>([]);

  protected readonly kindLabels = METER_KIND_LABELS;
  protected readonly period = viPeriod;
  protected readonly formula = invoiceFormula;
  protected readonly meter = meterText;
  protected readonly receipt = signal<Receipt | null>(null);

  /** Khoản cũ nhất đứng trước. */
  protected readonly ordered = computed(() =>
    this.invoices()
      .filter((invoice) => !invoice.paid)
      .sort((a, b) => a.period.localeCompare(b.period)),
  );
  protected readonly total = computed(() => unpaidTotal(this.ordered()));
  /** Phiếu báo của kỳ đã đóng đủ thì không cần nhắc nữa. */
  protected readonly sentNotices = computed(() =>
    this.notices().filter((notice) => this.ordered().some((invoice) => invoice.period === notice.period)),
  );
  protected readonly hint = computed(() => paymentHint(this.card(), this.total()));

  protected open(invoice: Invoice): void {
    this.receipt.set(invoiceReceipt(invoice));
  }

  protected close(): void {
    this.receipt.set(null);
  }
}
