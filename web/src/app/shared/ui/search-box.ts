import { Component, input, model, output } from '@angular/core';

import { Icon } from './icon';

/** Ô tìm kiếm có nút kính lúp, canh phải phía trên bảng. */
@Component({
  selector: 'app-search-box',
  imports: [Icon],
  template: `
    <form class="search-box" (submit)="submit($event)">
      <input
        type="search"
        [placeholder]="placeholder()"
        [attr.aria-label]="placeholder()"
        [value]="value()"
        (input)="value.set($any($event.target).value)"
      />
      <button type="submit" aria-label="Tìm"><app-icon name="search" /></button>
    </form>
  `,
})
export class SearchBox {
  readonly value = model('');
  readonly placeholder = input('Tìm kiếm');
  readonly searched = output<void>();

  protected submit(event: Event): void {
    event.preventDefault();
    this.searched.emit();
  }
}
