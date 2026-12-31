import { Component, input } from '@angular/core';

export const ICON_PATHS = {
  add: 'M6 3h8l4 4v14H6zM14 3v4h4M12 11v6M9 14h6',
  card: 'M2.5 6.5h19v11h-19zM2.5 10h19M6 14.5h4',
  close: 'M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18M9 9l6 6M15 9l-6 6',
  edit: 'M4 20h4L19 9l-4-4L4 16zM13.5 6.5l4 4',
  reload: 'M20 11a8 8 0 1 0-2.3 6.3M20 4v7h-7',
  save: 'M5 4h11l3 3v13H5zM8 4v5h7V4M8 20v-6h8v6',
  search: 'M11 18a7 7 0 1 0 0-14 7 7 0 0 0 0 14M20 20l-4-4',
  view: 'M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12zM12 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6',
} as const;

export type IconName = keyof typeof ICON_PATHS;

@Component({
  selector: 'app-icon',
  template: `<svg class="icon" viewBox="0 0 24 24" aria-hidden="true"><path [attr.d]="paths[name()]" /></svg>`,
  host: { class: 'app-icon' },
})
export class Icon {
  readonly name = input.required<IconName>();
  protected readonly paths = ICON_PATHS;
}
