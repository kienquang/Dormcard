import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, OnInit, inject, input, signal } from '@angular/core';

import { AdminApi } from '../../core/admin.api';
import { errorMessage } from '../../core/error-messages';
import { Card, Student } from '../../core/models';
import { ToastService } from '../../core/toast.service';
import { writeChipPhoto } from '../../shared/card/chip-photo';
import { toCardPhoto } from '../../shared/card/photo';
import { StudentCard } from '../../shared/card/student-card';

/** Xem trước thẻ, tải ảnh (quản trị) và in. editable = false là cổng sinh viên: chỉ xem. */
@Component({
  selector: 'app-card-print',
  imports: [StudentCard],
  template: `
    <div class="card">
      <h2>Mẫu thẻ in</h2>
      <app-student-card [student]="student()" [cardId]="cardId()" [photoUrl]="photoUrl()" />
      @if (editable()) {
        <div class="toolbar">
          <label class="button-link">
            Chọn ảnh
            <input type="file" accept="image/*" class="visually-hidden" (change)="upload($event)" />
          </label>
          <button type="button" class="primary" (click)="print()">In thẻ</button>
        </div>
        <p class="hint">
          Ảnh được cắt giữa theo tỉ lệ 3:4 và tự ghi xuống thẻ KTX của sinh viên. Khi in, chọn tỉ lệ 100% (Actual size) và bật "Background graphics" để giữ màu.
        </p>
        @if (!cardId()) {
          <p class="hint">Sinh viên chưa có thẻ nên mặt sau chưa có mã thẻ.</p>
        }
      }
    </div>
  `,
})
export class CardPrint implements OnInit {
  readonly student = input.required<Student>();
  readonly editable = input(false);

  private readonly api = inject(AdminApi);
  private readonly toast = inject(ToastService);
  protected readonly cardId = signal<string | null>(null);
  protected readonly photoUrl = signal<string | null>(null);

  constructor() {
    inject(DestroyRef).onDestroy(() => this.showPhoto(null));
  }

  ngOnInit(): void {
    void this.load();
  }

  protected print(): void {
    window.print();
  }

  protected async upload(event: Event): Promise<void> {
    const field = event.target as HTMLInputElement;
    const file = field.files?.[0];
    field.value = '';
    if (!file) {
      return;
    }
    try {
      const photo = await toCardPhoto(file);
      await this.api.savePhoto(this.student().id, photo);
      this.showPhoto(photo);
      await this.writeToCard(photo);
    } catch (error) {
      this.toast.error(error instanceof HttpErrorResponse ? errorMessage(error) : 'Không đọc được tệp ảnh này');
    }
  }

  /** Ảnh đã lưu vào hồ sơ; thẻ chưa nhận được thì màn Quẹt thẻ sẽ ghi sau. */
  private async writeToCard(photo: Blob): Promise<void> {
    const cardId = this.cardId();
    if (!cardId) {
      this.toast.show('Đã lưu ảnh. Ảnh sẽ được ghi xuống thẻ khi cấp thẻ.');
      return;
    }
    const written = await writeChipPhoto(this.api, cardId, photo).catch(() => null);
    if (written?.ok) {
      this.toast.show('Đã lưu ảnh và ghi xuống thẻ');
    } else {
      this.toast.show('Đã lưu ảnh. Thẻ chưa nhận được, ảnh sẽ được ghi ở lần quẹt thẻ.');
    }
  }

  private async load(): Promise<void> {
    const own = !this.editable();
    try {
      const cards = await this.api.list<Card>(own ? '/api/me/cards' : `/api/cards?studentId=${this.student().id}`);
      this.cardId.set(cards.find((card) => card.state !== 3)?.cardId ?? null);
      this.showPhoto(await this.api.photo(own ? '/api/me/photo' : `/api/students/${this.student().id}/photo`));
    } catch (error) {
      // 404 là chưa có ảnh: giữ ô chữ viết tắt.
      if (!(error instanceof HttpErrorResponse && error.status === 404)) {
        this.toast.error(errorMessage(error));
      }
    }
  }

  private showPhoto(photo: Blob | null): void {
    const old = this.photoUrl();
    if (old) {
      URL.revokeObjectURL(old);
    }
    this.photoUrl.set(photo ? URL.createObjectURL(photo) : null);
  }
}
