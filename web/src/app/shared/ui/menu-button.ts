import { Component, ElementRef, HostListener, inject, input, signal } from '@angular/core';

export interface MenuItem {
  label: string;
  run: () => void;
}

/** Nút có menu sổ xuống trên thanh thao tác của trang; bấm ra ngoài hoặc nhấn Esc thì đóng. */
@Component({
  selector: 'app-menu-button',
  template: `
    <div class="menu-button">
      <button type="button" aria-haspopup="menu" [attr.aria-expanded]="open()" (click)="open.set(!open())">
        {{ label() }}
        <svg class="icon" viewBox="0 0 24 24" aria-hidden="true"><path d="M6 9l6 6 6-6" /></svg>
      </button>
      @if (open()) {
        <ul class="menu-list" role="menu">
          @for (item of items(); track item.label) {
            <li role="none">
              <button type="button" role="menuitem" (click)="choose(item)">{{ item.label }}</button>
            </li>
          }
        </ul>
      }
    </div>
  `,
})
export class MenuButton {
  readonly label = input.required<string>();
  readonly items = input.required<MenuItem[]>();

  protected readonly open = signal(false);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  protected choose(item: MenuItem): void {
    this.open.set(false);
    item.run();
  }

  @HostListener('document:click', ['$event'])
  protected onDocumentClick(event: Event): void {
    if (!this.host.nativeElement.contains(event.target as Node)) {
      this.open.set(false);
    }
  }

  @HostListener('document:keydown.escape')
  protected onEscape(): void {
    this.open.set(false);
  }
}
