import { Component, OnInit, computed, inject, output, signal } from '@angular/core';
import { readSheet } from 'read-excel-file/universal-single-thread';

import { AdminApi } from '../../core/admin.api';
import { errorMessage } from '../../core/error-messages';
import { Room } from '../../core/models';
import { ToastService } from '../../core/toast.service';
import { isoDay } from '../../shared/filter/filters';
import { viDate } from '../../shared/format';
import { Modal } from '../../shared/ui/modal';
import { ImportRow, ParsedImport, parseStudentSheet } from './students-import';

const MAX_ROWS = 1000;
const MAX_FILE_BYTES = 5 * 1024 * 1024;
const STEPS = ['Tải file mẫu', 'Chọn file', 'Kiểm tra và nhập'];

type Outcome = 'pending' | 'done' | 'failed';

interface Line extends ImportRow {
  outcome: Outcome;
  serverError: string;
}

/**
 * Nhập sinh viên hàng loạt từ file Excel theo mẫu: tải mẫu, chọn file (hoặc kéo thả), xem trước và lỗi từng dòng, rồi
 * chỉ nhập các dòng hợp lệ. Mỗi dòng đi qua đúng API thêm sinh viên nên giữ nguyên kiểm tra và nhật ký của máy chủ.
 */
@Component({
  selector: 'app-students-import-modal',
  imports: [Modal],
  template: `
    <app-modal title="Nhập sinh viên từ Excel" [wide]="true" (closed)="finish()">
      <ol class="steps" aria-label="Các bước nhập">
        @for (label of steps; track label; let index = $index) {
          <li [class.current]="step() === index" [class.done]="step() > index">{{ index + 1 }}. {{ label }}</li>
        }
      </ol>

      @if (lines().length === 0) {
        <div class="import-intro">
          <div>
            <h3>Điền thông tin theo file mẫu</h3>
            <ul class="import-notes">
              <li>Mỗi dòng là một sinh viên, tối đa {{ maxRows }} dòng.</li>
              <li>Bắt buộc: Mã sinh viên, Họ tên, Ngày sinh, Hạn hợp đồng. Ngày theo định dạng dd/mm/yyyy.</li>
              <li>Tòa và Phòng điền cả hai (đúng mã trong hệ thống) hoặc bỏ trống cả hai.</li>
              <li>Quy định chi tiết từng cột xem ở sheet <b>Hướng dẫn</b> trong file mẫu.</li>
            </ul>
          </div>
          <a class="button-link" href="templates/mau-nhap-sinh-vien.xlsx" download>Tải file mẫu (.xlsx)</a>
        </div>

        <label
          class="drop-zone"
          [class.dragging]="dragging()"
          [class.busy]="busy()"
          (dragover)="onDragOver($event)"
          (dragleave)="dragging.set(false)"
          (drop)="onDrop($event)"
        >
          <svg class="drop-icon" viewBox="0 0 24 24" aria-hidden="true"><path d="M12 16V4m0 0l-4 4m4-4l4 4M4 16v3a1 1 0 0 0 1 1h14a1 1 0 0 0 1-1v-3" /></svg>
          <strong>{{ busy() ? 'Đang đọc file…' : 'Kéo thả file Excel vào đây hoặc bấm để chọn' }}</strong>
          <span class="hint">Chỉ nhận .xlsx, tối đa 5 MB</span>
          <input type="file" accept=".xlsx" class="visually-hidden" [disabled]="busy()" (change)="choose($event)" />
        </label>
        @if (problem()) {
          <p class="error-text" role="alert">{{ problem() }}</p>
        }
      } @else {
        <div class="import-file">
          <span class="chip">{{ fileName() }}</span>
        </div>
        <div class="kpi-grid import-summary">
          <div class="kpi"><span class="kpi-label">Tổng số dòng</span><strong>{{ lines().length }}</strong></div>
          <div class="kpi"><span class="kpi-label">Hợp lệ</span><strong>{{ validCount() }}</strong></div>
          <div class="kpi" [class.warn]="invalidCount() > 0">
            <span class="kpi-label">Có lỗi</span><strong>{{ invalidCount() }}</strong>
          </div>
          @if (importing() || finished()) {
            <div class="kpi"><span class="kpi-label">Đã nhập</span><strong>{{ doneCount() }}/{{ validCount() }}</strong></div>
          }
        </div>
        @if (importing()) {
          <progress class="import-progress" [max]="validCount()" [value]="doneCount() + failedCount()"></progress>
        } @else if (!finished()) {
          <p class="hint">Chỉ các dòng hợp lệ được nhập. Sửa file rồi chọn lại nếu muốn nhập thêm các dòng lỗi.</p>
        }
        <div class="import-table-wrap">
          <table class="import-table">
            <thead>
              <tr><th>Dòng</th><th>Mã sinh viên</th><th>Họ tên</th><th>Ngày sinh</th><th>Hạn hợp đồng</th><th>Kết quả</th></tr>
            </thead>
            <tbody>
              @for (line of lines(); track line.line) {
                <tr [class.row-bad]="statusOf(line) === 'bad'">
                  <td class="muted">{{ line.line }}</td>
                  <td>{{ line.input.studentCode }}</td>
                  <td>{{ line.input.fullName }}</td>
                  <td>{{ day(line.input.dateOfBirth) }}</td>
                  <td>{{ day(line.input.contractEnd) }}</td>
                  <td>
                    <span class="status-pill" [class.ok]="statusOf(line) === 'ok'" [class.warn]="statusOf(line) === 'bad'" [class.off]="statusOf(line) === 'wait'">
                      {{ labelOf(line) }}
                    </span>
                    @for (message of line.errors; track message) {
                      <div class="hint">{{ message }}</div>
                    }
                    @if (line.serverError) {
                      <div class="hint">{{ line.serverError }}</div>
                    }
                  </td>
                </tr>
              }
            </tbody>
          </table>
        </div>
      }

      <ng-container modal-footer>
        @if (finished()) {
          <button type="button" class="primary" (click)="finish()">Xong</button>
        } @else {
          <button type="button" [disabled]="importing()" (click)="finish()">Đóng</button>
          @if (lines().length > 0) {
            <button type="button" [disabled]="importing()" (click)="reset()">Chọn file khác</button>
            <button type="button" class="primary" [disabled]="importing() || validCount() === 0" (click)="run()">
              Nhập {{ validCount() }} sinh viên
            </button>
          }
        }
      </ng-container>
    </app-modal>
  `,
})
export class StudentsImportModal implements OnInit {
  private readonly api = inject(AdminApi);
  private readonly toast = inject(ToastService);

  /** Số sinh viên đã nhập, để trang cha biết có cần tải lại danh sách không. */
  readonly closed = output<number>();

  protected readonly steps = STEPS;
  protected readonly maxRows = MAX_ROWS;
  protected readonly day = viDate;
  protected readonly busy = signal(false);
  protected readonly dragging = signal(false);
  protected readonly importing = signal(false);
  protected readonly finished = signal(false);
  protected readonly problem = signal('');
  protected readonly fileName = signal('');
  protected readonly lines = signal<Line[]>([]);
  protected readonly validCount = computed(() => this.lines().filter((line) => line.errors.length === 0).length);
  protected readonly invalidCount = computed(() => this.lines().length - this.validCount());
  protected readonly doneCount = computed(() => this.lines().filter((line) => line.outcome === 'done').length);
  protected readonly failedCount = computed(() => this.lines().filter((line) => line.outcome === 'failed').length);
  /** Bước hiện tại: 0 chưa có file (đang tải mẫu hoặc chọn file), 2 đã có file. */
  protected readonly step = computed(() => (this.lines().length === 0 ? 1 : 2));
  private rooms: Room[] = [];

  ngOnInit(): void {
    void this.api
      .rooms()
      .then((rooms) => (this.rooms = rooms))
      .catch((error) => this.toast.error(errorMessage(error)));
  }

  protected onDragOver(event: DragEvent): void {
    event.preventDefault();
    this.dragging.set(true);
  }

  protected onDrop(event: DragEvent): void {
    event.preventDefault();
    this.dragging.set(false);
    const file = event.dataTransfer?.files?.[0];
    if (file) {
      void this.read(file);
    }
  }

  protected choose(event: Event): void {
    const field = event.target as HTMLInputElement;
    const file = field.files?.[0];
    field.value = '';
    if (file) {
      void this.read(file);
    }
  }

  private async read(file: File): Promise<void> {
    this.problem.set('');
    if (!file.name.toLowerCase().endsWith('.xlsx')) {
      this.problem.set('Chỉ nhận file Excel .xlsx.');
      return;
    }
    if (file.size > MAX_FILE_BYTES) {
      this.problem.set('File quá lớn (tối đa 5 MB).');
      return;
    }
    this.busy.set(true);
    try {
      this.show(file.name, parseStudentSheet(await readSheet(file), this.rooms, isoDay(new Date())));
    } catch {
      this.problem.set('Không đọc được file. Hãy dùng file .xlsx theo mẫu.');
    } finally {
      this.busy.set(false);
    }
  }

  private show(name: string, parsed: ParsedImport): void {
    if (parsed.headerError) {
      this.problem.set(parsed.headerError);
    } else if (parsed.rows.length === 0) {
      this.problem.set('File chưa có dòng sinh viên nào.');
    } else if (parsed.rows.length > MAX_ROWS) {
      this.problem.set(`File có ${parsed.rows.length} dòng, tối đa ${MAX_ROWS}. Hãy chia nhỏ file.`);
    } else {
      this.fileName.set(name);
      this.lines.set(parsed.rows.map((row) => ({ ...row, outcome: 'pending', serverError: '' })));
    }
  }

  protected reset(): void {
    this.lines.set([]);
    this.problem.set('');
    this.fileName.set('');
  }

  /** Nhập lần lượt để phòng đủ chỗ và mã trùng được máy chủ xét đúng thứ tự trong file. */
  protected async run(): Promise<void> {
    this.importing.set(true);
    for (const line of this.lines().filter((item) => item.errors.length === 0)) {
      try {
        await this.api.saveStudent(line.input);
        this.update(line.line, 'done', '');
      } catch (error) {
        this.update(line.line, 'failed', errorMessage(error));
      }
    }
    this.importing.set(false);
    this.finished.set(true);
  }

  private update(lineNumber: number, outcome: Outcome, serverError: string): void {
    this.lines.update((all) => all.map((line) => (line.line === lineNumber ? { ...line, outcome, serverError } : line)));
  }

  protected statusOf(line: Line): 'ok' | 'bad' | 'wait' {
    if (line.outcome === 'done') {
      return 'ok';
    }
    return line.errors.length > 0 || line.outcome === 'failed' ? 'bad' : 'wait';
  }

  protected labelOf(line: Line): string {
    if (line.errors.length > 0) {
      return 'Lỗi';
    }
    return { pending: 'Hợp lệ', done: 'Đã nhập', failed: 'Máy chủ từ chối' }[line.outcome];
  }

  protected finish(): void {
    this.closed.emit(this.doneCount());
  }
}
