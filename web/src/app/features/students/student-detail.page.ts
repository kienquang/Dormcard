import { Component, computed, effect, inject, input, signal, viewChild } from '@angular/core';
import { RouterLink } from '@angular/router';

import { AdminApi } from '../../core/admin.api';
import { AuthService } from '../../core/auth.service';
import { errorMessage } from '../../core/error-messages';
import { Card, Page, Student, UserSummary } from '../../core/models';
import { ToastService } from '../../core/toast.service';
import { PageHeader } from '../../layout/page-header';
import { Icon } from '../../shared/ui/icon';
import { Modal } from '../../shared/ui/modal';
import { AccountActions } from '../users/account-actions';
import { IssuedPassword, TempPassword } from '../users/temp-password';
import { CardPrint } from './card-print';
import { initialsOf, isExpired, viDate } from './profile';
import {
  CARD_STATUS_LABELS,
  PRESENCE_LABELS,
  Presence,
  cardStatusOf,
  cardStatusTone,
  pickCard,
  presenceOf,
} from './student-cards';
import { ResidencyModal } from './residency-modal';
import { StudentForm } from './student-form';
import { StudentOverview } from './student-overview';

const CARD_TERMINATED = 3;

@Component({
  selector: 'app-student-detail-page',
  imports: [RouterLink, PageHeader, Icon, Modal, CardPrint, StudentForm, StudentOverview, ResidencyModal, AccountActions, TempPassword],
  template: `
    <div class="page">
      <app-page-header title="Hồ sơ sinh viên">
        <a class="button-link" routerLink="/admin/students">Quay lại danh sách</a>
        @if (student()) {
          <button type="button" (click)="reload()"><app-icon name="reload" />Tải lại</button>
          <button type="button" (click)="residency.set(true)">Nội trú</button>
          <button type="button" (click)="printing.set(true)">In thẻ</button>
          @if (isAdmin) {
            @if (cardId(); as id) {
              <a class="button-link" [routerLink]="['/admin/cards', id]">Thẻ KTX</a>
            } @else {
              <a class="button-link" routerLink="/admin/cards/issue" [queryParams]="{ studentId: student()?.id }">
                Cấp thẻ KTX
              </a>
            }
          }
          <button type="button" class="primary" (click)="editing.set(true)"><app-icon name="edit" />Sửa hồ sơ</button>
        }
      </app-page-header>
      <main class="view">
        @if (error()) {
          <p class="error-text" role="alert">{{ error() }}</p>
        }
        @if (student(); as s) {
          <div class="card profile-header">
            <div class="avatar avatar-empty" aria-hidden="true">{{ initials() }}</div>
            <div class="profile-heading">
              <h2>{{ s.fullName }}</h2>
              <p class="hint">
                Mã sinh viên: <b>{{ s.studentCode }}</b> · Lớp: <b>{{ s.className || 'Chưa có' }}</b> · Phòng:
                <b>{{ room() }}</b>
              </p>
              <div class="tags">
                <span class="chip" [class.ok]="!expired()" [class.warn]="expired()">
                  {{ expired() ? 'Hết hạn hợp đồng' : 'Đang hợp đồng' }}
                </span>
                <span class="chip" [class.ok]="account() && !account()?.disabled" [class.warn]="account()?.disabled">
                  {{ accountStatus() }}
                </span>
                <span class="chip" [class.ok]="cardTone() === 'ok'" [class.warn]="cardTone() === 'warn'">
                  Thẻ: {{ cardLabel() }}
                </span>
                @if (card()) {
                  <span class="chip" [class.ok]="presence() === 'inside'">{{ presenceLabel() }}</span>
                }
              </div>
            </div>
            <div class="profile-aside">
              <span class="hint">Hạn hợp đồng</span>
              <strong>{{ date(s.contractEnd) }}</strong>
            </div>
          </div>

          <app-student-overview [student]="s" [withAccount]="isAdmin">
            <div account>
              @if (issued(); as issued) {
                <app-temp-password [issued]="issued" (closed)="clearIssued()" />
              }
              @if (account(); as account) {
                <dl class="info-list">
                  <div><dt>Tên đăng nhập</dt><dd>{{ account.username }}</dd></div>
                  <div><dt>Trạng thái</dt><dd>{{ accountStatus() }}</dd></div>
                </dl>
                <app-account-actions [account]="account" (changed)="reloadAccount()" />
              } @else {
                <p class="hint">Chưa có tài khoản. Tên đăng nhập sẽ là <b>{{ s.studentCode.toLowerCase() }}</b>.</p>
                <div class="toolbar">
                  <button type="button" class="primary" [disabled]="busy()" (click)="createAccount()">
                    Cấp tài khoản
                  </button>
                </div>
              }
            </div>
          </app-student-overview>
        }
      </main>
    </div>
    @if (editing() && student(); as s) {
      <app-student-form [student]="s" (saved)="onSaved($event)" (cancelled)="editing.set(false)" />
    }
    @if (residency() && student(); as s) {
      <app-residency-modal [student]="s" (changed)="reload()" (closed)="residency.set(false)" />
    }
    @if (printing() && student(); as s) {
      <app-modal title="In thẻ" [wide]="true" (closed)="printing.set(false)">
        <app-card-print [student]="s" [editable]="true" />
        <button modal-footer type="button" (click)="printing.set(false)"><app-icon name="close" />Đóng</button>
      </app-modal>
    }
  `,
})
export class StudentDetailPage {
  /** Tham số :id trên đường dẫn. */
  readonly id = input.required<string>();

  private readonly api = inject(AdminApi);
  private readonly toast = inject(ToastService);
  /** Tài khoản đăng nhập và cấp thẻ chỉ dành cho quản trị. */
  protected readonly isAdmin = inject(AuthService).role() === 'ADMIN';
  private readonly overview = viewChild(StudentOverview);

  protected readonly date = viDate;
  protected readonly student = signal<Student | null>(null);
  protected readonly account = signal<UserSummary | null>(null);
  /** Thẻ KTX của sinh viên: thẻ đang dùng, không có thì thẻ đã hủy mới nhất, null khi chưa từng có. */
  protected readonly card = signal<Card | null>(null);
  /** Mã thẻ đang dùng, null khi chưa có hoặc đã hủy hết. */
  protected readonly cardId = computed(() => {
    const card = this.card();
    return card && card.state !== CARD_TERMINATED ? card.cardId : null;
  });
  private readonly cardStatus = computed(() =>
    cardStatusOf(this.card(), this.student()?.contractEnd ?? ''),
  );
  protected readonly cardLabel = computed(() => CARD_STATUS_LABELS[this.cardStatus()]);
  protected readonly cardTone = computed(() => cardStatusTone(this.cardStatus()));
  /** Vị trí theo lượt quẹt cổng gần nhất của thẻ. */
  protected readonly presence = signal<Presence>('unknown');
  protected readonly presenceLabel = computed(() => PRESENCE_LABELS[this.presence()]);
  protected readonly editing = signal(false);
  protected readonly printing = signal(false);
  protected readonly residency = signal(false);
  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected readonly issued = signal<IssuedPassword | null>(null);

  protected readonly initials = computed(() => initialsOf(this.student()?.fullName ?? ''));
  protected readonly expired = computed(() => isExpired(this.student()?.contractEnd ?? ''));
  protected readonly room = computed(() => {
    const student = this.student();
    return student?.roomCode ? `${student.buildingCode}-${student.roomCode}` : 'Chưa xếp';
  });
  protected readonly accountStatus = computed(() => {
    const account = this.account();
    if (!account) {
      return 'Chưa có tài khoản';
    }
    if (account.disabled) {
      return 'Tài khoản đã khóa';
    }
    return account.mustChangePassword ? 'Chưa đổi mật khẩu tạm' : 'Tài khoản đang hoạt động';
  });

  constructor() {
    effect(() => void this.load(this.id()));
  }

  protected async reload(): Promise<void> {
    try {
      this.student.set(await this.api.student(this.id()));
      await Promise.all([this.reloadAccount(), this.reloadCard(), this.overview()?.reload()]);
    } catch (error) {
      this.toast.error(errorMessage(error));
    }
  }

  protected onSaved(student: Student): void {
    this.student.set(student);
    this.editing.set(false);
    this.toast.show('Đã lưu hồ sơ');
  }

  protected clearIssued(): void {
    this.issued.set(null);
  }

  protected async createAccount(): Promise<void> {
    const student = this.student();
    if (!student) {
      return;
    }
    this.busy.set(true);
    try {
      const result = await this.api.createUser(student.studentCode.toLowerCase(), 'STUDENT', student.id);
      this.issued.set({ username: result.user.username, password: result.temporaryPassword ?? '' });
      await this.reloadAccount();
    } catch (error) {
      this.toast.error(errorMessage(error));
    } finally {
      this.busy.set(false);
    }
  }

  protected async reloadAccount(): Promise<void> {
    const student = this.student();
    if (!student || !this.isAdmin) {
      return;
    }
    try {
      this.account.set((await this.api.users(student.id))[0] ?? null);
    } catch (error) {
      this.toast.error(errorMessage(error));
    }
  }

  private async latestPresence(cardId: string): Promise<Presence> {
    const page = await this.api.get<Page<{ direction: number }>>(`/api/access-logs?cardId=${cardId}&size=1`);
    return presenceOf(page.items[0]?.direction);
  }

  private async reloadCard(): Promise<void> {
    const student = this.student();
    if (!student) {
      return;
    }
    try {
      const card = pickCard(await this.api.list<Card>(`/api/cards?studentId=${student.id}`));
      this.card.set(card);
      this.presence.set(card ? await this.latestPresence(card.cardId) : 'unknown');
    } catch (error) {
      this.toast.error(errorMessage(error));
    }
  }

  private async load(id: string): Promise<void> {
    this.error.set('');
    // Mật khẩu tạm và tài khoản của hồ sơ trước không được hiện ở hồ sơ khác.
    this.issued.set(null);
    this.account.set(null);
    this.card.set(null);
    this.presence.set('unknown');
    this.editing.set(false);
    this.printing.set(false);
    this.residency.set(false);
    try {
      this.student.set(await this.api.student(id));
      await Promise.all([this.reloadAccount(), this.reloadCard()]);
    } catch (error) {
      this.student.set(null);
      this.error.set(errorMessage(error));
    }
  }
}
