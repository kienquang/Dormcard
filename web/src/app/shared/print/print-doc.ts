import { DatePipe } from '@angular/common';
import { Component, input } from '@angular/core';

export interface DocLine {
  label: string;
  value: string;
}

/** Chứng từ khổ giấy để in hoặc lưu PDF: tiêu đề, các dòng thông tin, bảng tùy chọn và chỗ ký. */
@Component({
  selector: 'app-print-doc',
  imports: [DatePipe],
  template: `
    <div class="print-area print-doc">
      <header>
        <div>
          <strong>BAN QUẢN LÝ KÝ TÚC XÁ</strong>
          <div>Sản phẩm demo đồ án, không có giá trị chứng từ</div>
        </div>
        <div>Số: {{ number() }}</div>
      </header>
      <h1>{{ title() }}</h1>
      <dl>
        @for (line of lines(); track line.label) {
          <div><dt>{{ line.label }}</dt><dd>{{ line.value }}</dd></div>
        }
      </dl>
      <ng-content />
      <footer>
        <div>In lúc {{ printedAt | date: 'HH:mm dd/MM/yyyy' }}</div>
        @if (signatures()) {
          <div class="signatures">
            <div>Người nộp<br /><i>(ký, ghi rõ họ tên)</i></div>
            <div>Người lập phiếu<br /><i>(ký, ghi rõ họ tên)</i></div>
          </div>
        }
      </footer>
    </div>
  `,
})
export class PrintDoc {
  readonly title = input.required<string>();
  readonly number = input.required<string>();
  readonly lines = input<DocLine[]>([]);
  readonly signatures = input(true);
  protected readonly printedAt = new Date();
}
