import { Component, OnInit, computed, inject, input, output, signal } from '@angular/core';

import { AdminApi } from '../../core/admin.api';
import { errorMessage } from '../../core/error-messages';
import { ToastService } from '../../core/toast.service';

export interface BulkStudent {
  id: number;
  studentCode: string;
  fullName: string;
}

interface AssignResult {
  studentId: number;
  ok: boolean;
  cardId: string | null;
  code: string | null;
  message: string | null;
}

/**
 * Bước 2 của cấp thẻ hàng loạt: gán thẻ đã ghi sẵn trong kho cho các sinh viên đã tick. Chỉ cập nhật trên máy chủ,
 * không cần đầu đọc hay thẻ trong tay.
 */
@Component({
  selector: 'app-bulk-issue-panel',
  imports: [],
  template: `
    @if (students().length === 0) {
      <p class="hint">Chưa chọn sinh viên nào. Hãy tick các sinh viên chưa có thẻ ở danh sách rồi bấm lại.</p>
    } @else if (results(); as done) {
        <p class="next-step">Đã gán {{ assignedCount() }}/{{ done.length }} thẻ.</p>
        <ol class="bulk-list">
          @for (item of done; track item.studentId) {
            <li>
              <span class="bulk-name">{{ nameOf(item.studentId) }}</span>
              <span class="status-pill" [class.ok]="item.ok" [class.warn]="!item.ok">{{ item.ok ? 'Đã cấp' : 'Lỗi' }}</span>
              <span class="hint">{{ item.ok ? 'Mã thẻ ' + item.cardId : item.message }}</span>
            </li>
          }
        </ol>
    } @else {
        <p>
          Cấp thẻ cho <b>{{ students().length }}</b> sinh viên đã chọn. Kho còn
          <b>{{ available() === null ? '…' : available() }}</b> thẻ.
        </p>
        @if (short()) {
          <p class="error-text" role="alert">
            Kho không đủ thẻ: chỉ cấp được {{ available() }} sinh viên đầu danh sách. Hãy ghi thêm chip ở màn Kho thẻ.
          </p>
        }
        <p class="hint">
          Thẻ được gán ngay trên máy chủ và dùng được liền. Thẻ dùng PIN mặc định; sinh viên đổi PIN khi nhận thẻ.
        </p>
    }
    <div class="toolbar">
      @if (results()) {
        <button type="button" class="primary" (click)="finish()">Xong</button>
      } @else {
        <button type="button" [disabled]="busy()" (click)="finish()">Đóng</button>
        @if (students().length > 0) {
          <button type="button" class="primary" [disabled]="busy() || available() === 0" (click)="assign()">
            Cấp {{ toAssign() }} thẻ
          </button>
        }
      }
    </div>
  `,
})
export class BulkIssuePanel implements OnInit {
  private readonly api = inject(AdminApi);
  private readonly toast = inject(ToastService);

  readonly students = input.required<BulkStudent[]>();
  /** Số thẻ đã gán khi đóng hộp thoại, để trang cha biết có cần tải lại không. */
  readonly closed = output<number>();

  protected readonly busy = signal(false);
  protected readonly available = signal<number | null>(null);
  protected readonly results = signal<AssignResult[] | null>(null);
  protected readonly short = computed(() => (this.available() ?? 0) < this.students().length && this.available() !== null);
  protected readonly toAssign = computed(() => Math.min(this.students().length, this.available() ?? this.students().length));
  protected readonly assignedCount = computed(() => this.results()?.filter((item) => item.ok).length ?? 0);

  ngOnInit(): void {
    void this.api
      .get<{ available: number }>('/api/card-stock')
      .then((stock) => this.available.set(stock.available))
      .catch((error) => this.toast.error(errorMessage(error)));
  }

  protected nameOf(studentId: number): string {
    const student = this.students().find((item) => item.id === studentId);
    return student ? `${student.studentCode} - ${student.fullName}` : String(studentId);
  }

  protected async assign(): Promise<void> {
    this.busy.set(true);
    try {
      const ids = this.students().slice(0, this.toAssign()).map((student) => student.id);
      this.results.set((await this.api.post('/api/card-stock/assign', { studentIds: ids })) as AssignResult[]);
    } catch (error) {
      this.toast.error(errorMessage(error));
    } finally {
      this.busy.set(false);
    }
  }

  protected finish(): void {
    this.closed.emit(this.assignedCount());
  }
}
