import { DatePipe } from '@angular/common';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';

import { AdminApi } from '../../core/admin.api';
import { errorMessage } from '../../core/error-messages';
import { METER_KIND_LABELS } from '../../core/labels';
import { MoneyPipe } from '../../core/money.pipe';
import { ToastService } from '../../core/toast.service';
import { PageHeader } from '../../layout/page-header';
import { viPeriod } from '../../shared/format';
import { Modal } from '../../shared/ui/modal';
import { BillingPreview, groupIssues, issueText } from './billing-preview';
import { monthRange } from './dates';
import { Invoice } from './invoice-formula';
import { totalsOf } from './invoice-summary';
import { BILL_KINDS, RoomBill, roomBills, roomFormula } from './room-bill';
import { RoomBillPrint } from './room-bill-print';

interface Notice {
  studentId: number;
  sentAt: string;
}

/**
 * Thu tiền của một tháng. Chọn "Tất cả phòng" để xem toàn cảnh, chọn một phòng để xem hóa đơn gộp, tạo khoản thu và
 * gửi phiếu báo của riêng phòng đó.
 */
@Component({
  selector: 'app-billing-period-page',
  imports: [DatePipe, FormsModule, RouterLink, PageHeader, Modal, MoneyPipe, RoomBillPrint],
  template: `
    <div class="page">
      <app-page-header title="Thu tiền theo tháng">
        <button type="button" (click)="load()">Tải lại</button>
      </app-page-header>
      <main class="view">
        <div class="card">
          <div class="screen-tools">
            <label class="filter">
              <span>Kỳ thu</span>
              <input type="month" name="period" [ngModel]="period()" (ngModelChange)="choose($event)" />
            </label>
            <label class="filter">
              <span>Phòng</span>
              <select name="room" [ngModel]="room()" (ngModelChange)="room.set($event)">
                <option value="">Tất cả phòng</option>
                @for (bill of bills(); track bill.roomCode) {
                  <option [value]="bill.roomCode">{{ bill.roomCode }}</option>
                }
              </select>
            </label>
            <a class="button-link" routerLink="/admin/meter-readings">Nhập chỉ số</a>
            <a class="button-link" routerLink="/admin/tariffs">Đơn giá điện nước</a>
            <a class="button-link" routerLink="/admin/room-fees">Giá phòng</a>
          </div>
        </div>

        @if (preview(); as p) {
          @if (selected(); as bill) {
            <div class="card">
              <h2>Hóa đơn phòng {{ bill.roomCode }}, kỳ {{ periodText() }}</h2>
              <table>
                <thead><tr><th>Khoản</th><th>Cách tính</th><th>Cả phòng</th><th>Tình trạng</th></tr></thead>
                <tbody>
                  @for (line of kindLines(); track line.kind) {
                    <tr>
                      <td>{{ kindLabels[line.kind] }}</td>
                      <td>{{ line.formula || '-' }}</td>
                      <td>{{ line.amount | money }}</td>
                      <td>{{ line.status }}</td>
                    </tr>
                  }
                  <tr>
                    <td><b>Tổng</b></td>
                    <td></td>
                    <td><b>{{ bill.total | money }}</b></td>
                    <td>Còn phải đóng {{ bill.owing | money }}</td>
                  </tr>
                </tbody>
              </table>
              <h3>Chia cho từng người</h3>
              <table>
                <thead>
                  <tr><th>Sinh viên</th><th>Tiền phòng</th><th>Điện</th><th>Nước</th><th>Tổng</th><th>Còn đóng</th><th>Phiếu báo</th></tr>
                </thead>
                <tbody>
                  @for (student of bill.students; track student.studentId) {
                    <tr>
                      <td>
                        <a [routerLink]="['/admin/students', student.studentId]">{{ student.studentCode }} {{ student.fullName }}</a>
                      </td>
                      <td>{{ student.amounts['ROOM'] | money }}</td>
                      <td>{{ student.amounts['ELECTRIC'] | money }}</td>
                      <td>{{ student.amounts['WATER'] | money }}</td>
                      <td>{{ student.total | money }}</td>
                      <td>{{ student.owing | money }}</td>
                      <td>
                        @if (sentAt().get(student.studentId); as at) {
                          Đã gửi {{ at | date: 'dd/MM HH:mm' }}
                        } @else {
                          Chưa gửi
                        }
                      </td>
                    </tr>
                  } @empty {
                    <tr><td colspan="7">Chưa có khoản nào tính được cho phòng này.</td></tr>
                  }
                </tbody>
              </table>
              @if (bill.planned > 0) {
                <p class="hint">
                  Còn {{ bill.planned }} khoản chưa tạo (đã tính trong tổng ở trên). Tạo xong mới gửi và in được các khoản đó.
                </p>
              }
              <div class="toolbar">
                <button type="button" class="primary" [disabled]="busy() || bill.planned === 0" (click)="confirming.set(true)">
                  Tạo {{ bill.planned }} khoản của phòng
                </button>
                <button type="button" [disabled]="busy() || owingIds().length === 0" (click)="send()">
                  Gửi phiếu báo ({{ owingIds().length }} người)
                </button>
                <button type="button" [disabled]="bill.owing === 0" (click)="printing.set(printable())">In phiếu báo phòng</button>
              </div>
            </div>
          } @else {
            <div class="card">
              <h2>Các phòng, kỳ {{ periodText() }}</h2>
              <p class="hint">
                {{ p.roomsWithReadings }}/{{ p.occupiedRooms }} phòng đang có người đã nhập đủ chỉ số điện và nước. Bấm một
                phòng để xem hóa đơn gộp.
              </p>
              <table>
                <thead>
                  <tr><th>Phòng</th><th>Số người</th><th>Tiền phòng</th><th>Điện</th><th>Nước</th><th>Tổng</th><th>Chưa tạo</th><th>Còn đóng</th></tr>
                </thead>
                <tbody>
                  @for (bill of bills(); track bill.roomCode) {
                    <tr>
                      <td><button type="button" class="link" (click)="room.set(bill.roomCode)">{{ bill.roomCode }}</button></td>
                      <td>{{ bill.students.length }}</td>
                      <td>{{ bill.amounts['ROOM'] | money }}</td>
                      <td>{{ bill.amounts['ELECTRIC'] | money }}</td>
                      <td>{{ bill.amounts['WATER'] | money }}</td>
                      <td><b>{{ bill.total | money }}</b></td>
                      <td>{{ bill.planned }}</td>
                      <td>{{ bill.owing | money }}</td>
                    </tr>
                  } @empty {
                    <tr><td colspan="8">Chưa có phòng nào có người ở.</td></tr>
                  }
                </tbody>
              </table>
              @if (issues().length > 0) {
                <h3>Chỗ còn thiếu</h3>
                @for (issue of issues(); track issue.reason) {
                  <p><b>{{ issue.label }}</b> ({{ issue.rooms.length }} phòng): {{ issue.rooms.join('; ') }}</p>
                }
              }
              <div class="toolbar">
                <button type="button" class="primary" [disabled]="busy() || newCount() === 0" (click)="confirming.set(true)">
                  Tạo {{ newCount() }} khoản thu (tất cả phòng)
                </button>
                <button type="button" [disabled]="busy() || owingIds().length === 0" (click)="send()">
                  Gửi phiếu báo ({{ owingIds().length }} người còn nợ)
                </button>
              </div>
            </div>
            @if (totals(); as t) {
              <div class="card">
                <h2>Theo dõi thu tiền</h2>
                <div class="kpi-grid">
                  <div class="kpi"><span class="kpi-label">Phải thu</span><strong>{{ t.billed | money }}</strong></div>
                  <div class="kpi ok"><span class="kpi-label">Đã thu</span><strong>{{ t.paid | money }}</strong></div>
                  <div class="kpi warn"><span class="kpi-label">Còn lại</span><strong>{{ t.remaining | money }}</strong></div>
                  <div class="kpi">
                    <span class="kpi-label">Sinh viên còn nợ</span><strong>{{ t.owingStudents }}/{{ t.students }}</strong>
                  </div>
                </div>
                <div class="toolbar">
                  <a class="button-link" routerLink="/admin/invoices" [queryParams]="{ period: period() }">Xem từng khoản</a>
                </div>
              </div>
            }
          }
        }
      </main>
    </div>
    @if (confirming()) {
      <app-modal title="Tạo khoản thu" (closed)="confirming.set(false)">
        <p>
          Tạo <b>{{ selected()?.planned ?? newCount() }}</b> khoản thu kỳ {{ periodText() }}
          {{ room() ? 'cho phòng ' + room() : 'cho tất cả phòng' }}? Khoản đã tạo không xóa được trên hệ thống.
        </p>
        <button modal-footer type="button" class="primary" [disabled]="busy()" (click)="generate()">Tạo</button>
        <button modal-footer type="button" (click)="confirming.set(false)">Đóng</button>
      </app-modal>
    }
    @if (printing(); as bill) {
      <app-room-bill-print [bill]="bill" [period]="period()" (closed)="printing.set(null)" />
    }
  `,
})
export class BillingPeriodPage implements OnInit {
  private readonly api = inject(AdminApi);
  private readonly toast = inject(ToastService);

  protected readonly kindLabels = METER_KIND_LABELS;
  protected readonly period = signal(monthRange(new Date()).from.slice(0, 7));
  protected readonly room = signal('');
  protected readonly preview = signal<BillingPreview | null>(null);
  protected readonly invoices = signal<Invoice[]>([]);
  private readonly notices = signal<Notice[]>([]);
  protected readonly confirming = signal(false);
  protected readonly printing = signal<RoomBill | null>(null);
  protected readonly busy = signal(false);

  protected readonly periodText = computed(() => viPeriod(this.period()));
  protected readonly bills = computed(() => {
    const preview = this.preview();
    return preview ? roomBills(this.invoices(), preview) : [];
  });
  protected readonly selected = computed(() => this.bills().find((bill) => bill.roomCode === this.room()));
  protected readonly issues = computed(() => groupIssues(this.preview()?.issues ?? []));
  protected readonly newCount = computed(() => this.preview()?.lines.length ?? 0);
  protected readonly totals = computed(() => totalsOf(this.invoices()));
  protected readonly sentAt = computed(() => new Map(this.notices().map((notice) => [notice.studentId, notice.sentAt])));
  /** Người còn khoản đã tạo mà chưa đóng, của phòng đang chọn hoặc mọi phòng. */
  protected readonly owingIds = computed(() => {
    const selected = this.selected();
    return (selected ? [selected] : this.bills())
      .flatMap((bill) => bill.students)
      .filter((student) => student.owing > 0)
      .map((student) => student.studentId);
  });

  protected readonly kindLines = computed(() => {
    const bill = this.selected();
    if (!bill) {
      return [];
    }
    return BILL_KINDS.map((kind) => {
      const items = bill.items.filter((item) => item.kind === kind);
      const missing = (this.preview()?.issues ?? [])
        .filter((issue) => issue.roomCode === bill.roomCode && issue.kind === kind)
        .map((issue) => issueText(issue, this.period()));
      const planned = items.filter((item) => item.status === 'planned').length;
      const paid = items.filter((item) => item.status === 'paid').length;
      const state =
        planned > 0 ? `Chưa tạo ${planned} khoản` : items.length > 0 ? `Đã tạo, đã đóng ${paid}/${items.length}` : '';
      return {
        kind,
        formula: roomFormula(kind, bill.items),
        amount: bill.amounts[kind],
        status: [state, ...missing].filter(Boolean).join('. ') || 'Chưa có dữ liệu',
      };
    });
  });

  ngOnInit(): void {
    void this.load();
  }

  protected choose(period: string): void {
    // Ô tháng trả chuỗi rỗng khi đang xóa dở.
    if (period) {
      this.period.set(period);
      this.preview.set(null);
      void this.load();
    }
  }

  protected async load(): Promise<void> {
    const period = this.period();
    try {
      const [preview, invoices, notices] = await Promise.all([
        this.api.get<BillingPreview>(`/api/billing-periods/preview?period=${period}`),
        this.api.list<Invoice>(`/api/invoices?period=${period}`),
        this.api.list<Notice>(`/api/billing-periods/notices?period=${period}`),
      ]);
      // Đổi kỳ liên tiếp thì bỏ kết quả của kỳ cũ về muộn.
      if (period === this.period()) {
        this.preview.set(preview);
        this.invoices.set(invoices);
        this.notices.set(notices);
      }
    } catch (error) {
      this.toast.error(errorMessage(error));
    }
  }

  /** Phiếu in chỉ gồm khoản đã tạo. */
  protected printable(): RoomBill | null {
    const preview = this.preview();
    if (!preview) {
      return null;
    }
    return roomBills(this.invoices(), { ...preview, lines: [] }).find((bill) => bill.roomCode === this.room()) ?? null;
  }

  protected generate(): Promise<void> {
    const body = { period: this.period(), roomCode: this.room() || null };
    return this.run(async () => {
      const result = (await this.api.post('/api/billing-periods/generate', body)) as { created: number };
      this.confirming.set(false);
      return `Đã tạo ${result.created} khoản thu`;
    });
  }

  protected send(): Promise<void> {
    const body = { period: this.period(), studentIds: this.owingIds() };
    return this.run(async () => {
      const result = (await this.api.post('/api/billing-periods/notices', body)) as { sent: number };
      return `Đã gửi phiếu báo cho ${result.sent} sinh viên trên cổng sinh viên`;
    });
  }

  private async run(action: () => Promise<string>): Promise<void> {
    this.busy.set(true);
    try {
      this.toast.show(await action());
      await this.load();
    } catch (error) {
      this.toast.error(errorMessage(error));
    } finally {
      this.busy.set(false);
    }
  }
}
