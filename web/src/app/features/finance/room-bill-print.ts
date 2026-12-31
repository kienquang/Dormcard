import { Component, computed, input, output } from '@angular/core';

import { MoneyPipe, formatMoney } from '../../core/money.pipe';
import { viPeriod } from '../../shared/format';
import { PrintDoc } from '../../shared/print/print-doc';
import { Icon } from '../../shared/ui/icon';
import { Modal } from '../../shared/ui/modal';
import { RoomBill, roomFormula } from './room-bill';

/** Phiếu báo thu chung của một phòng để dán hoặc phát; chỉ gồm khoản đã tạo. */
@Component({
  selector: 'app-room-bill-print',
  imports: [Modal, PrintDoc, Icon, MoneyPipe],
  template: `
    <app-modal title="Xem trước khi in" [wide]="true" (closed)="closed.emit()">
      <app-print-doc
        [title]="'PHIẾU BÁO THU PHÒNG ' + bill().roomCode"
        [number]="'PB-' + bill().roomCode + '-' + period()"
        [lines]="lines()"
        [signatures]="false"
      >
        <table>
          <thead>
            <tr><th>Mã SV</th><th>Họ tên</th><th>Tiền phòng</th><th>Điện</th><th>Nước</th><th>Tổng</th><th>Còn đóng</th></tr>
          </thead>
          <tbody>
            @for (student of bill().students; track student.studentId) {
              <tr>
                <td>{{ student.studentCode }}</td>
                <td>{{ student.fullName }}</td>
                <td>{{ student.amounts['ROOM'] | money }}</td>
                <td>{{ student.amounts['ELECTRIC'] | money }}</td>
                <td>{{ student.amounts['WATER'] | money }}</td>
                <td>{{ student.total | money }}</td>
                <td>{{ student.owing | money }}</td>
              </tr>
            }
          </tbody>
        </table>
        <p>Cách đóng: mang thẻ ký túc xá đến quầy thu phí.</p>
      </app-print-doc>
      <button modal-footer type="button" class="primary" (click)="print()">In / lưu PDF</button>
      <button modal-footer type="button" (click)="closed.emit()"><app-icon name="close" />Đóng</button>
    </app-modal>
  `,
})
export class RoomBillPrint {
  readonly bill = input.required<RoomBill>();
  readonly period = input.required<string>();
  readonly closed = output<void>();

  protected readonly lines = computed(() => {
    const bill = this.bill();
    const part = (kind: string, label: string) => ({
      label,
      value: [formatMoney(bill.amounts[kind]), roomFormula(kind, bill.items)].filter(Boolean).join(' - '),
    });
    return [
      { label: 'Kỳ', value: viPeriod(this.period()) },
      part('ROOM', 'Tiền phòng'),
      part('ELECTRIC', 'Điện'),
      part('WATER', 'Nước'),
      { label: 'Tổng cả phòng', value: formatMoney(bill.total) },
      { label: 'Còn phải đóng', value: formatMoney(bill.owing) },
    ];
  });

  protected print(): void {
    window.print();
  }
}
