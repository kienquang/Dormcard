import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';

import { AdminApi } from '../../core/admin.api';
import { errorMessage } from '../../core/error-messages';
import { CARD_STATE_LABELS } from '../../core/labels';
import { Card, CardProfile, Page, SimulatorOutcome, SimulatorState } from '../../core/models';
import { MoneyPipe } from '../../core/money.pipe';
import { ORDER_STATUS_LABELS, TopupOrder } from '../../core/self-service';
import { ToastService } from '../../core/toast.service';
import { PageHeader } from '../../layout/page-header';
import { toChipPhoto } from '../../shared/card/photo';
import { AppGrid } from '../../shared/grid/app-grid';
import { Row } from '../../shared/grid/grid-columns';
import { TRANSACTION_COLUMNS } from '../list/columns';

const ACTIVE = 1;
const LOCKED = 2;
const TERMINATED = 3;
const MAX_TRANSACTIONS = 100;
const DEFAULT_TOPUP = 100_000;
const PIN_LENGTH = 6;

type Tab = 'overview' | 'transactions' | 'security' | 'profile';

/**
 * Trung tâm của một thẻ: tình trạng, nạp tiền, giao dịch, PIN và hồ sơ lưu trên thẻ đều ở một chỗ.
 * Thao tác với chip đi qua API đầu đọc (/api/reader), nên khi đổi sang đầu đọc thật màn hình không phải sửa.
 */
@Component({
  selector: 'app-card-detail-page',
  imports: [FormsModule, RouterLink, PageHeader, MoneyPipe, AppGrid],
  template: `
    <div class="page">
      <app-page-header title="Chi tiết thẻ">
        <a class="button-link" routerLink="/admin/cards">Quay lại danh sách thẻ</a>
        <button type="button" (click)="load()">Tải lại</button>
      </app-page-header>
      <main class="view">
        @if (card(); as c) {
          <div class="card">
            <h2>Thẻ {{ c.cardId }}</h2>
            <dl class="info-grid">
              <div>
                <dt>Sinh viên</dt>
                <dd><a [routerLink]="['/admin/students', c.studentId]">{{ c.studentCode }} - {{ c.fullName }}</a></dd>
              </div>
              <div><dt>Trạng thái</dt><dd>{{ stateLabels[c.state] }}{{ c.blacklisted ? ' · đang bị chặn' : '' }}</dd></div>
              <div><dt>Số dư</dt><dd>{{ c.balance | money }}</dd></div>
              <div><dt>Counter</dt><dd>{{ c.lastCounter }}</dd></div>
              <div><dt>Cần đối soát</dt><dd>{{ c.needsReconciliation ? 'Có' : 'Không' }}</dd></div>
              <div><dt>PIN trên thẻ</dt><dd>{{ pinText() }}</dd></div>
            </dl>
          </div>
          @if (nextStep(); as hint) {
            <p class="next-step" role="status">{{ hint }}</p>
          }
          <div class="tabs" role="tablist">
            @for (item of tabs; track item.key) {
              <button type="button" role="tab" [class.active]="tab() === item.key" (click)="tab.set(item.key)">
                {{ item.label }}
              </button>
            }
          </div>
          @switch (tab()) {
            @case ('overview') {
              <div class="card" [hidden]="c.state === terminated">
                <h2>Nạp tiền</h2>
                @if (!onReader()) {
                  <p class="hint">
                    Thẻ chưa có trên đầu đọc nên chưa nạp được. Hãy hủy thẻ này rồi cấp thẻ mới cho sinh viên.
                  </p>
                } @else if (c.state !== active) {
                  <p class="hint">Thẻ phải đang hoạt động mới nạp được tiền.</p>
                } @else {
                  <label class="field">
                    <span class="field-label">Số tiền nạp (đồng)</span>
                    <input type="number" min="1" max="50000000" name="topup" [(ngModel)]="topupAmount" />
                  </label>
                  <div class="toolbar">
                    @for (quick of quickAmounts; track quick) {
                      <button type="button" (click)="topupAmount = quick">{{ quick | money }}</button>
                    }
                    <button type="button" class="primary" [disabled]="busy() || topupAmount < 1" (click)="topup()">
                      Nạp tiền
                    </button>
                  </div>
                }
              </div>
              @if (c.state === terminated && c.balance > 0) {
                <div class="card">
                  <h2>Chuyển số dư sang thẻ mới</h2>
                  @if (transfer(); as t) {
                    <p>Đã chuyển {{ t.amount | money }}: {{ orderLabels[t.status] }}.</p>
                  } @else {
                    <p class="hint">
                      Chuyển {{ c.balance | money }} máy chủ đang ghi nhận cho sinh viên này. Tiền vào thẻ mới ở lần quẹt
                      thẻ. Giao dịch mà quầy chưa gửi về sẽ không được trừ.
                    </p>
                    <div class="toolbar">
                      <button type="button" class="primary" [disabled]="busy()" (click)="transferBalance(c)">
                        Chuyển {{ c.balance | money }}
                      </button>
                      <a class="button-link" routerLink="/admin/cards/issue" [queryParams]="{ studentId: c.studentId }">
                        Cấp thẻ mới
                      </a>
                    </div>
                  }
                </div>
              }
              <div class="card">
                <h2>Quản lý thẻ</h2>
                <label class="field">
                  <span class="field-label">Lý do (bắt buộc khi đưa vào blacklist)</span>
                  <input type="text" name="reason" maxlength="200" [(ngModel)]="reason" />
                </label>
                <div class="toolbar">
                  @if (c.state === active) {
                    <button type="button" [disabled]="busy()" (click)="setState(locked)">Khóa thẻ</button>
                  }
                  @if (c.state === locked) {
                    <button type="button" [disabled]="busy()" (click)="setState(active)">Mở khóa thẻ</button>
                  }
                  @if (!c.blacklisted && c.state !== terminated) {
                    <button type="button" class="danger" [disabled]="busy() || !reason.trim()" (click)="block()">
                      Báo mất (blacklist)
                    </button>
                  }
                  @if (c.state !== terminated) {
                    <button type="button" class="danger" [disabled]="busy()" (click)="terminate()">Hủy thẻ</button>
                  }
                </div>
                <p class="hint">Hủy thẻ xong, sinh viên có thể được cấp thẻ mới ở màn Cấp thẻ.</p>
              </div>
            }
            @case ('transactions') {
              <div class="card">
                <h2>Giao dịch của thẻ</h2>
                @if (transactions().length === 0) {
                  <p class="hint">Thẻ này chưa có giao dịch nào.</p>
                } @else {
                  <app-grid [rowData]="transactions()" [columnDefs]="transactionColumns" [pagination]="false" />
                }
              </div>
            }
            @case ('security') {
              <div class="card">
                <h2>PIN</h2>
                @if (!onReader()) {
                  <p class="hint">Thẻ chưa có trên đầu đọc nên chưa xem được tình trạng PIN.</p>
                } @else {
                  <p class="hint">{{ pinText() }}. Thẻ khóa PIN sau 3 lần nhập sai và chỉ mở được bằng PUK.</p>
                  <label class="field">
                    <span class="field-label">PIN mới ({{ pinLength }} chữ số)</span>
                    <input type="text" inputmode="numeric" [maxLength]="pinLength" name="newPin" [(ngModel)]="newPin" />
                  </label>
                  <div class="toolbar">
                    <button type="button" class="primary" [disabled]="busy() || !pinValid()" (click)="changePin()">
                      Đổi PIN
                    </button>
                    <button type="button" [disabled]="busy() || !pinValid()" (click)="unlock()">
                      Mở khóa bằng PUK và đặt PIN mới
                    </button>
                  </div>
                }
              </div>
            }
            @case ('profile') {
              <div class="card">
                <h2>Hồ sơ lưu trên thẻ</h2>
                @if (!onReader()) {
                  <p class="hint">Thẻ chưa có trên đầu đọc nên chưa đọc hoặc ghi được hồ sơ.</p>
                } @else {
                  <div class="toolbar">
                    <button type="button" class="primary" [disabled]="busy()" (click)="readProfile()">
                      Đọc hồ sơ từ thẻ
                    </button>
                    <button type="button" [disabled]="busy()" (click)="writeProfile()">
                      Ghi lại hồ sơ sinh viên lên thẻ
                    </button>
                  </div>
                  @if (profile(); as p) {
                    <dl class="info-grid">
                      <div><dt>Mã sinh viên</dt><dd>{{ p.studentCode || '—' }}</dd></div>
                      <div><dt>Họ và tên</dt><dd>{{ p.fullName || '—' }}</dd></div>
                      <div><dt>Ngày sinh</dt><dd>{{ cardDate(p.dateOfBirth) }}</dd></div>
                      <div><dt>Lớp</dt><dd>{{ p.className || '—' }}</dd></div>
                      <div><dt>Phòng</dt><dd>{{ p.room || '—' }}</dd></div>
                      <div><dt>Hết hạn hợp đồng</dt><dd>{{ cardDate(p.contractEnd) }}</dd></div>
                    </dl>
                  }
                }
              </div>
              @if (onReader()) {
                <div class="card">
                  <h2>Ảnh lưu trên thẻ</h2>
                  <p class="hint">
                    Ảnh sinh viên được tự thu nhỏ xuống dưới 4 KB trước khi ghi. Sinh viên chưa có ảnh thì tải lên ở
                    <a [routerLink]="['/admin/students', c.studentId]">hồ sơ sinh viên</a> (nút In thẻ).
                  </p>
                  <div class="toolbar">
                    <button type="button" class="primary" [disabled]="busy()" (click)="writePhoto(c)">
                      Ghi ảnh sinh viên lên thẻ
                    </button>
                    <button type="button" [disabled]="busy()" (click)="readPhoto(c)">Đọc ảnh từ thẻ</button>
                  </div>
                  @if (photoUrl(); as url) {
                    <figure class="chip-photo">
                      <img [src]="url" alt="Ảnh đọc từ thẻ" />
                      <figcaption class="hint">Đọc từ thẻ: {{ photoBytes() }} byte</figcaption>
                    </figure>
                  }
                </div>
              }
            }
          }
        } @else if (notFound()) {
          <div class="card">
            <h2>Không tìm thấy thẻ</h2>
            <p><a routerLink="/admin/cards">Quay lại danh sách thẻ</a></p>
          </div>
        }
      </main>
    </div>
  `,
})
export class CardDetailPage implements OnInit {
  private readonly api = inject(AdminApi);
  private readonly toast = inject(ToastService);
  private readonly route = inject(ActivatedRoute);

  protected readonly active = ACTIVE;
  protected readonly locked = LOCKED;
  protected readonly terminated = TERMINATED;
  protected readonly pinLength = PIN_LENGTH;
  protected readonly stateLabels = CARD_STATE_LABELS;
  protected readonly transactionColumns = TRANSACTION_COLUMNS;
  protected readonly quickAmounts = [50_000, 100_000, 200_000, 500_000];
  protected readonly tabs: { key: Tab; label: string }[] = [
    { key: 'overview', label: 'Tổng quan và nạp tiền' },
    { key: 'transactions', label: 'Giao dịch' },
    { key: 'security', label: 'Bảo mật (PIN)' },
    { key: 'profile', label: 'Hồ sơ trên thẻ' },
  ];

  protected readonly card = signal<Card | null>(null);
  protected readonly reader = signal<SimulatorState | null>(null);
  protected readonly transactions = signal<Row[]>([]);
  protected readonly profile = signal<CardProfile | null>(null);
  protected readonly transfer = signal<TopupOrder | null>(null);
  protected readonly orderLabels = ORDER_STATUS_LABELS;
  protected readonly photoUrl = signal<string | null>(null);
  protected readonly photoBytes = signal(0);
  protected readonly notFound = signal(false);
  protected readonly busy = signal(false);
  protected readonly tab = signal<Tab>('overview');
  protected readonly onReader = computed(() => this.reader() !== null);
  protected readonly pinText = computed(() => {
    const state = this.reader();
    if (!state) {
      return 'Chưa đọc được';
    }
    return state.pinTries === 0 ? 'ĐÃ KHÓA (cần mở bằng PUK)' : `Bình thường, còn ${state.pinTries} lần nhập sai`;
  });
  /** Gợi ý bước tiếp theo để người mới biết làm gì với thẻ này. */
  protected readonly nextStep = computed(() => {
    const card = this.card();
    if (!card || card.state === TERMINATED) {
      return null;
    }
    if (this.reader()?.pinTries === 0) {
      return 'PIN của thẻ đang bị khóa: vào tab "Bảo mật (PIN)" để mở khóa bằng PUK.';
    }
    if (card.state === LOCKED) {
      return 'Thẻ đang bị khóa: bấm "Mở khóa thẻ" ở tab "Tổng quan và nạp tiền" để dùng lại.';
    }
    if (card.balance === 0 && card.lastCounter === 0) {
      return 'Thẻ mới chưa có tiền: nạp tiền ở tab "Tổng quan và nạp tiền", rồi thử thanh toán ở màn Bàn thử thẻ ảo.';
    }
    return null;
  });
  protected topupAmount = DEFAULT_TOPUP;
  protected newPin = '';
  protected reason = '';

  constructor() {
    inject(DestroyRef).onDestroy(() => this.showPhoto(null));
  }

  ngOnInit(): void {
    this.route.paramMap.subscribe(() => {
      // Hồ sơ và ảnh đọc từ thẻ trước không được hiện ở thẻ khác.
      this.profile.set(null);
      this.showPhoto(null);
      void this.load();
    });
  }

  protected async load(): Promise<void> {
    const id = this.route.snapshot.paramMap.get('id') ?? '';
    try {
      this.card.set(await this.api.get<Card>(`/api/cards/${encodeURIComponent(id)}`));
      this.notFound.set(false);
    } catch (error) {
      this.card.set(null);
      this.notFound.set(error instanceof HttpErrorResponse && error.status === 404);
      this.toast.error(errorMessage(error));
      return;
    }
    await Promise.all([this.loadReader(id), this.loadTransactions(id), this.loadTransfer(id)]);
  }

  /** 404 nghĩa là thẻ không có trên đầu đọc (hoặc chế độ giả lập tắt). */
  private async loadReader(id: string): Promise<void> {
    try {
      this.reader.set(await this.api.get<SimulatorState>(`/api/reader/cards/${encodeURIComponent(id)}`));
    } catch {
      this.reader.set(null);
    }
  }

  private async loadTransactions(id: string): Promise<void> {
    try {
      const page = await this.api.get<Page<Row>>(
        `/api/transactions?cardId=${encodeURIComponent(id)}&size=${MAX_TRANSACTIONS}`,
      );
      this.transactions.set(page.items);
    } catch (error) {
      this.toast.error(errorMessage(error));
    }
  }

  private async loadTransfer(id: string): Promise<void> {
    if (this.card()?.state !== TERMINATED) {
      this.transfer.set(null);
      return;
    }
    try {
      const orders = await this.api.list<TopupOrder>('/api/topup-orders');
      this.transfer.set(orders.find((order) => order.sourceCard === id) ?? null);
    } catch (error) {
      this.toast.error(errorMessage(error));
    }
  }

  protected transferBalance(card: Card): void {
    if (confirm(`Chuyển ${card.balance.toLocaleString('vi-VN')} đ sang thẻ mới? Không hoàn tác được.`)) {
      void this.run(
        () => this.api.post(`/api/cards/${card.cardId}/balance-transfer`, {}),
        'Đã tạo lệnh chuyển, quẹt thẻ mới để nhận tiền',
      );
    }
  }

  protected pinValid(): boolean {
    return new RegExp(`^[0-9]{${PIN_LENGTH}}$`).test(this.newPin);
  }

  protected async topup(): Promise<void> {
    await this.readerCall('topup', { amount: this.topupAmount }, `Đã nạp ${this.topupAmount.toLocaleString('vi-VN')} đ`);
  }

  protected async changePin(): Promise<void> {
    if (await this.readerCall('pin', { newPin: this.newPin }, 'Đã đổi PIN thẻ')) {
      this.newPin = '';
    }
  }

  protected async unlock(): Promise<void> {
    if (await this.readerCall('unlock', { newPin: this.newPin }, 'Đã mở khóa và đặt PIN mới')) {
      this.newPin = '';
    }
  }

  protected async writeProfile(): Promise<void> {
    await this.readerCall('profile/write', {}, 'Đã ghi hồ sơ sinh viên lên thẻ');
  }

  protected async readProfile(): Promise<void> {
    await this.readerCall('profile/read', {}, 'Đã đọc hồ sơ từ thẻ');
  }

  protected async writePhoto(card: Card): Promise<void> {
    this.busy.set(true);
    let chipPhoto: Blob;
    try {
      chipPhoto = await toChipPhoto(await this.api.photo(`/api/students/${card.studentId}/photo`));
    } catch (error) {
      const missing = error instanceof HttpErrorResponse && error.status === 404;
      this.toast.error(missing ? 'Sinh viên chưa có ảnh, hãy tải ảnh lên ở hồ sơ sinh viên' : errorMessage(error));
      this.busy.set(false);
      return;
    }
    if (await this.readerCall('photo', chipPhoto, `Đã ghi ảnh lên thẻ (${chipPhoto.size} byte)`)) {
      await this.readPhoto(card);
    }
  }

  protected async readPhoto(card: Card): Promise<void> {
    this.busy.set(true);
    try {
      this.showPhoto(await this.api.photo(`/api/reader/cards/${card.cardId}/photo`));
    } catch (error) {
      this.showPhoto(null);
      const missing = error instanceof HttpErrorResponse && error.status === 404;
      this.toast.error(missing ? 'Thẻ chưa có ảnh' : 'Không đọc được ảnh từ thẻ (kiểm tra PIN có bị khóa không)');
    } finally {
      this.busy.set(false);
    }
  }

  private showPhoto(photo: Blob | null): void {
    const old = this.photoUrl();
    if (old) {
      URL.revokeObjectURL(old);
    }
    this.photoBytes.set(photo?.size ?? 0);
    this.photoUrl.set(photo ? URL.createObjectURL(photo) : null);
  }

  /** Gửi một lệnh tới đầu đọc; trả về true khi thẻ và máy chủ đều chấp nhận. */
  private async readerCall(path: string, body: unknown, success: string): Promise<boolean> {
    const card = this.card();
    if (!card) {
      return false;
    }
    this.busy.set(true);
    try {
      const outcome = (await this.api.post(`/api/reader/cards/${card.cardId}/${path}`, body)) as SimulatorOutcome;
      if (!outcome.ok) {
        this.toast.error(outcome.code ? `${outcome.message} (${outcome.code})` : outcome.message);
        if (outcome.state) {
          this.reader.set(outcome.state);
        }
        return false;
      }
      this.toast.show(success);
      if (outcome.profile) {
        this.profile.set(outcome.profile);
      }
      await this.load();
      return true;
    } catch (error) {
      this.toast.error(errorMessage(error));
      return false;
    } finally {
      this.busy.set(false);
    }
  }

  protected setState(state: number): void {
    const card = this.card();
    if (card) {
      void this.run(() => this.api.put(`/api/cards/${card.cardId}/state`, { state, reason: this.reason }), 'Đã cập nhật thẻ');
    }
  }

  protected block(): void {
    const card = this.card();
    if (card) {
      void this.run(
        () => this.api.post('/api/blacklist', { cardId: card.cardId, reason: this.reason }),
        'Đã đưa thẻ vào blacklist',
      );
    }
  }

  protected terminate(): void {
    const card = this.card();
    if (!card || !confirm(`Hủy thẻ ${card.cardId}? Không khôi phục được.`)) {
      return;
    }
    const request = this.onReader()
      ? () => this.api.post(`/api/reader/cards/${card.cardId}/terminate`, {})
      : () => this.api.put(`/api/cards/${card.cardId}/state`, { state: TERMINATED, reason: this.reason });
    void this.run(request, 'Đã hủy thẻ');
  }

  private async run(action: () => Promise<unknown>, success: string): Promise<void> {
    this.busy.set(true);
    try {
      const result = (await action()) as Partial<SimulatorOutcome> | null;
      if (result?.ok === false) {
        this.toast.error(result.code ? `${result.message} (${result.code})` : String(result.message));
        return;
      }
      this.toast.show(success);
      await this.load();
    } catch (error) {
      this.toast.error(errorMessage(error));
    } finally {
      this.busy.set(false);
    }
  }

  /** Ngày trên thẻ lưu dạng ddMMyyyy (tối đa 8 byte); hiện dd/MM/yyyy, trống thì gạch ngang. */
  protected cardDate(value: string): string {
    return /^\d{8}$/.test(value) ? `${value.slice(0, 2)}/${value.slice(2, 4)}/${value.slice(4)}` : value || '—';
  }
}
