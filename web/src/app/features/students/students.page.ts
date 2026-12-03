import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';

import { AdminApi } from '../../core/admin.api';
import { errorMessage } from '../../core/error-messages';
import { Student } from '../../core/models';
import { ToastService } from '../../core/toast.service';
import { PageHeader } from '../../layout/page-header';
import { FilterBar } from '../../shared/filter/filter-bar';
import { FilterValues, applyFilters } from '../../shared/filter/filters';
import { AppGrid } from '../../shared/grid/app-grid';
import { Row } from '../../shared/grid/grid-columns';
import { tableColumns } from '../../shared/grid/table-columns';
import { Icon } from '../../shared/ui/icon';
import { SearchBox } from '../../shared/ui/search-box';
import { STUDENT_COLUMNS } from '../list/columns';
import { STUDENT_FILTERS } from '../list/filter-defs';
import { StudentForm } from './student-form';

@Component({
  selector: 'app-students-page',
  imports: [PageHeader, AppGrid, Icon, SearchBox, FilterBar, StudentForm],
  template: `
    <div class="page">
      <app-page-header title="Sinh viên">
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
          <app-grid [rowData]="visible()" [columnDefs]="columns" (rowDoubleClicked)="open($event)" />
        </div>
      </main>
    </div>
    @if (editing(); as editing) {
      <app-student-form [student]="editing.student" (saved)="onSaved($event)" (cancelled)="close()" />
    }
  `,
})
export class StudentsPage implements OnInit {
  private readonly api = inject(AdminApi);
  private readonly router = inject(Router);
  private readonly toast = inject(ToastService);

  protected readonly columns = tableColumns(STUDENT_COLUMNS, [
    { icon: 'view', label: 'Xem hồ sơ', run: (row) => this.open(row) },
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

  ngOnInit(): void {
    void this.load();
  }

  protected async load(): Promise<void> {
    try {
      const page = await this.api.students(this.query.trim());
      this.rows.set(page.items as unknown as Row[]);
      this.total.set(page.total);
    } catch (error) {
      this.toast.error(errorMessage(error));
    }
  }

  protected open(row: Row): void {
    void this.router.navigate(['/admin/students', row['id']]);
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
