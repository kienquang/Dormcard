import { DatePipe } from '@angular/common';
import { Component, computed, effect, inject, input, signal } from '@angular/core';
import { ColDef } from 'ag-grid-community';

import { AdminApi } from '../../core/admin.api';
import { errorMessage } from '../../core/error-messages';
import { CARD_STATE_LABELS, DIRECTION_LABELS, METER_KIND_LABELS, SERVICE_LABELS } from '../../core/labels';
import { Card, Page, Student } from '../../core/models';
import { MoneyPipe } from '../../core/money.pipe';
import { ToastService } from '../../core/toast.service';
import { AppGrid } from '../../shared/grid/app-grid';
import { Row } from '../../shared/grid/grid-columns';
import { tableColumns } from '../../shared/grid/table-columns';
import { Icon } from '../../shared/ui/icon';
import { Modal } from '../../shared/ui/modal';
import { Invoice, invoiceFormula } from '../finance/invoice-formula';
import { ACCESS_COLUMNS, INVOICE_COLUMNS, TRANSACTION_COLUMNS } from '../list/columns';
import { monthAccess, unpaidTotal } from './overview-stats';
import { UnpaidNotice } from './unpaid-notice';
import { viDate, viPeriod } from '../../shared/format';

const RECENT = 5;
const TOPUP = 1;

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

const FULL: Record<ListKey, { title: string; columns: ColDef<Row>[] }> = {
  transactions: { title: 'Lịch sử giao dịch', columns: own(TRANSACTION_COLUMNS) },
  invoices: { title: 'Khoản thu', columns: own(INVOICE_COLUMNS) },
  access: { title: 'Lịch sử ra vào', columns: own(ACCESS_COLUMNS) },
};

/**
 * Hồ sơ một trang: bốn số liệu, cột trái là thông tin, tài khoản, thẻ; cột phải là các danh sách gần đây. own = true là
 * cổng sinh viên (API /api/me, máy chủ tự xác định sinh viên). Nội dung đánh dấu account chèn vào cột trái.
 */
@Component({
  selector: 'app-student-overview',
  imports: [DatePipe, MoneyPipe, Icon, Modal, AppGrid, UnpaidNotice],
  template: `
    @if (own() && unpaid() > 0) {
      <app-unpaid-notice [invoices]="invoices()" [card]="card()" />
    }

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

    <div class="overview">
      <div class="view">
        <section class="card">
          <h2>Thông tin cá nhân</h2>
          <dl class="info-list">
            <div><dt>Mã sinh viên</dt><dd>{{ student().studentCode }}</dd></div>
            <div><dt>Ngày sinh</dt><dd>{{ date(student().dateOfBirth) }}</dd></div>
            <div><dt>Lớp</dt><dd>{{ student().className || 'Chưa có' }}</dd></div>
            <div><dt>Tòa nhà</dt><dd>{{ student().buildingCode || 'Chưa xếp' }}</dd></div>
            <div><dt>Phòng</dt><dd>{{ student().roomCode || 'Chưa xếp' }}</dd></div>
            <div><dt>Hạn hợp đồng</dt><dd>{{ date(student().contractEnd) }}</dd></div>
          </dl>
        </section>
        <ng-content select="[account]" />
        <section class="card">
          <h2>Thẻ</h2>
          @if (card(); as card) {
            <dl class="info-list">
              <div><dt>Mã thẻ</dt><dd class="mono">{{ card.cardId }}</dd></div>
              <div><dt>Trạng thái</dt><dd>{{ stateLabels[card.state] }}</dd></div>
              <div><dt>Bị chặn</dt><dd>{{ card.blacklisted ? 'Có' : 'Không' }}</dd></div>
            </dl>
          } @else {
            <p class="hint">Chưa phát hành thẻ.</p>
          }
        </section>
      </div>

      <div class="view">
        <section class="card">
          <div class="section-head">
            <h2>Giao dịch gần đây</h2>
            @if (transactions().length > 0) {
              <button type="button" class="link" (click)="showAll('transactions')">Xem tất cả</button>
            }
          </div>
          @for (txn of transactions().slice(0, recent); track $index) {
            <div class="line">
              <span class="when">{{ txn.timestamp * 1000 | date: 'dd/MM HH:mm' }}</span>
              <span>{{ txn.type === topup ? 'Nạp tiền' : serviceLabels[txn.serviceCode] }}</span>
              <span class="value" [class.money-in]="txn.type === topup" [class.money-out]="txn.type !== topup">
                {{ txn.type === topup ? '+' : '−' }}{{ txn.amount | money }}
              </span>
            </div>
          } @empty {
            <p class="hint">Chưa có giao dịch.</p>
          }
        </section>

        <section class="card">
          <div class="section-head">
            <h2>Khoản thu</h2>
            @if (invoices().length > 0) {
              <button type="button" class="link" (click)="showAll('invoices')">Xem tất cả</button>
            }
          </div>
          @for (invoice of invoices().slice(0, recent); track $index) {
            <div class="line">
              <span class="when">{{ period(invoice.period) }}</span>
              <span>
                {{ kindLabels[invoice.kind] }} · {{ invoice.amount | money }}
                @if (formula(invoice); as text) {
                  <span class="hint block">{{ text }}</span>
                }
              </span>
              <span class="value chip" [class.ok]="invoice.paid" [class.warn]="!invoice.paid">
                {{ invoice.paid ? 'Đã thu' : 'Chưa thu' }}
              </span>
            </div>
          } @empty {
            <p class="hint">Chưa có khoản thu.</p>
          }
        </section>

        <section class="card">
          <div class="section-head">
            <h2>Ra vào gần đây</h2>
            @if (access().length > 0) {
              <button type="button" class="link" (click)="showAll('access')">Xem tất cả</button>
            }
          </div>
          @for (event of access().slice(0, recent); track $index) {
            <div class="line">
              <span class="when">{{ event.timestamp * 1000 | date: 'dd/MM HH:mm' }}</span>
              <span>{{ directionLabels[event.direction] }}</span>
              <span class="value chip" [class.ok]="event.result === 0" [class.warn]="event.result === 1">
                {{ event.result === 1 ? 'Vi phạm giới nghiêm' : 'Hợp lệ' }}
              </span>
            </div>
          } @empty {
            <p class="hint">Chưa có lượt ra vào.</p>
          }
        </section>
      </div>
    </div>

    @if (opened(); as key) {
      <app-modal [title]="full[key].title" [wide]="true" (closed)="close()">
        <app-grid [rowData]="rowsOf(key)" [columnDefs]="full[key].columns" [pagination]="false" />
        <button modal-footer type="button" (click)="close()"><app-icon name="close" />Đóng</button>
      </app-modal>
    }
  `,
})
export class StudentOverview {
  readonly student = input.required<Student>();
  readonly own = input(false);

  private readonly api = inject(AdminApi);
  private readonly toast = inject(ToastService);

  protected readonly recent = RECENT;
  protected readonly topup = TOPUP;
  protected readonly date = viDate;
  protected readonly period = viPeriod;
  protected readonly formula = invoiceFormula;
  protected readonly full = FULL;
  protected readonly stateLabels = CARD_STATE_LABELS;
  protected readonly serviceLabels = SERVICE_LABELS;
  protected readonly kindLabels = METER_KIND_LABELS;
  protected readonly directionLabels = DIRECTION_LABELS;

  private readonly cards = signal<Card[]>([]);
  protected readonly transactions = signal<TransactionRow[]>([]);
  protected readonly invoices = signal<Invoice[]>([]);
  protected readonly access = signal<AccessRow[]>([]);
  protected readonly opened = signal<ListKey | null>(null);

  /** Thẻ chưa bị hủy (mỗi sinh viên tối đa một). */
  protected readonly card = computed(() => this.cards().find((card) => card.state !== 3));
  protected readonly unpaid = computed(() => unpaidTotal(this.invoices()));
  protected readonly month = computed(() => monthAccess(this.access()));
  private readonly studentId = computed(() => this.student().id);

  constructor() {
    effect(() => void this.load(this.studentId()));
  }

  reload(): Promise<void> {
    return this.load(this.studentId());
  }

  protected showAll(key: ListKey): void {
    this.opened.set(key);
  }

  protected close(): void {
    this.opened.set(null);
  }

  protected rowsOf(key: ListKey): Row[] {
    const rows = { transactions: this.transactions(), invoices: this.invoices(), access: this.access() }[key];
    return rows as unknown as Row[];
  }

  private async load(id: number): Promise<void> {
    const base = this.own() ? '/api/me' : '/api';
    const filter = this.own() ? '' : `studentId=${id}`;
    try {
      const [cards, transactions, invoices, access] = await Promise.all([
        this.api.list<Card>(`${base}/cards?${filter}`.replace(/\?$/, '')),
        this.api.get<Page<TransactionRow>>(`${base}/transactions?size=100&${filter}`.replace(/&$/, '')),
        this.api.list<Invoice>(`${base}/invoices?${filter}`.replace(/\?$/, '')),
        this.api.get<Page<AccessRow>>(`${base}/access-logs?size=100&${filter}`.replace(/&$/, '')),
      ]);
      // Bỏ kết quả đến muộn khi đã chuyển sang hồ sơ khác.
      if (id === this.studentId()) {
        this.cards.set(cards);
        this.transactions.set(transactions.items);
        this.invoices.set(invoices);
        this.access.set(access.items);
      }
    } catch (error) {
      this.toast.error(errorMessage(error));
    }
  }
}
