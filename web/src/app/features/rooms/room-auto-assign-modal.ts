import { Component, OnInit, computed, inject, output, signal } from '@angular/core';

import { AdminApi } from '../../core/admin.api';
import { errorMessage } from '../../core/error-messages';
import { Room } from '../../core/models';
import { ToastService } from '../../core/toast.service';
import { Modal } from '../../shared/ui/modal';
import { Placement, assignRooms, freePlaces, loadUnhoused, planAssignment } from './room-assign';

/** Xếp phòng tự động cho mọi sinh viên chưa có phòng: xem phương án trước, đồng ý rồi mới xếp. */
@Component({
  selector: 'app-room-auto-assign-modal',
  imports: [Modal],
  template: `
    <app-modal title="Xếp phòng tự động" [wide]="true" (closed)="finish()">
      <p class="hint">
        Sinh viên chưa có phòng (còn hạn hợp đồng) được xếp theo lớp rồi mã SV, lấp đầy lần lượt các phòng còn chỗ theo
        tòa và mã phòng. Xem phương án rồi mới bấm xếp.
      </p>
      <div class="kpi-grid import-summary">
        <div class="kpi"><span class="kpi-label">Sinh viên chưa có phòng</span><strong>{{ plan().length }}</strong></div>
        <div class="kpi"><span class="kpi-label">Chỗ còn trống</span><strong>{{ seats() }}</strong></div>
        <div class="kpi"><span class="kpi-label">Xếp được</span><strong>{{ assignable() }}</strong></div>
        <div class="kpi" [class.warn]="unplaced() > 0">
          <span class="kpi-label">Thiếu chỗ</span><strong>{{ unplaced() }}</strong>
        </div>
      </div>
      @if (error()) {
        <p class="error-text" role="alert">{{ error() }}</p>
      }
      @if (busy()) {
        <progress class="import-progress" [max]="assignable()" [value]="outcomes().size"></progress>
      }
      @if (loaded() && plan().length === 0) {
        <p class="hint">Không còn sinh viên nào chưa có phòng và còn hạn hợp đồng.</p>
      } @else if (plan().length > 0) {
        <div class="import-table-wrap">
          <table class="import-table">
            <thead>
              <tr><th>Mã SV</th><th>Họ tên</th><th>Lớp</th><th>Phòng dự kiến</th><th>Kết quả</th></tr>
            </thead>
            <tbody>
              @for (item of plan(); track item.student.id) {
                <tr [class.row-bad]="!item.room || outcomes().get(item.student.id)">
                  <td>{{ item.student.studentCode }}</td>
                  <td>{{ item.student.fullName }}</td>
                  <td>{{ item.student.className ?? '' }}</td>
                  <td>{{ item.room ? item.room.buildingCode + '-' + item.room.code : 'Hết chỗ' }}</td>
                  <td>
                    @if (outcomes().get(item.student.id); as outcome) {
                      @if (outcome === 'ok') {
                        <span class="status-pill ok">Đã xếp</span>
                      } @else {
                        <span class="status-pill warn">Lỗi</span> {{ outcome }}
                      }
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
          <button type="button" class="primary" [disabled]="busy() || assignable() === 0" (click)="run()">
            Xếp {{ assignable() }} sinh viên
          </button>
        }
      </ng-container>
    </app-modal>
  `,
})
export class RoomAutoAssignModal implements OnInit {
  /** Số sinh viên đã xếp được, để màn phòng biết có cần tải lại không. */
  readonly closed = output<number>();

  private readonly api = inject(AdminApi);
  private readonly toast = inject(ToastService);

  protected readonly plan = signal<Placement[]>([]);
  protected readonly rooms = signal<Room[]>([]);
  protected readonly loaded = signal(false);
  /** Kết quả từng sinh viên: 'ok' hoặc thông báo lỗi của máy chủ. */
  protected readonly outcomes = signal<ReadonlyMap<number, string>>(new Map());
  protected readonly busy = signal(false);
  protected readonly finished = signal(false);
  protected readonly error = signal('');

  protected readonly seats = computed(() => this.rooms().reduce((sum, room) => sum + freePlaces(room), 0));
  protected readonly assignable = computed(() => this.plan().filter((item) => item.room).length);
  protected readonly unplaced = computed(() => this.plan().length - this.assignable());
  private readonly doneCount = computed(() => [...this.outcomes().values()].filter((value) => value === 'ok').length);

  async ngOnInit(): Promise<void> {
    try {
      const [students, rooms] = await Promise.all([loadUnhoused(this.api), this.api.rooms()]);
      this.rooms.set(rooms);
      this.plan.set(planAssignment(students, rooms));
    } catch (error) {
      this.error.set(errorMessage(error));
    }
    this.loaded.set(true);
  }

  protected async run(): Promise<void> {
    this.busy.set(true);
    await assignRooms(
      this.api,
      this.plan(),
      ({ studentId, error }) => this.outcomes.update((current) => new Map(current).set(studentId, error ?? 'ok')),
    );
    this.busy.set(false);
    this.finished.set(true);
    this.toast.show(`Đã xếp phòng cho ${this.doneCount()}/${this.assignable()} sinh viên`);
  }

  protected finish(): void {
    this.closed.emit(this.doneCount());
  }
}
