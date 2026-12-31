import { DatePipe } from '@angular/common';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';

import { AdminApi } from '../../core/admin.api';
import { AuthService } from '../../core/auth.service';
import { errorMessage } from '../../core/error-messages';
import { MoneyPipe } from '../../core/money.pipe';
import { NotificationsService } from '../../core/notifications.service';
import {
  ORDER_STATUS_LABELS,
  REQUEST_STATUS_LABELS,
  REQUEST_TYPE_LABELS,
  SupportRequest,
  TopupOrder,
  orderReference,
} from '../../core/self-service';
import { ToastService } from '../../core/toast.service';
import { PageHeader } from '../../layout/page-header';

type Tab = 'orders' | 'requests';

/** Việc sinh viên gửi lên: xác nhận tiền cho lệnh nạp và duyệt yêu cầu hỗ trợ. */
@Component({
  selector: 'app-requests-page',
  imports: [DatePipe, FormsModule, RouterLink, PageHeader, MoneyPipe],
  template: `
    <div class="page">
      <app-page-header title="Yêu cầu của sinh viên">
        <button type="button" (click)="load()">Tải lại</button>
      </app-page-header>
      <main class="view">
        <div class="tabs" role="tablist">
          <button type="button" role="tab" [class.active]="tab() === 'orders'" (click)="tab.set('orders')">
            Lệnh nạp tiền ({{ waitingOrders() }} chờ xác nhận)
          </button>
          <button type="button" role="tab" [class.active]="tab() === 'requests'" (click)="tab.set('requests')">
            Yêu cầu hỗ trợ ({{ pendingRequests() }} chờ duyệt)
          </button>
        </div>
        @if (tab() === 'orders') {
          <div class="card">
            <p class="hint">
              Chỉ bấm "Đã nhận tiền" khi quầy đã thu đủ. Tiền vào thẻ khi sinh viên quẹt thẻ ở màn Quẹt thẻ.
            </p>
            @for (order of orders(); track order.id) {
              <div class="self-row">
                <span>
                  <b>{{ reference(order) }}</b> ·
                  <a [routerLink]="['/admin/students', order.studentId]">{{ order.fullName }}</a> ·
                  {{ order.amount | money }} · {{ orderLabels[order.status] }} ·
                  {{ order.createdAt | date: 'dd/MM/yyyy HH:mm' }}
                </span>
                @if (isAdmin && order.status === 'WAITING_PAYMENT') {
                  <span class="toolbar">
                    <button type="button" class="primary" [disabled]="busy()" (click)="confirmPayment(order)">
                      Đã nhận tiền
                    </button>
                    <button type="button" class="danger" [disabled]="busy()" (click)="cancel(order)">Hủy</button>
                  </span>
                }
              </div>
            } @empty {
              <p class="hint">Chưa có lệnh nạp nào.</p>
            }
          </div>
        } @else {
          <div class="card">
            <p class="hint">Duyệt xong, làm việc đó ở màn tương ứng rồi quay lại bấm "Hoàn tất".</p>
            @for (request of requests(); track request.id) {
              <div class="self-row">
                <span>
                  <b>{{ typeLabels[request.type] }}</b> ·
                  <a [routerLink]="['/admin/students', request.studentId]">{{ request.studentCode }} {{ request.fullName }}</a>
                  · {{ statusLabels[request.status] }} · {{ request.createdAt | date: 'dd/MM/yyyy HH:mm' }}
                  <br />{{ request.note }}
                  @if (request.response) {
                    <br /><span class="hint">Phản hồi: {{ request.response }}</span>
                  }
                </span>
                @if (request.status === 'PENDING') {
                  <span class="toolbar">
                    <input
                      type="text"
                      maxlength="500"
                      placeholder="Phản hồi (bắt buộc khi từ chối)"
                      [name]="'response' + request.id"
                      [(ngModel)]="responses[request.id]"
                    />
                    <button type="button" class="primary" [disabled]="busy()" (click)="decide(request, true)">Duyệt</button>
                    <button
                      type="button"
                      class="danger"
                      [disabled]="busy() || !responses[request.id]?.trim()"
                      (click)="decide(request, false)"
                    >
                      Từ chối
                    </button>
                  </span>
                } @else if (request.status === 'APPROVED') {
                  <button type="button" [disabled]="busy()" (click)="complete(request)">Hoàn tất</button>
                }
              </div>
            } @empty {
              <p class="hint">Chưa có yêu cầu nào.</p>
            }
          </div>
        }
      </main>
    </div>
  `,
})
export class RequestsPage implements OnInit {
  private readonly api = inject(AdminApi);
  private readonly toast = inject(ToastService);
  private readonly route = inject(ActivatedRoute);
  private readonly notifications = inject(NotificationsService);
  /** Xác nhận tiền nạp chỉ dành cho quản trị; quản lý KTX chỉ xem lệnh nạp. */
  protected readonly isAdmin = inject(AuthService).role() === 'ADMIN';

  protected readonly orderLabels = ORDER_STATUS_LABELS;
  protected readonly typeLabels = REQUEST_TYPE_LABELS;
  protected readonly statusLabels = REQUEST_STATUS_LABELS;
  protected readonly reference = orderReference;

  protected readonly tab = signal<Tab>('orders');
  protected readonly orders = signal<TopupOrder[]>([]);
  protected readonly requests = signal<SupportRequest[]>([]);
  protected readonly busy = signal(false);
  protected readonly waitingOrders = computed(() => this.orders().filter((o) => o.status === 'WAITING_PAYMENT').length);
  protected readonly pendingRequests = computed(() => this.requests().filter((r) => r.status === 'PENDING').length);
  protected responses: Record<number, string> = {};

  ngOnInit(): void {
    // Bấm một thông báo khi đang ở sẵn màn này thì chỉ đổi tham số, nên phải theo dõi để chuyển tab và tải lại.
    this.route.queryParamMap.subscribe((params) => {
      this.tab.set(params.get('tab') === 'requests' ? 'requests' : 'orders');
      void this.load();
    });
  }

  protected async load(): Promise<void> {
    try {
      const [orders, requests] = await Promise.all([
        this.api.list<TopupOrder>('/api/topup-orders'),
        this.api.list<SupportRequest>('/api/support-requests'),
      ]);
      this.orders.set(orders);
      this.requests.set(requests);
    } catch (error) {
      this.toast.error(errorMessage(error));
    }
  }

  protected confirmPayment(order: TopupOrder): void {
    void this.run(() => this.api.post(`/api/topup-orders/${order.id}/confirm`, {}), 'Đã xác nhận, chờ quẹt thẻ');
  }

  protected cancel(order: TopupOrder): void {
    void this.run(() => this.api.post(`/api/topup-orders/${order.id}/cancel`, {}), 'Đã hủy lệnh nạp');
  }

  protected decide(request: SupportRequest, approve: boolean): void {
    const body = { approve, response: this.responses[request.id]?.trim() || null };
    void this.run(
      () => this.api.post(`/api/support-requests/${request.id}/decision`, body),
      approve ? 'Đã duyệt yêu cầu' : 'Đã từ chối yêu cầu',
    );
  }

  protected complete(request: SupportRequest): void {
    void this.run(() => this.api.post(`/api/support-requests/${request.id}/complete`, {}), 'Đã hoàn tất yêu cầu');
  }

  private async run(action: () => Promise<unknown>, success: string): Promise<void> {
    this.busy.set(true);
    try {
      await action();
      this.toast.show(success);
    } catch (error) {
      this.toast.error(errorMessage(error));
    } finally {
      await this.load();
      void this.notifications.refresh();
      this.busy.set(false);
    }
  }
}
