import { NgTemplateOutlet } from '@angular/common';
import { Component, computed, effect, inject, input, model, signal } from '@angular/core';
import { ColDef } from 'ag-grid-community';

import { AdminApi } from '../../core/admin.api';
import { errorMessage } from '../../core/error-messages';
import { CARD_STATE_LABELS } from '../../core/labels';
import { Card, Page, Student } from '../../core/models';
import { MoneyPipe } from '../../core/money.pipe';
import { ToastService } from '../../core/toast.service';
import { AppGrid } from '../../shared/grid/app-grid';
import { Row } from '../../shared/grid/grid-columns';
import { tableColumns } from '../../shared/grid/table-columns';
import { NavSection, SectionNav } from '../../shared/ui/section-nav';
import { Invoice } from '../finance/invoice-formula';
import { ACCESS_COLUMNS, INVOICE_COLUMNS, TRANSACTION_COLUMNS } from '../list/columns';
import { monthAccess, unpaidTotal } from './overview-stats';
import { PaymentNotice, UnpaidNotice } from './unpaid-notice';
import { viDate } from '../../shared/format';

const CARD_TERMINATED = 3;

interface TransactionRow {
  type: number;
  serviceCode: number;
  amount: number;
  timestamp: number;
}

interface AccessRow {
  direction: number;
  result: number;
  timestamp: number;
}

type ListKey = 'transactions' | 'invoices' | 'access';

/** Bỏ các cột nói về chính sinh viên đang xem. */
const own = (columns: ColDef<Row>[]) =>
  tableColumns(columns.filter((column) => column.field !== 'studentCode' && column.field !== 'fullName'));

const LISTS: Record<ListKey, { columns: ColDef<Row>[]; empty: string }> = {
  transactions: { columns: own(TRANSACTION_COLUMNS), empty: 'Chưa có giao dịch.' },
  invoices: { columns: own(INVOICE_COLUMNS), empty: 'Chưa có khoản thu.' },
  access: { columns: own(ACCESS_COLUMNS), empty: 'Chưa có lượt ra vào.' },
};

const SECTIONS: NavSection[] = [
  { key: 'overview', label: 'Tổng quan', hint: 'Các số liệu chính của sinh viên.' },
  { key: 'personal', label: 'Thông tin cá nhân', hint: 'Họ tên, mã sinh viên, ngày sinh và lớp học.' },
  { key: 'residency', label: 'Nội trú và hợp đồng', hint: 'Phòng đang ở và thời hạn hợp đồng nội trú.' },
  { key: 'account', label: 'Tài khoản đăng nhập', hint: 'Tài khoản dùng để đăng nhập cổng sinh viên.' },
  { key: 'card', label: 'Thẻ', hint: 'Thẻ ký túc xá đang dùng.' },
  { key: 'transactions', label: 'Lịch sử giao dịch', hint: 'Nạp tiền và thanh toán bằng thẻ.' },
  { key: 'invoices', label: 'Khoản thu', hint: 'Điện, nước và tiền phòng.' },
  { key: 'access', label: 'Lịch sử ra vào', hint: 'Các lượt ra vào cổng ký túc xá.' },
];

/**
 * Hồ sơ chia mục: cột trái là danh sách mục, bên phải hiện nội dung của mục đang chọn. own = true là cổng sinh viên
 * (API /api/me, máy chủ tự xác định sinh viên). withAccount = true thêm mục tài khoản, nội dung đánh dấu account được
 * chèn vào mục đó.
 */
@Component({
  selector: 'app-student-overview',
  imports: [MoneyPipe, AppGrid, UnpaidNotice, SectionNav, NgTemplateOutlet],
  template: `
    @if (own() && unpaid() > 0) {
      <app-unpaid-notice [invoices]="invoices()" [card]="card()" [notices]="notices()" />
    }

    <app-section-nav title="Nội dung hồ sơ" [sections]="sections()" [(active)]="active">
        @switch (key()) {
          @case ('overview') {
            <div class="kpi-grid">
              <div class="kpi">
                <span class="kpi-label">Số dư trên thẻ</span>
                <strong>{{ card() ? (card()!.balance | money) : 'Chưa có thẻ' }}</strong>
              </div>
              <div class="kpi" [class.warn]="unpaid() > 0">
                <span class="kpi-label">Chưa thanh toán</span>
                <strong>{{ unpaid() | money }}</strong>
              </div>
              <div class="kpi">
                <span class="kpi-label">Ra vào tháng này</span>
                <strong>{{ month().total }} lượt</strong>
              </div>
              <div class="kpi" [class.warn]="month().violations > 0">
                <span class="kpi-label">Vi phạm giới nghiêm tháng này</span>
                <strong>{{ month().violations }}</strong>
              </div>
            </div>
          }
          @case ('personal') {
            <dl class="info-list">
              <div><dt>Họ tên</dt><dd>{{ student().fullName }}</dd></div>
              <div><dt>Mã sinh viên</dt><dd>{{ student().studentCode }}</dd></div>
              <div><dt>Ngày sinh</dt><dd>{{ date(student().dateOfBirth) }}</dd></div>
              <div><dt>Lớp</dt><dd>{{ student().className || 'Chưa có' }}</dd></div>
            </dl>
          }
          @case ('residency') {
            <dl class="info-list">
              <div><dt>Tòa nhà</dt><dd>{{ student().buildingCode || 'Chưa xếp' }}</dd></div>
              <div><dt>Phòng</dt><dd>{{ student().roomCode || 'Chưa xếp' }}</dd></div>
              <div><dt>Hạn hợp đồng</dt><dd>{{ date(student().contractEnd) }}</dd></div>
            </dl>
          }
          @case ('account') {
            <ng-content select="[account]" />
          }
          @case ('card') {
            @if (card(); as card) {
              <dl class="info-list">
                <div><dt>Mã thẻ</dt><dd class="mono">{{ card.cardId }}</dd></div>
                <div><dt>Trạng thái</dt><dd>{{ stateLabels[card.state] }}</dd></div>
                <div><dt>Bị chặn</dt><dd>{{ card.blacklisted ? 'Có' : 'Không' }}</dd></div>
                <div><dt>Số dư</dt><dd>{{ card.balance | money }}</dd></div>
              </dl>
            } @else {
              <p class="hint">Chưa phát hành thẻ.</p>
            }
          }
          @case ('transactions') {
            <ng-container *ngTemplateOutlet="listView; context: { $implicit: listOf('transactions') }" />
          }
          @case ('invoices') {
            <ng-container *ngTemplateOutlet="listView; context: { $implicit: listOf('invoices') }" />
          }
          @case ('access') {
            <ng-container *ngTemplateOutlet="listView; context: { $implicit: listOf('access') }" />
          }
          @default {
            <ng-content select="[extra]" />
          }
        }
    </app-section-nav>

    <ng-template #listView let-list>
      @if (list.rows.length > 0) {
        <app-grid [rowData]="list.rows" [columnDefs]="list.columns" [pagination]="false" />
      } @else {
        <p class="hint">{{ list.empty }}</p>
      }
    </ng-template>
  `,
})
export class StudentOverview {
  readonly student = input.required<Student>();
  readonly own = input(false);
  /** Thêm mục tài khoản đăng nhập (chỉ cổng quản trị). */
  readonly withAccount = input(false);
  /** Mục do trang chứa thêm vào sau các mục có sẵn; nội dung của mục đánh dấu extra được chèn vào đó. */
  readonly extraSections = input<NavSection[]>([]);
  /** Khóa mục đang chọn, để trang chứa biết mục nào đang mở. */
  readonly active = model('overview');

  private readonly api = inject(AdminApi);
  private readonly toast = inject(ToastService);

  protected readonly date = viDate;
  protected readonly stateLabels = CARD_STATE_LABELS;

  private readonly cards = signal<Card[]>([]);
  protected readonly transactions = signal<TransactionRow[]>([]);
  protected readonly invoices = signal<Invoice[]>([]);
  protected readonly notices = signal<PaymentNotice[]>([]);
  protected readonly access = signal<AccessRow[]>([]);

  protected readonly sections = computed(() => [
    ...SECTIONS.filter((section) => section.key !== 'account' || this.withAccount()),
    ...this.extraSections(),
  ]);
  /** Khóa mục đang hiện; khóa không còn trong danh sách thì quay về Tổng quan. */
  protected readonly key = computed(() =>
    this.sections().some((section) => section.key === this.active()) ? this.active() : 'overview',
  );

  /** Thẻ chưa bị hủy (mỗi sinh viên tối đa một). */
  protected readonly card = computed(() => this.cards().find((card) => card.state !== CARD_TERMINATED));
  protected readonly unpaid = computed(() => unpaidTotal(this.invoices()));
  protected readonly month = computed(() => monthAccess(this.access()));
  private readonly studentId = computed(() => this.student().id);

  constructor() {
    effect(() => void this.load(this.studentId()));
  }

  reload(): Promise<void> {
    return this.load(this.studentId());
  }

  protected listOf(key: ListKey): { rows: Row[]; columns: ColDef<Row>[]; empty: string } {
    const rows = { transactions: this.transactions(), invoices: this.invoices(), access: this.access() }[key];
    return { rows: rows as unknown as Row[], columns: LISTS[key].columns, empty: LISTS[key].empty };
  }

  private async load(id: number): Promise<void> {
    const base = this.own() ? '/api/me' : '/api';
    const filter = this.own() ? '' : `studentId=${id}`;
    try {
      const [cards, transactions, invoices, access, notices] = await Promise.all([
        this.api.list<Card>(`${base}/cards?${filter}`.replace(/\?$/, '')),
        this.api.get<Page<TransactionRow>>(`${base}/transactions?size=100&${filter}`.replace(/&$/, '')),
        this.api.list<Invoice>(`${base}/invoices?${filter}`.replace(/\?$/, '')),
        this.api.get<Page<AccessRow>>(`${base}/access-logs?size=100&${filter}`.replace(/&$/, '')),
        // Phiếu báo chỉ hiện cho chính sinh viên.
        this.own() ? this.api.list<PaymentNotice>('/api/me/notices') : Promise.resolve([]),
      ]);
      // Bỏ kết quả đến muộn khi đã chuyển sang hồ sơ khác.
      if (id === this.studentId()) {
        this.cards.set(cards);
        this.transactions.set(transactions.items);
        this.invoices.set(invoices);
        this.access.set(access.items);
        this.notices.set(notices);
      }
    } catch (error) {
      this.toast.error(errorMessage(error));
    }
  }
}
