import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';

import { AdminApi } from '../../core/admin.api';
import { errorMessage } from '../../core/error-messages';
import { SERVICE_LABELS } from '../../core/labels';
import { SimulatorOutcome, SimulatorState } from '../../core/models';
import { MoneyPipe } from '../../core/money.pipe';
import { ToastService } from '../../core/toast.service';
import { PageHeader } from '../../layout/page-header';

interface LogLine {
  ok: boolean;
  text: string;
}

/**
 * Bàn thử thẻ ảo: đóng vai thế giới vật lý quanh chiếc thẻ (quầy thu phí, cổng, kẻ gian). Cấp thẻ, nạp tiền, đổi PIN
 * là nghiệp vụ nên nằm ở màn Thẻ.
 */
@Component({
  selector: 'app-simulator-page',
  imports: [FormsModule, RouterLink, PageHeader, MoneyPipe],
  template: `
    <div class="page">
      <app-page-header title="Bàn thử thẻ ảo">
        <button type="button" (click)="load()">Tải lại</button>
      </app-page-header>
      <main class="view">
        <p class="mock-banner" role="status">
          Công cụ dành cho phát triển: thẻ giả bằng phần mềm. Dùng bàn này để thử việc thanh toán, qua cổng và gian lận;
          cấp thẻ, nạp tiền, đổi PIN làm ở màn Thẻ. Mọi thao tác ghi dữ liệu thật vào database.
        </p>
        @if (disabled()) {
          <div class="card">
            <h2>Chế độ giả lập đang tắt</h2>
            <p>Thêm vào <code>application-local.yml</code>, dưới <code>ktx:</code>, rồi chạy lại backend:</p>
            <pre>  simulator:
    enabled: true</pre>
          </div>
        } @else if (cards().length === 0) {
          <div class="card">
            <h2>Chưa có thẻ nào trên bàn thử</h2>
            <p>Hãy cấp một thẻ cho sinh viên, nạp tiền rồi quay lại đây để thử thanh toán.</p>
            <a class="button-link" routerLink="/admin/cards/issue">Cấp thẻ mới</a>
          </div>
        } @else if (state(); as s) {
          @if (cards().length > 1) {
            <div class="card">
              <label class="field">
                <span class="field-label">Thẻ giả lập đang thao tác</span>
                <select name="card" [ngModel]="selectedId()" (ngModelChange)="selectedId.set($event)">
                  @for (item of cards(); track item.cardId) {
                    <option [ngValue]="item.cardId">{{ item.cardId }} · {{ item.studentCode }} {{ item.fullName }}</option>
                  }
                </select>
              </label>
            </div>
          }
          <div class="card">
            <h2>
              Thẻ {{ s.cardId }} · {{ s.studentCode }} {{ s.fullName }}
              <a class="button-link" [routerLink]="['/admin/cards', s.cardId]">Mở chi tiết thẻ</a>
            </h2>
            <dl class="info-grid">
              <div><dt>Số dư trên thẻ</dt><dd>{{ s.cardBalance | money }}</dd></div>
              <div><dt>Số dư máy chủ</dt><dd>{{ s.serverBalance | money }}</dd></div>
              <div><dt>Counter trên thẻ</dt><dd>{{ s.cardCounter }}</dd></div>
              <div><dt>Counter máy chủ</dt><dd>{{ s.serverCounter }}</dd></div>
              <div><dt>Blacklist</dt><dd>{{ s.blacklisted ? 'Đang bị chặn' : 'Không' }}</dd></div>
              <div><dt>Cần đối soát</dt><dd>{{ s.needsReconciliation ? 'Có' : 'Không' }}</dd></div>
              <div><dt>Biên nhận chưa gửi</dt><dd>{{ s.heldReceipts }}</dd></div>
              <div>
                <dt>PIN trên thẻ</dt>
                <dd>{{ s.pinTries === 0 ? 'ĐÃ KHÓA (mở bằng PUK)' : 'Còn ' + s.pinTries + ' lần nhập sai' }}</dd>
              </div>
            </dl>
          </div>
          <div class="grid two">
            <div class="card">
              <h2>Thanh toán tại quầy</h2>
              <label class="field">
                <span class="field-label">Số tiền (đồng)</span>
                <input type="number" min="1" name="amount" [(ngModel)]="amount" />
              </label>
              <label class="field">
                <span class="field-label">Dịch vụ</span>
                <select name="service" [(ngModel)]="serviceCode">
                  @for (code of services; track code) {
                    <option [ngValue]="code">{{ serviceLabels[code] }}</option>
                  }
                </select>
              </label>
              <div class="toolbar">
                <button type="button" class="primary" [disabled]="busy()" (click)="act('PAY')">Thanh toán</button>
                <button type="button" [disabled]="busy()" (click)="act('PAY_INVOICE')">Trả khoản thu</button>
              </div>
            </div>
            <div class="card">
              <h2>Cổng ra vào</h2>
              <label class="field check">
                <input type="checkbox" name="violation" [(ngModel)]="violation" />
                <span>Đang trong giờ giới nghiêm</span>
              </label>
              <div class="toolbar">
                <button type="button" class="primary" [disabled]="busy()" (click)="act('GATE_IN')">Vào</button>
                <button type="button" [disabled]="busy()" (click)="act('GATE_OUT')">Ra</button>
              </div>
              <h2>Báo mất thẻ</h2>
              <div class="toolbar">
                <button type="button" [disabled]="busy()" (click)="act('BLOCK')">Đưa vào blacklist</button>
                <button type="button" [disabled]="busy()" (click)="act('UNBLOCK')">Gỡ blacklist</button>
              </div>
            </div>
          </div>
          <div class="card">
            <h2>Tình huống gian lận và sự cố</h2>
            <p class="hint">Ba nút đầu phải bị máy chủ từ chối; xem cảnh báo ở màn Cảnh báo.</p>
            <div class="toolbar">
              <button type="button" [disabled]="busy()" (click)="act('REPLAY')">Gửi lại biên nhận cũ</button>
              <button type="button" [disabled]="busy()" (click)="act('TAMPER')">Sửa số tiền biên nhận</button>
              <button type="button" [disabled]="busy() || s.heldReceipts === 0" (click)="act('SKIP_AHEAD')">
                Gửi nhảy cóc
              </button>
              <button type="button" [disabled]="busy()" (click)="act('WRONG_PIN')">Nhập sai PIN</button>
              <button type="button" [disabled]="busy()" (click)="act('HOLD')">Trừ tiền nhưng giữ biên nhận</button>
              <button type="button" [disabled]="busy() || s.heldReceipts === 0" (click)="act('SEND_HELD')">
                Gửi biên nhận đang giữ
              </button>
            </div>
          </div>
        }
        @if (log().length > 0) {
          <div class="card">
            <h2>Kết quả (mới nhất trên cùng)</h2>
            <ul class="sim-log" role="log">
              @for (line of log(); track $index) {
                <li [class.rejected]="!line.ok">{{ line.ok ? 'Thành công' : 'Bị từ chối' }}: {{ line.text }}</li>
              }
            </ul>
          </div>
        }
      </main>
    </div>
  `,
})
export class SimulatorPage implements OnInit {
  private readonly api = inject(AdminApi);
  private readonly toast = inject(ToastService);

  protected readonly services = [1, 2, 3, 4, 5];
  protected readonly serviceLabels = SERVICE_LABELS;
  protected readonly cards = signal<SimulatorState[]>([]);
  protected readonly selectedId = signal<string | null>(null);
  protected readonly state = computed(
    () => this.cards().find((card) => card.cardId === this.selectedId()) ?? null,
  );
  protected readonly disabled = signal(false);
  protected readonly busy = signal(false);
  protected readonly log = signal<LogLine[]>([]);
  protected amount = 10_000;
  protected serviceCode = 3;
  protected violation = false;

  ngOnInit(): void {
    void this.load();
  }

  protected async load(): Promise<void> {
    try {
      this.cards.set((await this.api.get<{ cards: SimulatorState[] }>('/api/simulator')).cards);
      if (!this.state()) {
        this.selectedId.set(this.cards()[0]?.cardId ?? null);
      }
      this.disabled.set(false);
    } catch (error) {
      if (error instanceof HttpErrorResponse && error.status === 404) {
        this.disabled.set(true);
      } else {
        this.toast.error(errorMessage(error));
      }
    }
  }

  protected async act(action: string): Promise<void> {
    this.busy.set(true);
    try {
      const outcome = (await this.api.post('/api/simulator/actions', {
        action,
        cardId: this.selectedId(),
        amount: this.amount,
        serviceCode: this.serviceCode,
        violation: this.violation,
      })) as SimulatorOutcome;
      this.applyState(outcome.state);
      const text = outcome.code ? `${outcome.message} (${outcome.code})` : outcome.message;
      this.log.update((lines) => [{ ok: outcome.ok, text }, ...lines]);
    } catch (error) {
      this.toast.error(errorMessage(error));
    } finally {
      this.busy.set(false);
    }
  }

  /** Cập nhật thẻ vừa thao tác trong danh sách. */
  private applyState(state: SimulatorState | null): void {
    if (!state) {
      return;
    }
    this.cards.update((list) => list.map((card) => (card.cardId === state.cardId ? state : card)));
  }
}
