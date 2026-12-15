import { Injectable, computed, inject, signal } from '@angular/core';

import { AdminApi } from './admin.api';
import { AuthService } from './auth.service';
import { formatMoney } from './money.pipe';
import { REQUEST_TYPE_LABELS, SupportRequest, TopupOrder, orderReference } from './self-service';
import { ToastService } from './toast.service';

const POLL_MILLIS = 30_000;

export interface Notice {
  key: string;
  title: string;
  detail: string;
  tab: 'orders' | 'requests';
}

/** Mọi việc sinh viên gửi lên còn đang chờ quản trị làm; đọc từ dữ liệu máy chủ nên không bị mất khi tải lại. */
export function pendingNotices(orders: TopupOrder[], requests: SupportRequest[]): Notice[] {
  const orderTitles: Record<string, string> = {
    WAITING_PAYMENT: 'Lệnh nạp chờ xác nhận tiền',
    APPLYING: 'Lệnh nạp kẹt khi ghi thẻ, cần kiểm tra',
  };
  const requestTitles: Record<string, string> = {
    PENDING: 'Yêu cầu chờ duyệt',
    APPROVED: 'Yêu cầu đã duyệt, chưa hoàn tất',
  };
  return [
    ...requests
      .filter((request) => request.status in requestTitles)
      .map((request): Notice => ({
        key: `request-${request.id}-${request.status}`,
        title: requestTitles[request.status],
        detail: `${REQUEST_TYPE_LABELS[request.type] ?? request.type} · ${request.studentCode} ${request.fullName}`,
        tab: 'requests',
      })),
    ...orders
      .filter((order) => order.status in orderTitles)
      .map((order): Notice => ({
        key: `order-${order.id}-${order.status}`,
        title: orderTitles[order.status],
        detail: `${orderReference(order)} · ${order.fullName} · ${formatMoney(order.amount)}`,
        tab: 'orders',
      })),
  ];
}

/** Chuông thông báo của quản trị: tự hỏi máy chủ định kỳ và báo nhanh khi có việc mới. */
@Injectable({ providedIn: 'root' })
export class NotificationsService {
  private readonly api = inject(AdminApi);
  private readonly auth = inject(AuthService);
  private readonly toast = inject(ToastService);

  readonly notices = signal<Notice[]>([]);
  readonly count = computed(() => this.notices().length);
  private known: Set<string> | null = null;
  private timer: ReturnType<typeof setInterval> | null = null;

  start(): void {
    this.timer ??= setInterval(() => void this.refresh(), POLL_MILLIS);
    void this.refresh();
  }

  async refresh(): Promise<void> {
    if (this.auth.user()?.role !== 'ADMIN') {
      this.stop();
      return;
    }
    try {
      const [orders, requests] = await Promise.all([
        this.api.list<TopupOrder>('/api/topup-orders'),
        this.api.list<SupportRequest>('/api/support-requests'),
      ]);
      const notices = pendingNotices(orders, requests);
      const fresh = notices.filter((notice) => this.known !== null && !this.known.has(notice.key));
      if (fresh.length > 0) {
        this.toast.show(`Có ${fresh.length} việc mới từ sinh viên`);
      }
      this.known = new Set(notices.map((notice) => notice.key));
      this.notices.set(notices);
    } catch {
      // Hỏi định kỳ chạy ngầm: máy chủ tạm lỗi thì giữ danh sách cũ, lần sau hỏi lại.
    }
  }

  private stop(): void {
    if (this.timer !== null) {
      clearInterval(this.timer);
      this.timer = null;
    }
    this.known = null;
    this.notices.set([]);
  }
}
