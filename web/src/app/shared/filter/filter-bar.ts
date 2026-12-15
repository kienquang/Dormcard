import { Component, computed, input, model } from '@angular/core';

import { Row } from '../grid/grid-columns';
import { FilterDef, FilterValues, SelectFilter, lastDaysRange, optionsOf } from './filters';

const PRESETS = [
  { label: 'Hôm nay', days: 1 },
  { label: '7 ngày', days: 7 },
  { label: '30 ngày', days: 30 },
];

/** Hàng bộ lọc phía trên bảng: nhãn trên, ô chọn dưới, nút xóa lọc khi đang lọc. */
@Component({
  selector: 'app-filter-bar',
  template: `
    @for (filter of filters(); track filter.key) {
      @if (filter.kind === 'select') {
        <label class="filter">
          <span>{{ filter.label }}</span>
          <select [name]="filter.key" (change)="set(filter.key, $event)">
            <option value="" [selected]="!values()[filter.key]">Tất cả</option>
            @for (option of options()[filter.key]; track option.value) {
              <option [value]="option.value" [selected]="values()[filter.key] === option.value">{{ option.label }}</option>
            }
          </select>
        </label>
      } @else {
        <label class="filter">
          <span>{{ filter.label }} từ</span>
          <input type="date" [name]="filter.key + 'From'" [value]="values()[filter.key + 'From'] ?? ''"
            (change)="set(filter.key + 'From', $event)" />
        </label>
        <label class="filter">
          <span>đến</span>
          <input type="date" [name]="filter.key + 'To'" [value]="values()[filter.key + 'To'] ?? ''"
            (change)="set(filter.key + 'To', $event)" />
        </label>
        <div class="filter-presets" role="group" aria-label="Chọn nhanh khoảng ngày">
          @for (preset of presets; track preset.days) {
            <button type="button" (click)="choose(filter.key, preset.days)">{{ preset.label }}</button>
          }
        </div>
      }
    }
    @if (active()) {
      <button type="button" class="link filter-clear" (click)="values.set({})">Xóa lọc</button>
    }
  `,
  host: { class: 'filter-bar' },
})
export class FilterBar {
  readonly filters = input.required<FilterDef[]>();
  readonly rows = input.required<Row[]>();
  readonly values = model<FilterValues>({});

  protected readonly presets = PRESETS;
  protected readonly active = computed(() => Object.values(this.values()).some(Boolean));
  protected readonly options = computed(() =>
    Object.fromEntries(
      this.filters()
        .filter((filter): filter is SelectFilter => filter.kind === 'select')
        .map((filter) => [filter.key, optionsOf(filter, this.rows())]),
    ),
  );

  protected set(key: string, event: Event): void {
    const value = (event.target as HTMLInputElement | HTMLSelectElement).value;
    this.values.update((current) => ({ ...current, [key]: value }));
  }

  protected choose(key: string, days: number): void {
    const range = lastDaysRange(days);
    this.values.update((current) => ({ ...current, [`${key}From`]: range.from, [`${key}To`]: range.to }));
  }
}
