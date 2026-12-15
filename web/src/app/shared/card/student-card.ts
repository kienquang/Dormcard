import { Component, computed, input } from '@angular/core';

import { Student } from '../../core/models';
import { initialsOf, viDate } from '../../features/students/profile';

/** Mặt trước và sau của thẻ nội trú, đúng cỡ thẻ ID-1 (85,6 x 54 mm) khi in. */
@Component({
  selector: 'app-student-card',
  template: `
    <div class="print-area">
      <div class="id-card front">
        <div class="id-card-head"><span>THẺ NỘI TRÚ KÝ TÚC XÁ</span><span class="id-card-demo">DEMO</span></div>
        <div class="id-card-body">
          @if (photoUrl()) {
            <img class="id-card-photo" [src]="photoUrl()" alt="Ảnh thẻ" />
          } @else {
            <div class="id-card-photo empty">{{ initials() }}</div>
          }
          <dl>
            <div class="id-card-name">{{ student().fullName }}</div>
            <div><dt>Mã SV</dt><dd>{{ student().studentCode }}</dd></div>
            <div><dt>Ngày sinh</dt><dd>{{ date(student().dateOfBirth) }}</dd></div>
            <div><dt>Lớp</dt><dd>{{ student().className || '-' }}</dd></div>
            <div><dt>Phòng</dt><dd>{{ room() }}</dd></div>
            <div><dt>Hạn dùng</dt><dd>{{ date(student().contractEnd) }}</dd></div>
          </dl>
        </div>
      </div>
      <div class="id-card back">
        <div class="id-card-stripe"></div>
        <p class="id-card-number">{{ groupedCardId() }}</p>
        <ul>
          <li>Xuất trình thẻ khi ra vào ký túc xá.</li>
          <li>Không cho người khác mượn thẻ, không tiết lộ PIN.</li>
          <li>Mất thẻ phải báo ngay để khóa.</li>
          <li>Nhặt được xin nộp lại ban quản lý ký túc xá.</li>
        </ul>
        <p class="id-card-foot">Sản phẩm demo đồ án, không có giá trị làm giấy tờ.</p>
      </div>
    </div>
  `,
})
export class StudentCard {
  readonly student = input.required<Student>();
  /** null khi sinh viên chưa được phát hành thẻ. */
  readonly cardId = input<string | null>(null);
  readonly photoUrl = input<string | null>(null);

  protected readonly date = viDate;
  protected readonly initials = computed(() => initialsOf(this.student().fullName));
  protected readonly room = computed(() => {
    const student = this.student();
    return student.roomCode ? `${student.buildingCode}-${student.roomCode}` : '-';
  });
  protected readonly groupedCardId = computed(
    () => this.cardId()?.replace(/(.{4})(?=.)/g, '$1 ') ?? 'Chưa phát hành thẻ',
  );
}
