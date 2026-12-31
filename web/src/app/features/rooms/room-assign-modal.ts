import { Component, OnInit, computed, inject, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { AdminApi } from '../../core/admin.api';
import { errorMessage } from '../../core/error-messages';
import { Room, Student } from '../../core/models';
import { ToastService } from '../../core/toast.service';
import { viDate } from '../../shared/format';
import { Modal } from '../../shared/ui/modal';
import { assignRooms, freePlaces, loadUnhoused } from './room-assign';

/** Chọn tay các sinh viên chưa có phòng để xếp vào một phòng, tối đa bằng số chỗ còn trống. */
@Component({
  selector: 'app-room-assign-modal',
  imports: [Modal, FormsModule],
  template: `
    <app-modal [title]="'Xếp sinh viên vào phòng ' + label()" [wide]="true" (closed)="finish()">
      <div class="kpi-grid import-summary">
        <div class="kpi"><span class="kpi-label">Chỗ còn trống</span><strong>{{ free() }}</strong></div>
        <div class="kpi"><span class="kpi-label">Đã chọn</span><strong>{{ picked().size }}</strong></div>
        <div class="kpi"><span class="kpi-label">Sinh viên chưa có phòng</span><strong>{{ students().length }}</strong></div>
      </div>
      @if (error()) {
        <p class="error-text" role="alert">{{ error() }}</p>
      }
      @if (free() === 0) {
        <p class="error-text" role="alert">Phòng đã đủ người.</p>
      } @else if (loaded() && students().length === 0) {
        <p class="hint">Không còn sinh viên nào chưa có phòng và còn hạn hợp đồng.</p>
      } @else {
        <input
          type="search"
          name="keyword"
          placeholder="Tìm theo mã SV, họ tên hoặc lớp"
          aria-label="Tìm sinh viên"
          [(ngModel)]="keyword"
        />
        <div class="import-table-wrap">
          <table class="import-table">
            <thead>
              <tr><th></th><th>Mã SV</th><th>Họ tên</th><th>Lớp</th><th>Hạn hợp đồng</th><th>Kết quả</th></tr>
            </thead>
            <tbody>
              @for (student of visible(); track student.id) {
                <tr [class.row-bad]="failures().has(student.id)">
                  <td>
                    <input
                      type="checkbox"
                      [attr.aria-label]="'Chọn ' + student.fullName"
                      [checked]="picked().has(student.id)"
                      [disabled]="busy() || finished() || (!picked().has(student.id) && picked().size >= free())"
                      (change)="toggle(student.id)"
                    />
                  </td>
                  <td>{{ student.studentCode }}</td>
                  <td>{{ student.fullName }}</td>
                  <td>{{ student.className ?? '' }}</td>
                  <td>{{ date(student.contractEnd) }}</td>
                  <td>
                    @if (failures().get(student.id); as failure) {
                      <span class="status-pill warn">Lỗi</span> {{ failure }}
                    } @else if (placed().has(student.id)) {
                      <span class="status-pill ok">Đã xếp</span>
                    }
                  </td>
                </tr>
              }
            </tbody>
          </table>
        </div>
      }
      <ng-container modal-footer>
        <button type="button" [disabled]="busy()" (click)="finish()">{{ finished() ? 'Xong' : 'Đóng' }}</button>
        @if (!finished()) {
          <button type="button" class="primary" [disabled]="busy() || picked().size === 0" (click)="run()">
            Xếp {{ picked().size }} sinh viên vào phòng
          </button>
        }
      </ng-container>
    </app-modal>
  `,
})
export class RoomAssignModal implements OnInit {
  readonly room = input.required<Room>();
  /** Số sinh viên đã xếp được, để màn phòng biết có cần tải lại không. */
  readonly closed = output<number>();

  private readonly api = inject(AdminApi);
  private readonly toast = inject(ToastService);

  protected readonly date = viDate;
  protected readonly students = signal<Student[]>([]);
  protected readonly loaded = signal(false);
  protected readonly picked = signal<ReadonlySet<number>>(new Set());
  protected readonly placed = signal<ReadonlySet<number>>(new Set());
  protected readonly failures = signal<ReadonlyMap<number, string>>(new Map());
  protected readonly busy = signal(false);
  protected readonly finished = signal(false);
  protected readonly error = signal('');
  protected keyword = '';

  protected readonly label = computed(() => `${this.room().buildingCode}-${this.room().code}`);
  protected readonly free = computed(() => freePlaces(this.room()));
  protected readonly visible = computed(() => {
    const needle = this.keyword.trim().toLowerCase();
    return this.students().filter(
      (student) =>
        !needle || `${student.studentCode} ${student.fullName} ${student.className ?? ''}`.toLowerCase().includes(needle),
    );
  });

  async ngOnInit(): Promise<void> {
    try {
      this.students.set(await loadUnhoused(this.api));
    } catch (error) {
      this.error.set(errorMessage(error));
    }
    this.loaded.set(true);
  }

  protected toggle(id: number): void {
    this.picked.update((current) => {
      const next = new Set(current);
      if (!next.delete(id)) {
        next.add(id);
      }
      return next;
    });
  }

  protected async run(): Promise<void> {
    const chosen = this.students().filter((student) => this.picked().has(student.id));
    this.busy.set(true);
    this.failures.set(new Map());
    await assignRooms(
      this.api,
      chosen.map((student) => ({ student, room: this.room() })),
      ({ studentId, error }) => {
        if (error === null) {
          this.placed.update((current) => new Set(current).add(studentId));
        } else {
          this.failures.update((current) => new Map(current).set(studentId, error));
        }
      },
    );
    this.busy.set(false);
    this.finished.set(true);
    this.toast.show(`Đã xếp ${this.placed().size}/${chosen.length} sinh viên vào phòng ${this.label()}`);
  }

  protected finish(): void {
    this.closed.emit(this.placed().size);
  }
}
