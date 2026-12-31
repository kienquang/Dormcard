import { NgTemplateOutlet } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { filter } from 'rxjs';

import { AuthService } from '../core/auth.service';
import { LayoutService } from './layout.service';
import { NavEntry, groupOf, isGroup } from './nav';

interface ShellArea {
  brand: string;
  nav: NavEntry[];
}

/** Khung chung: menu trái và vùng nội dung; tên khu vực và menu lấy từ data của route. */
@Component({
  selector: 'app-shell',
  imports: [NgTemplateOutlet, RouterOutlet, RouterLink, RouterLinkActive],
  template: `
    <div class="app-shell" [class.sidebar-collapsed]="layout.collapsed()" [class.sidebar-open]="layout.mobileOpen()">
      <aside class="sidebar">
        <div class="brand">
          <svg class="icon brand-icon" viewBox="0 0 24 24" aria-hidden="true">
            <path d="M2.5 6.5h19v11h-19zM2.5 10h19M6 14.5h4" />
          </svg>
          <span class="brand-text">{{ brand }}</span>
        </div>
        <nav class="nav" aria-label="Chức năng">
          @for (entry of nav; track entry.label) {
            @if (isGroup(entry)) {
              <button
                type="button"
                class="nav-item nav-group"
                [class.has-active]="entry.label === activeGroup()"
                [attr.aria-expanded]="isOpen(entry.label)"
                (click)="toggle(entry.label)"
              >
                <svg class="icon" viewBox="0 0 24 24" aria-hidden="true"><path [attr.d]="entry.icon" /></svg>
                <span>{{ entry.label }}</span>
                <svg class="icon chevron" viewBox="0 0 24 24" aria-hidden="true"><path d="M6 9l6 6 6-6" /></svg>
              </button>
              <div class="nav-children" [class.open]="isOpen(entry.label)">
                @for (item of entry.children; track item.link) {
                  <ng-container *ngTemplateOutlet="link; context: { $implicit: item }" />
                }
              </div>
            } @else {
              <ng-container *ngTemplateOutlet="link; context: { $implicit: entry }" />
            }
          }
        </nav>
      </aside>
      <div class="scrim" (click)="layout.closeMobile()"></div>
      <div class="content"><router-outlet /></div>
    </div>

    <ng-template #link let-item>
      <a
        class="nav-item"
        [routerLink]="item.link"
        routerLinkActive
        ariaCurrentWhenActive="page"
        [attr.title]="item.label"
      >
        <svg class="icon" viewBox="0 0 24 24" aria-hidden="true"><path [attr.d]="item.icon" /></svg>
        <span>{{ item.label }}</span>
      </a>
    </ng-template>
  `,
})
export class Shell {
  protected readonly layout = inject(LayoutService);
  private readonly area: ShellArea = this.areaOfRole();
  protected readonly brand: string = this.area.brand;
  protected readonly nav: NavEntry[] = this.area.nav;
  protected readonly isGroup = isGroup;
  protected readonly activeGroup = signal<string | undefined>(undefined);
  private readonly openGroups = signal<ReadonlySet<string>>(new Set());

  constructor() {
    const router = inject(Router);
    this.reveal(router.url);
    router.events
      .pipe(
        filter((event) => event instanceof NavigationEnd),
        takeUntilDestroyed(),
      )
      .subscribe((event) => {
        this.reveal(event.urlAfterRedirects);
        this.layout.closeMobile();
      });
  }

  /** Route đặt sẵn brand và nav, hoặc byRole khi cùng một cây route phục vụ nhiều vai trò. */
  private areaOfRole(): ShellArea {
    const data = inject(ActivatedRoute).snapshot.data;
    const role = inject(AuthService).role();
    return (role && data['byRole']?.[role]) ?? data;
  }

  protected isOpen(label: string): boolean {
    return this.openGroups().has(label);
  }

  protected toggle(label: string): void {
    this.openGroups.update((open) => {
      const next = new Set(open);
      if (!next.delete(label)) {
        next.add(label);
      }
      return next;
    });
  }

  /** Mở nhóm chứa trang đang xem; các nhóm người dùng đã mở vẫn giữ nguyên. */
  private reveal(url: string): void {
    const group = groupOf(this.nav, url);
    this.activeGroup.set(group);
    if (group && !this.isOpen(group)) {
      this.toggle(group);
    }
  }
}
