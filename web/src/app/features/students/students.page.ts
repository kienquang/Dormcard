import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';

import { AdminApi } from '../../core/admin.api';
import { AuthService } from '../../core/auth.service';
import { errorMessage } from '../../core/error-messages';
import { Card, Student } from '../../core/models';
import { ToastService } from '../../core/toast.service';
import { PageHeader } from '../../layout/page-header';
import { FilterBar } from '../../shared/filter/filter-bar';
import { FilterValues, applyFilters } from '../../shared/filter/filters';
import { RowAction } from '../../shared/grid/action-cell';
import { AppGrid } from '../../shared/grid/app-grid';
import { Row } from '../../shared/grid/grid-columns';
import { tableColumns } from '../../shared/grid/table-columns';
import { Icon } from '../../shared/ui/icon';
import { MenuButton, MenuItem } from '../../shared/ui/menu-button';
import { Modal } from '../../shared/ui/modal';
import { SearchBox } from '../../shared/ui/search-box';
import { STUDENT_COLUMNS } from '../list/columns';
import { STUDENT_FILTERS } from '../list/filter-defs';
import { BulkIssuePanel, BulkStudent } from './bulk-issue-panel';
import { StudentForm } from './student-form';
import { StudentsImportModal } from './students-import-modal';
import { CardPresence, canIssueCard, withCards, withPresence } from './student-cards';

@Component({
  selector: 'app-students-page',
  imports: [PageHeader, AppGrid, Icon, SearchBox, FilterBar, StudentForm, BulkIssuePanel, StudentsImportModal, MenuButton, Modal],
  template: `
    <div class="page">
      <app-page-header title="Sinh viên">
        <app-menu-button label="Thao tác Excel" [items]="excelItems" />
        @if (isAdmin) {
          <button type="button" [disabled]="selected().length === 0" (click)="section.set('issue')">
            <app-icon name="card" />Cấp thẻ từ kho{{ selected().length ? ' (' + selected().length + ')' : '' }}
          </button>
        }
        <button type="button" (click)="load()"><app-icon name="reload" />Tải lại</button>
        <button type="button" class="primary" (click)="edit(null)"><app-icon name="add" />Thêm mới</button>
      </app-page-header>
      <main class="view fill">
        <div class="card">
          <div class="screen-tools">
            <app-filter-bar [filters]="filters" [rows]="rows()" [(values)]="values" />
            <app-search-box placeholder="Mã SV, họ tên hoặc lớp" [(value)]="query" (searched)="load()" />
          </div>
          @if (total() > rows().length) {
            <p class="hint">Đang hiện {{ rows().length }} trên {{ total() }} hồ sơ, hãy tìm để thu hẹp.</p>
          }
          <app-grid
            [rowData]="visible()"
            [columnDefs]="columns"
            [selectable]="isAdmin"
            [rowSelectable]="canIssue"
            (selectionChanged)="picked.set($event)"
            (rowDoubleClicked)="open($event)"
          />
        </div>
      </main>
    </div>
    @if (editing(); as editing) {
      <app-student-form [student]="editing.student" (saved)="onSaved($event)" (cancelled)="close()" />
    }
    @if (section() === 'import') {
      <app-students-import-modal (closed)="endImport($event)" />
    }
    @if (section() === 'issue') {
      <app-modal title="Cấp thẻ từ kho" [wide]="true" (closed)="endBulkIssue(0)">
        <app-bulk-issue-panel [students]="bulkStudents()" (closed)="endBulkIssue($event)" />
      </app-modal>
    }
  `,
})
export class StudentsPage implements OnInit {
  private readonly api = inject(AdminApi);
  private readonly router = inject(Router);
  private readonly toast = inject(ToastService);

  /** Cấp thẻ và mở màn thẻ chỉ dành cho quản trị; quản lý KTX xem trạng thái thẻ trên danh sách. */
  protected readonly isAdmin = inject(AuthService).role() === 'ADMIN';
  private readonly cardAction: RowAction = {
    icon: 'card',
    label: 'Thẻ KTX (xem hoặc cấp thẻ)',
    run: (row) => this.openCard(row),
  };
  protected readonly columns = tableColumns(STUDENT_COLUMNS, [
    { icon: 'view', label: 'Xem hồ sơ', run: (row) => this.open(row) },
    ...(this.isAdmin ? [this.cardAction] : []),
    { icon: 'edit', label: 'Sửa', run: (row) => this.edit(row as unknown as Student) },
  ]);
  protected readonly rows = signal<Row[]>([]);
  protected readonly total = signal(0);
  /** Khác null là đang mở hộp thoại; student null là thêm mới. */
  protected readonly editing = signal<{ student: Student | null } | null>(null);
  protected query = '';

  protected readonly filters = STUDENT_FILTERS;
  protected readonly values = signal<FilterValues>({});
  protected readonly visible = computed(() => applyFilters(this.rows(), this.filters, this.values()));

  /** Chỉ sinh viên chưa có thẻ hoặc thẻ đã hủy mới tick được để cấp thẻ. */
  protected readonly canIssue = (row: Row) => canIssueCard(String(row['cardStatus']));
  protected readonly picked = signal<Row[]>([]);
  /** Dòng đã tick còn đang hiện sau khi lọc, vì ô tick của dòng bị lọc mất vẫn giữ trạng thái chọn. */
  protected readonly selected = computed(() => {
    const shown = new Set(this.visible());
    return this.picked().filter((row) => shown.has(row) && this.canIssue(row));
  });
  /** Hộp đang mở: import (nhập Excel), issue (cấp thẻ từ kho) hoặc list (không hộp nào). */
  protected readonly section = signal<'list' | 'import' | 'issue'>('list');
  protected readonly excelItems: MenuItem[] = [
    { label: 'Tải về file mẫu', run: () => this.downloadTemplate() },
    { label: 'Nhập sinh viên từ Excel', run: () => this.section.set('import') },
  ];
  protected readonly bulkStudents = computed<BulkStudent[]>(() =>
    this.selected().map((row) => ({
      id: Number(row['id']),
      studentCode: String(row['studentCode']),
      fullName: String(row['fullName']),
    })),
  );

  ngOnInit(): void {
    void this.load();
  }

  protected async load(): Promise<void> {
    try {
      const [page, cards, presences] = await Promise.all([
        this.api.students(this.query.trim()),
        this.api.list<Card>('/api/cards'),
        this.api.list<CardPresence>('/api/access-logs/presence'),
      ]);
      this.rows.set(withPresence(withCards(page.items as unknown as Row[], cards), presences));
      this.total.set(page.total);
    } catch (error) {
      this.toast.error(errorMessage(error));
    }
  }

  protected open(row: Row): void {
    void this.router.navigate(['/admin/students', row['id']]);
  }

  /** Có thẻ thì mở chi tiết thẻ, chưa có thì sang màn cấp thẻ cho sinh viên này. */
  protected openCard(row: Row): void {
    const cardId = row['cardId'];
    if (typeof cardId === 'string') {
      void this.router.navigate(['/admin/cards', cardId]);
    } else {
      void this.router.navigate(['/admin/cards/issue'], { queryParams: { studentId: row['id'] } });
    }
  }

  private downloadTemplate(): void {
    const link = document.createElement('a');
    link.href = 'templates/mau-nhap-sinh-vien.xlsx';
    link.download = 'mau-nhap-sinh-vien.xlsx';
    link.click();
  }

  protected endImport(imported: number): void {
    this.section.set('list');
    if (imported > 0) {
      this.toast.show(`Đã nhập ${imported} sinh viên`);
      void this.load();
    }
  }

  protected endBulkIssue(issued: number): void {
    this.section.set('list');
    if (issued > 0) {
      this.picked.set([]);
      void this.load();
    }
  }

  protected edit(student: Student | null): void {
    this.editing.set({ student });
  }

  protected close(): void {
    this.editing.set(null);
  }

  protected onSaved(student: Student): void {
    const created = !this.editing()?.student;
    this.close();
    this.toast.show('Đã lưu hồ sơ');
    if (created) {
      void this.router.navigate(['/admin/students', student.id]);
    } else {
      void this.load();
    }
  }
}
