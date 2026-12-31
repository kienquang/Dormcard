import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';

import { AdminApi } from '../../core/admin.api';
import { errorMessage } from '../../core/error-messages';
import { Card, SimulatorOutcome, Student } from '../../core/models';
import { ToastService } from '../../core/toast.service';
import { PageHeader } from '../../layout/page-header';
import { writeChipPhoto } from '../../shared/card/chip-photo';
import { toCardPhoto } from '../../shared/card/photo';

const TERMINATED = 3;
const PIN_LENGTH = 6;
const STEP_LABELS = ['Chọn sinh viên', 'Đặt mã PIN', 'Hoàn tất'];

/** Cấp thẻ cho sinh viên theo ba bước: chọn sinh viên, đặt PIN, rồi mở thẻ vừa cấp để nạp tiền. */
@Component({
  selector: 'app-card-issue-page',
  imports: [FormsModule, RouterLink, PageHeader],
  template: `
    <div class="page">
      <app-page-header title="Cấp thẻ">
        <a class="button-link" routerLink="/admin/students">Quay lại danh sách sinh viên</a>
      </app-page-header>
      <main class="view">
        <ol class="steps" aria-label="Các bước cấp thẻ">
          @for (label of stepLabels; track label; let index = $index) {
            <li [class.current]="step() === index" [class.done]="step() > index">{{ index + 1 }}. {{ label }}</li>
          }
        </ol>
        @switch (step()) {
          @case (0) {
            <div class="card">
              <h2>Chọn sinh viên chưa có thẻ</h2>
              @if (freeStudents().length === 0) {
                <p class="hint">Mọi sinh viên đều đã có thẻ đang dùng.</p>
              } @else {
                <label class="field">
                  <span class="field-label">Sinh viên</span>
                  <select name="student" [ngModel]="studentId" (ngModelChange)="selectStudent($event)">
                    <option [ngValue]="null">-- Chọn sinh viên --</option>
                    @for (student of freeStudents(); track student.id) {
                      <option [ngValue]="student.id">{{ student.studentCode }} - {{ student.fullName }}</option>
                    }
                  </select>
                </label>
              }
              @if (studentId !== null) {
                @if (photoUrl(); as url) {
                  <figure class="chip-photo"><img [src]="url" alt="Ảnh sẽ ghi lên thẻ" /></figure>
                } @else if (photoMissing()) {
                  <p class="hint">
                    Sinh viên chưa có ảnh. Chọn ảnh để ghi lên thẻ ngay khi cấp, hoặc bỏ qua và bổ sung sau ở hồ sơ sinh
                    viên (nút In thẻ).
                  </p>
                }
                <div class="toolbar">
                  <label class="button-link">
                    {{ photoUrl() ? 'Đổi ảnh' : 'Chọn ảnh' }}
                    <input type="file" accept="image/*" class="visually-hidden" (change)="uploadPhoto($event)" />
                  </label>
                </div>
              }
              <div class="toolbar">
                <button type="button" class="primary" [disabled]="studentId === null || busy()" (click)="step.set(1)">
                  Tiếp tục
                </button>
              </div>
            </div>
          }
          @case (1) {
            <div class="card">
              <h2>Đặt mã PIN cho thẻ</h2>
              <p class="hint">
                Để trống thì thẻ dùng PIN mặc định của hệ thống; sinh viên nên đổi PIN khi nhận thẻ. PIN gồm
                {{ pinLength }} chữ số.
              </p>
              <label class="field">
                <span class="field-label">PIN (không bắt buộc)</span>
                <input type="text" inputmode="numeric" [maxLength]="pinLength" name="pin" [(ngModel)]="pin" />
              </label>
              @if (pin !== '' && !pinValid()) {
                <p class="error-text" role="alert">PIN phải gồm đúng {{ pinLength }} chữ số.</p>
              }
              <div class="toolbar">
                <button type="button" [disabled]="busy()" (click)="step.set(0)">Quay lại</button>
                <button type="button" class="primary" [disabled]="busy() || (pin !== '' && !pinValid())" (click)="issue()">
                  Cấp thẻ
                </button>
              </div>
            </div>
          }
          @default {
            <div class="card">
              <h2>Đã cấp thẻ {{ issued()?.cardId }}</h2>
              <p>
                Thẻ của {{ issued()?.studentCode }} - {{ issued()?.fullName }} đã được ghi hồ sơ sinh viên. Số dư hiện
                là 0 đ.
              </p>
              <p class="hint">{{ photoNote() }}</p>
              <p class="next-step">Bước tiếp theo: mở thẻ để nạp tiền cho sinh viên.</p>
              <div class="toolbar">
                <a class="button-link" [routerLink]="['/admin/cards', issued()?.cardId]">Mở thẻ và nạp tiền</a>
                <button type="button" (click)="another()">Cấp thẻ cho sinh viên khác</button>
              </div>
            </div>
          }
        }
      </main>
    </div>
  `,
})
export class CardIssuePage implements OnInit {
  private readonly api = inject(AdminApi);
  private readonly toast = inject(ToastService);
  private readonly route = inject(ActivatedRoute);

  protected readonly pinLength = PIN_LENGTH;
  protected readonly stepLabels = STEP_LABELS;
  protected readonly step = signal(0);
  protected readonly busy = signal(false);
  protected readonly photoNote = signal('');
  protected readonly freeStudents = signal<Student[]>([]);
  protected readonly issued = signal<{ cardId: string; studentCode: string; fullName: string } | null>(null);
  protected readonly photoUrl = signal<string | null>(null);
  protected readonly photoMissing = signal(false);
  protected studentId: number | null = null;
  protected pin = '';

  constructor() {
    inject(DestroyRef).onDestroy(() => this.showPhoto(null));
  }

  ngOnInit(): void {
    void this.loadStudents();
  }

  protected pinValid(): boolean {
    return new RegExp(`^[0-9]{${PIN_LENGTH}}$`).test(this.pin);
  }

  protected selectStudent(studentId: number | null): void {
    this.studentId = studentId;
    void this.loadPhoto();
  }

  /** Ảnh lưu vào hồ sơ sinh viên; bước cấp thẻ lấy từ đó ghi xuống chip. */
  protected async uploadPhoto(event: Event): Promise<void> {
    const field = event.target as HTMLInputElement;
    const file = field.files?.[0];
    field.value = '';
    const studentId = this.studentId;
    if (!file || studentId === null) {
      return;
    }
    this.busy.set(true);
    try {
      await this.api.savePhoto(studentId, await toCardPhoto(file));
      await this.loadPhoto();
    } catch (error) {
      this.toast.error(error instanceof HttpErrorResponse ? errorMessage(error) : 'Không đọc được tệp ảnh này');
    } finally {
      this.busy.set(false);
    }
  }

  private async loadPhoto(): Promise<void> {
    const studentId = this.studentId;
    this.showPhoto(null);
    this.photoMissing.set(false);
    if (studentId === null) {
      return;
    }
    try {
      const photo = await this.api.photo(`/api/students/${studentId}/photo`);
      // Đã chọn sinh viên khác trong lúc chờ thì bỏ ảnh này.
      if (this.studentId === studentId) {
        this.showPhoto(photo);
      }
    } catch (error) {
      if (error instanceof HttpErrorResponse && error.status === 404) {
        this.photoMissing.set(this.studentId === studentId);
        return;
      }
      this.toast.error(errorMessage(error));
    }
  }

  private showPhoto(photo: Blob | null): void {
    const old = this.photoUrl();
    if (old) {
      URL.revokeObjectURL(old);
    }
    this.photoUrl.set(photo ? URL.createObjectURL(photo) : null);
  }

  protected another(): void {
    this.studentId = null;
    this.showPhoto(null);
    this.photoMissing.set(false);
    this.pin = '';
    this.issued.set(null);
    this.step.set(0);
    void this.loadStudents();
  }

  protected async issue(): Promise<void> {
    this.busy.set(true);
    try {
      const created = (await this.api.post('/api/reader/issue', { studentId: this.studentId })) as SimulatorOutcome;
      if (!created.ok || !created.state) {
        this.toast.error(created.code ? `${created.message} (${created.code})` : created.message);
        return;
      }
      const { cardId, studentCode, fullName } = created.state;
      this.issued.set({ cardId, studentCode, fullName });
      if (this.pin !== '') {
        const changed = (await this.api.post(`/api/reader/cards/${cardId}/pin`, { newPin: this.pin })) as SimulatorOutcome;
        if (!changed.ok) {
          this.toast.error(`Đã cấp thẻ nhưng chưa đặt được PIN: ${changed.message}. Đổi PIN ở trang chi tiết thẻ.`);
        }
      }
      await this.writePhoto(cardId);
      this.step.set(2);
    } catch (error) {
      this.toast.error(errorMessage(error));
    } finally {
      this.busy.set(false);
    }
  }

  /** Sinh viên đã có ảnh thì ghi luôn bản thu nhỏ lên thẻ; lỗi ở bước này không làm hỏng việc cấp thẻ. */
  private async writePhoto(cardId: string): Promise<void> {
    this.photoNote.set('');
    try {
      const photo = await this.api.photo(`/api/students/${this.studentId}/photo`);
      const written = await writeChipPhoto(this.api, cardId, photo);
      this.photoNote.set(written.ok ? 'Đã ghi ảnh sinh viên lên thẻ.' : `Chưa ghi được ảnh: ${written.message}. Ảnh sẽ được ghi ở lần quẹt thẻ.`);
    } catch (error) {
      const missing = error instanceof HttpErrorResponse && error.status === 404;
      this.photoNote.set(
        missing
          ? 'Sinh viên chưa có ảnh. Bổ sung ở hồ sơ sinh viên (nút In thẻ), ảnh sẽ được ghi xuống thẻ.'
          : 'Chưa ghi được ảnh. Ảnh sẽ được ghi ở lần quẹt thẻ.',
      );
    }
  }

  private async loadStudents(): Promise<void> {
    try {
      const cards = await this.api.list<Card>('/api/cards');
      const holders = new Set(cards.filter((card) => card.state !== TERMINATED).map((card) => card.studentId));
      this.freeStudents.set((await this.api.students()).items.filter((student) => !holders.has(student.id)));
      const preset = Number(this.route.snapshot.queryParamMap.get('studentId'));
      if (this.studentId === null && this.freeStudents().some((student) => student.id === preset)) {
        this.studentId = preset;
      }
    } catch (error) {
      this.toast.error(errorMessage(error));
    }
  }
}
