import { DatePipe } from '@angular/common';
import { Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { AdminApi } from '../../core/admin.api';
import { errorMessage } from '../../core/error-messages';
import { CARD_STATE_LABELS } from '../../core/labels';
import { Card } from '../../core/models';
import { MoneyPipe } from '../../core/money.pipe';
import {
  ORDER_STATUS_LABELS,
  REQUEST_STATUS_LABELS,
  REQUEST_TYPE_LABELS,
  SupportRequest,
  TopupOrder,
  orderReference,
} from '../../core/self-service';
import { ToastService } from '../../core/toast.service';

const TERMINATED = 3;
const MIN_TOPUP = 10_000;
const MAX_TOPUP = 10_000_000;

export type SelfServicePanel = 'card' | 'topup' | 'support';

/**
 * Phần sinh viên tự làm trên cổng: báo mất thẻ, tạo lệnh nạp tiền và gửi yêu cầu hỗ trợ. Mỗi việc là một mục của hồ sơ;
 * panel cho biết mục nào đang hiện.
 */
@Component({
  selector: 'app-self-service',
  imports: [DatePipe, FormsModule, MoneyPipe],
  template: `
    @switch (panel()) {
      @case ('card') {
        @for (card of cards(); track card.cardId) {
          <div class="self-row">
            <span>
              <b>{{ card.cardId }}</b> · {{ stateLabels[card.state] }}{{ card.blacklisted ? ' · đã báo mất' : '' }} · số dư
              {{ card.balance | money }}
            </span>
            @if (!card.blacklisted && card.state !== terminated) {
              <button type="button" class="danger" [disabled]="busy()" (click)="reportLost(card)">Báo mất thẻ</button>
            }
          </div>
        } @empty {
          <p class="hint">Bạn chưa được cấp thẻ.</p>
        }
        <p class="hint">Báo mất thì thẻ bị chặn ngay. Muốn có thẻ mới, gửi yêu cầu "Cấp lại thẻ" ở mục Yêu cầu hỗ trợ.</p>
      }
      @case ('topup') {
        <p class="hint">
          Tạo lệnh, nộp tiền tại quầy (ghi đúng mã lệnh). Sau khi quầy xác nhận, tiền vào thẻ ở lần quẹt thẻ tiếp theo.
        </p>
        <form class="modal-form" (ngSubmit)="createOrder()">
          <label class="field">
            <span class="field-label">Số tiền (đồng)</span>
            <input type="number" [min]="minTopup" [max]="maxTopup" step="1000" name="amount" [(ngModel)]="amount" />
          </label>
          <div class="toolbar">
            <button type="submit" class="primary" [disabled]="busy() || amount < minTopup || amount > maxTopup">
              Tạo lệnh nạp
            </button>
          </div>
        </form>
        <div>
          @for (order of orders(); track order.id) {
            <div class="self-row">
              <span>
                <b>{{ reference(order) }}</b> · {{ order.amount | money }} · {{ orderLabels[order.status] }} ·
                {{ order.createdAt | date: 'dd/MM/yyyy HH:mm' }}
              </span>
              @if (order.status === 'WAITING_PAYMENT') {
                <button type="button" [disabled]="busy()" (click)="cancel(order)">Hủy lệnh</button>
              }
            </div>
          } @empty {
            <p class="hint">Chưa có lệnh nạp nào.</p>
          }
        </div>
      }
      @case ('support') {
        <form class="modal-form" (ngSubmit)="createRequest()">
          <label class="field">
            <span class="field-label">Loại yêu cầu</span>
            <select name="type" [(ngModel)]="type">
              @for (code of typeCodes; track code) {
                <option [ngValue]="code">{{ typeLabels[code] }}</option>
              }
            </select>
          </label>
          <label class="field">
            <span class="field-label">Nội dung</span>
            <input type="text" maxlength="500" name="note" [(ngModel)]="note" />
          </label>
          <div class="toolbar">
            <button type="submit" class="primary" [disabled]="busy() || !note.trim()">Gửi yêu cầu</button>
          </div>
        </form>
        <div>
          @for (request of requests(); track request.id) {
            <div class="self-row">
              <span>
                <b>{{ typeLabels[request.type] }}</b> · {{ statusLabels[request.status] }} · {{ request.note }}
                @if (request.response) {
                  <br /><span class="hint">Phản hồi: {{ request.response }}</span>
                }
              </span>
              <span class="hint">{{ request.createdAt | date: 'dd/MM/yyyy HH:mm' }}</span>
            </div>
          } @empty {
            <p class="hint">Chưa có yêu cầu nào.</p>
          }
        </div>
      }
    }
  `,
})
export class SelfService implements OnInit {
  private readonly api = inject(AdminApi);
  private readonly toast = inject(ToastService);

  /** Việc đang hiện; null thì không hiện gì. */
  readonly panel = input<SelfServicePanel | null>(null);

  protected readonly terminated = TERMINATED;
  protected readonly minTopup = MIN_TOPUP;
  protected readonly maxTopup = MAX_TOPUP;
  protected readonly stateLabels = CARD_STATE_LABELS;
  protected readonly orderLabels = ORDER_STATUS_LABELS;
  protected readonly typeLabels = REQUEST_TYPE_LABELS;
  protected readonly statusLabels = REQUEST_STATUS_LABELS;
  protected readonly typeCodes = Object.keys(REQUEST_TYPE_LABELS);
  protected readonly reference = orderReference;

  protected readonly cards = signal<Card[]>([]);
  protected readonly orders = signal<TopupOrder[]>([]);
  protected readonly requests = signal<SupportRequest[]>([]);
  protected readonly busy = signal(false);
  /** Số việc còn đang chờ, để tên mục trong danh sách vẫn cho thấy khi chưa mở mục đó. */
  readonly openOrders = computed(
    () => this.orders().filter((order) => order.status !== 'APPLIED' && order.status !== 'CANCELLED').length,
  );
  readonly openRequests = computed(
    () => this.requests().filter((request) => request.status === 'PENDING' || request.status === 'APPROVED').length,
  );
  protected amount = 100_000;
  protected type = 'REISSUE_CARD';
  protected note = '';

  ngOnInit(): void {
    void this.load();
  }

  async load(): Promise<void> {
    try {
      const [cards, orders, requests] = await Promise.all([
        this.api.list<Card>('/api/me/cards'),
        this.api.list<TopupOrder>('/api/me/topup-orders'),
        this.api.list<SupportRequest>('/api/me/requests'),
      ]);
      this.cards.set(cards);
      this.orders.set(orders);
      this.requests.set(requests);
    } catch (error) {
      this.toast.error(errorMessage(error));
    }
  }

  protected reportLost(card: Card): void {
    if (!confirm(`Báo mất thẻ ${card.cardId}? Thẻ sẽ bị chặn ngay.`)) {
      return;
    }
    void this.run(() => this.api.post(`/api/me/cards/${card.cardId}/report-lost`, {}), 'Đã chặn thẻ');
  }

  protected createOrder(): void {
    void this.run(() => this.api.post('/api/me/topup-orders', { amount: this.amount }), 'Đã tạo lệnh nạp');
  }

  protected cancel(order: TopupOrder): void {
    void this.run(() => this.api.post(`/api/me/topup-orders/${order.id}/cancel`, {}), 'Đã hủy lệnh nạp');
  }

  protected createRequest(): void {
    void this.run(async () => {
      await this.api.post('/api/me/requests', { type: this.type, note: this.note });
      this.note = '';
    }, 'Đã gửi yêu cầu');
  }

  private async run(action: () => Promise<unknown>, success: string): Promise<void> {
    this.busy.set(true);
    try {
      await action();
      this.toast.show(success);
      await this.load();
    } catch (error) {
      this.toast.error(errorMessage(error));
    } finally {
      this.busy.set(false);
    }
  }
}
