import { Pipe, PipeTransform } from '@angular/core';

const FORMAT = new Intl.NumberFormat('vi-VN');

/** Định dạng số tiền đồng, ví dụ 1250000 thành "1.250.000 đ". */
export function formatMoney(amount: number): string {
  return FORMAT.format(amount) + ' đ';
}

@Pipe({ name: 'money' })
export class MoneyPipe implements PipeTransform {
  transform(amount: number): string {
    return formatMoney(amount);
  }
}
