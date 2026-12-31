import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';

import { AdminApi } from '../../core/admin.api';
import { errorMessage } from '../../core/error-messages';
import { CardScan, ReaderPresent, SimulatorOutcome } from '../../core/models';
import { MoneyPipe } from '../../core/money.pipe';
import { ToastService } from '../../core/toast.service';
import { PageHeader } from '../../layout/page-header';
import { syncChipPhoto } from '../../shared/card/chip-photo';

const PIN_LENGTH = 6;

const DENIAL_LABELS: Record<string, string> = {
  CARD_BLACKLISTED: 'Thẻ đã bị báo mất (blacklist)',
  CARD_NOT_ACTIVE: 'Thẻ đang bị khóa hoặc đã hủy',
  CARD_EXPIRED: 'Hợp đồng ở đã hết hạn',
};

const WARNING_LABELS: Record<string, string> = {
  PROFILE_OUTDATED: 'Hồ sơ trên thẻ khác hồ sơ hiện tại của sinh viên',
  BALANCE_MISMATCH: 'Số dư trên thẻ lệch với máy chủ',
  NEEDS_RECONCILIATION: 'Thẻ đang cần đối soát',
};

/**
 * Quẹt thẻ: dùng ở cổng, quầy thu phí hay khi kiểm tra phòng. Đưa thẻ vào, người cầm thẻ nhập PIN, màn hình cho biết
 * chấp nhận hay từ chối, kèm ảnh và hồ sơ đọc từ chip để so với người đứng trước mặt.
 */
@Component({
  selector: 'app-card-scan-page',
  imports: [FormsModule, RouterLink, PageHeader, MoneyPipe],
  template: `
    <div class="page">
      <app-page-header title="Quẹt thẻ">
        <button type="button" (click)="load()">Tải lại</button>
      </app-page-header>
      <main class="view">
        <form class="card" (ngSubmit)="scan()">
          <h2>Đưa thẻ vào đầu đọc</h2>
          @if (reader()) {
            <p class="hint">{{ reader() }}</p>
          }
          @if (cards().length === 0) {
            <p class="hint">Chưa có thẻ nào trên đầu đọc. <a routerLink="/admin/cards/issue">Cấp thẻ mới</a>.</p>
          } @else {
            <label class="field">
              <span class="field-label">Thẻ trên đầu đọc</span>
              <select name="card" [ngModel]="cardId()" (ngModelChange)="select($event)">
                <option [ngValue]="null">-- Chọn thẻ --</option>
                @for (card of cards(); track card.cardId) {
                  <option [ngValue]="card.cardId">{{ card.cardId }}</option>
                }
              </select>
            </label>
            <label class="field">
              <span class="field-label">Người cầm thẻ nhập PIN</span>
              <input type="password" inputmode="numeric" [maxLength]="pinLength" name="pin" [(ngModel)]="pin" autocomplete="off" />
            </label>
            <div class="toolbar">
              <button type="submit" class="primary" [disabled]="busy() || !cardId() || !pinValid()">Quẹt thẻ</button>
            </div>
          }
        </form>
        @if (failure()) {
          <p class="verdict warn" role="alert">KHÔNG ĐỌC ĐƯỢC: {{ failure() }}</p>
        }
        @if (result(); as r) {
          <p class="verdict" [class.ok]="r.allowed" [class.warn]="!r.allowed" role="status">
            {{ r.allowed ? 'HỢP LỆ' : 'TỪ CHỐI: ' + denialText(r) }}
          </p>
          @if (r.appliedTopup > 0) {
            <p class="next-step" role="status">Đã ghi {{ r.appliedTopup | money }} tiền đang chờ (nạp online hoặc chuyển số dư) vào thẻ.</p>
          }
          @for (warning of r.warnings; track warning) {
            <p class="mock-banner" role="alert">{{ warningLabels[warning] ?? warning }}</p>
          }
          <div class="card">
            <h2>Người cầm thẻ (đọc từ chip)</h2>
            <div class="holder">
              @if (photoUrl(); as url) {
                <figure class="chip-photo"><img [src]="url" alt="Ảnh trên thẻ, so với người đứng trước mặt" /></figure>
              } @else {
                <p class="hint">Thẻ chưa có ảnh. Bổ sung ảnh ở hồ sơ sinh viên (nút In thẻ).</p>
              }
              <dl class="info-grid">
                <div><dt>Mã sinh viên</dt><dd>{{ r.chip.studentCode || '—' }}</dd></div>
                <div><dt>Họ và tên</dt><dd>{{ r.chip.fullName || '—' }}</dd></div>
                <div><dt>Ngày sinh</dt><dd>{{ cardDate(r.chip.dateOfBirth) }}</dd></div>
                <div><dt>Lớp</dt><dd>{{ r.chip.className || '—' }}</dd></div>
                <div><dt>Phòng</dt><dd>{{ r.chip.room || '—' }}</dd></div>
                <div><dt>Hết hạn hợp đồng</dt><dd>{{ cardDate(r.chip.contractEnd) }}</dd></div>
                <div><dt>Số dư trên thẻ</dt><dd>{{ r.chipBalance | money }}</dd></div>
                <div><dt>Khoản chưa trả</dt><dd>{{ r.unpaidCount }} khoản · {{ r.unpaidTotal | money }}</dd></div>
              </dl>
            </div>
            <div class="toolbar">
              @if (r.allowed) {
                <button type="button" class="primary" [disabled]="busy()" (click)="gate(1)">Cho vào</button>
                <button type="button" [disabled]="busy()" (click)="gate(2)">Cho ra</button>
                @if (r.unpaidCount > 0) {
                  <button type="button" [disabled]="busy()" (click)="payInvoice()">Thu 1 khoản bằng thẻ</button>
                }
              }
              @if (r.warnings.includes('PROFILE_OUTDATED')) {
                <button type="button" [disabled]="busy()" (click)="writeProfile()">Ghi lại hồ sơ lên thẻ</button>
              }
              <a class="button-link" [routerLink]="['/admin/cards', r.cardId]">Mở chi tiết thẻ / nạp tiền</a>
              <button type="button" (click)="select(null)">Quẹt thẻ khác</button>
            </div>
          </div>
        }
      </main>
    </div>
  `,
})
export class CardScanPage implements OnInit {
  private readonly api = inject(AdminApi);
  private readonly toast = inject(ToastService);

  protected readonly pinLength = PIN_LENGTH;
  protected readonly warningLabels = WARNING_LABELS;
  protected readonly cards = signal<{ cardId: string }[]>([]);
  protected readonly cardId = signal<string | null>(null);
  protected readonly result = signal<CardScan | null>(null);
  protected readonly failure = signal('');
  protected readonly reader = signal('');
  protected readonly photoUrl = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected pin = '';

  constructor() {
    inject(DestroyRef).onDestroy(() => this.showPhoto(null));
  }

  ngOnInit(): void {
    void this.load();
  }

  protected async load(): Promise<void> {
    try {
      const present = await this.api.get<ReaderPresent>('/api/reader');
      this.cards.set(present.cardIds.map((cardId) => ({ cardId })));
      this.reader.set(present.reader);
    } catch (error) {
      const off = error instanceof HttpErrorResponse && error.status === 404;
      this.toast.error(off ? 'Chế độ giả lập đang tắt nên chưa có đầu đọc' : errorMessage(error));
    }
  }

  /** Đổi thẻ thì xóa PIN và mọi thông tin của người trước. */
  protected select(cardId: string | null): void {
    this.cardId.set(cardId);
    this.pin = '';
    this.clearResult();
  }

  protected pinValid(): boolean {
    return new RegExp(`^[0-9]{${PIN_LENGTH}}$`).test(this.pin);
  }

  protected async scan(): Promise<void> {
    const id = this.cardId();
    if (!id || !this.pinValid()) {
      return;
    }
    this.busy.set(true);
    this.clearResult();
    try {
      const response = (await this.api.post(`/api/reader/cards/${id}/scan`, { pin: this.pin })) as {
        ok: boolean;
        message: string;
        scan: CardScan | null;
      };
      if (!response.ok || !response.scan) {
        this.failure.set(response.message);
        this.pin = '';
        return;
      }
      this.result.set(response.scan);
      await this.loadPhoto(response.scan);
    } catch (error) {
      this.toast.error(errorMessage(error));
    } finally {
      this.busy.set(false);
    }
  }

  protected gate(direction: 1 | 2): Promise<void> {
    return this.act('gate', { direction });
  }

  protected payInvoice(): Promise<void> {
    return this.act('pay-invoice', {});
  }

  protected writeProfile(): Promise<void> {
    return this.act('profile/write', {});
  }

  protected denialText(scan: CardScan): string {
    return scan.denials.map((code) => DENIAL_LABELS[code] ?? code).join(', ');
  }

  /** Ngày trên thẻ lưu dạng ddMMyyyy; hiện dd/MM/yyyy, trống thì gạch ngang. */
  protected cardDate(value: string): string {
    return /^\d{8}$/.test(value) ? `${value.slice(0, 2)}/${value.slice(2, 4)}/${value.slice(4)}` : value || '—';
  }

  /** Làm một việc với thẻ đang quẹt rồi đọc lại để số dư và cảnh báo là mới nhất. */
  private async act(path: string, body: unknown): Promise<void> {
    this.busy.set(true);
    try {
      const id = this.cardId() ?? '';
      const outcome = (await this.api.post(`/api/reader/cards/${id}/${path}`, body)) as SimulatorOutcome;
      if (!outcome.ok) {
        this.toast.error(outcome.code ? `${outcome.message} (${outcome.code})` : outcome.message);
        return;
      }
      this.toast.show(outcome.message);
      await this.scan();
    } catch (error) {
      this.toast.error(errorMessage(error));
    } finally {
      this.busy.set(false);
    }
  }

  /** Hiện ảnh trên chip; thẻ hợp lệ mà giữ ảnh cũ hoặc chưa có ảnh thì ghi ảnh hồ sơ mới nhất. */
  private async loadPhoto(scan: CardScan): Promise<void> {
    const onCard = await this.api.photo(`/api/reader/cards/${scan.cardId}/photo`).catch(() => null);
    this.showPhoto(onCard);
    if (!scan.allowed) {
      return;
    }
    try {
      const written = await syncChipPhoto(this.api, scan.cardId, scan.studentId, onCard);
      // Đã chuyển sang thẻ khác trong lúc ghi thì không hiện ảnh của thẻ trước.
      if (written && this.cardId() === scan.cardId) {
        this.showPhoto(written);
        this.toast.show('Đã ghi ảnh mới nhất của sinh viên xuống thẻ');
      }
    } catch {
      this.toast.error('Chưa ghi được ảnh mới xuống thẻ, sẽ thử lại ở lần quẹt sau');
    }
  }

  private clearResult(): void {
    this.result.set(null);
    this.failure.set('');
    this.showPhoto(null);
  }

  private showPhoto(photo: Blob | null): void {
    const old = this.photoUrl();
    if (old) {
      URL.revokeObjectURL(old);
    }
    this.photoUrl.set(photo ? URL.createObjectURL(photo) : null);
  }
}
