import { Component, input } from '@angular/core';

import { PageHeader } from '../../layout/page-header';

/** Chỗ dành sẵn cho phần việc chưa làm hoặc của thành viên khác. */
@Component({
  selector: 'app-placeholder',
  imports: [PageHeader],
  template: `
    <div class="page">
      <app-page-header [title]="title()" />
      <main class="view">
        <div class="card">
          <h2>{{ title() }}</h2>
          <p>{{ message() }}</p>
        </div>
      </main>
    </div>
  `,
})
export class PlaceholderPage {
  readonly title = input.required<string>();
  readonly message = input.required<string>();
}
