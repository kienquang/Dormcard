import { Component, computed, input, model } from '@angular/core';

export interface NavSection {
  key: string;
  label: string;
  hint: string;
}

/**
 * Bố cục chia mục: cột trái liệt kê các mục, bên phải là nội dung của mục đang chọn (đặt làm nội dung của thành phần
 * này). active là khóa mục đang chọn; khóa không có trong sections thì mục đầu tiên được dùng.
 */
@Component({
  selector: 'app-section-nav',
  template: `
    <div class="profile-layout">
      <nav class="card profile-nav" [attr.aria-label]="title()">
        <h2>{{ title() }}</h2>
        @for (item of sections(); track item.key) {
          <button
            type="button"
            [class.active]="item.key === current().key"
            [attr.aria-current]="item.key === current().key ? 'page' : null"
            (click)="active.set(item.key)"
          >
            {{ item.label }}
          </button>
        }
      </nav>
      <section class="card profile-panel">
        <header class="panel-head">
          <h2>{{ current().label }}</h2>
          <p class="hint">{{ current().hint }}</p>
        </header>
        <ng-content />
      </section>
    </div>
  `,
})
export class SectionNav {
  readonly sections = input.required<NavSection[]>();
  readonly title = input('Nội dung');
  readonly active = model('');

  protected readonly current = computed(
    () => this.sections().find((section) => section.key === this.active()) ?? this.sections()[0],
  );
}
