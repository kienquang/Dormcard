import { Component, OnInit, computed, inject, signal } from '@angular/core';

import { AdminApi } from '../../core/admin.api';
import { errorMessage } from '../../core/error-messages';
import { ROLE_LABELS } from '../../core/labels';
import { UserSummary } from '../../core/models';
import { ToastService } from '../../core/toast.service';
import { PageHeader } from '../../layout/page-header';
import { FilterBar } from '../../shared/filter/filter-bar';
import { FilterValues, applyFilters } from '../../shared/filter/filters';
import { AppGrid } from '../../shared/grid/app-grid';
import { Row } from '../../shared/grid/grid-columns';
import { tableColumns } from '../../shared/grid/table-columns';
import { Icon } from '../../shared/ui/icon';
import { Modal } from '../../shared/ui/modal';
import { SearchBox } from '../../shared/ui/search-box';
import { USER_COLUMNS } from '../list/columns';
import { USER_FILTERS } from '../list/filter-defs';
import { AccountActions } from './account-actions';
import { UserCreateModal } from './user-create-modal';

@Component({
  selector: 'app-users-page',
  imports: [PageHeader, AppGrid, Icon, Modal, SearchBox, FilterBar, AccountActions, UserCreateModal],
  template: `
    <div class="page">
      <app-page-header title="Tài khoản">
        <button type="button" (click)="load()"><app-icon name="reload" />Tải lại</button>
        <button type="button" class="primary" (click)="adding.set(true)"><app-icon name="add" />Thêm mới</button>
      </app-page-header>
      <main class="view fill">
        <div class="card">
          <div class="screen-tools">
            <app-filter-bar [filters]="filters" [rows]="rows()" [(values)]="values" />
            <app-search-box placeholder="Tìm nhanh trong bảng" [(value)]="keyword" />
          </div>
          <app-grid
            [rowData]="visible()"
            [columnDefs]="columns"
            [quickFilter]="keyword"
            (rowDoubleClicked)="select($event)"
          />
        </div>
      </main>
    </div>
    @if (adding()) {
      <app-user-create-modal [takenStudentIds]="takenStudentIds()" (created)="load()" (closed)="adding.set(false)" />
    }
    @if (selected(); as account) {
      <app-modal [title]="'Tài khoản ' + account.username" (closed)="deselect()">
        <dl class="info-grid">
          <div><dt>Vai trò</dt><dd>{{ roleLabels[account.role] }}</dd></div>
          <div><dt>Trạng thái</dt><dd>{{ account.disabled ? 'Đã khóa' : 'Đang hoạt động' }}</dd></div>
          <div><dt>Mã sinh viên</dt><dd>{{ account.studentCode || 'Không gắn' }}</dd></div>
          <div><dt>Họ tên</dt><dd>{{ account.fullName || 'Không gắn' }}</dd></div>
        </dl>
        <app-account-actions [account]="account" (changed)="load()" />
        <button modal-footer type="button" (click)="deselect()"><app-icon name="close" />Đóng</button>
      </app-modal>
    }
  `,
})
export class UsersPage implements OnInit {
  private readonly api = inject(AdminApi);
  private readonly toast = inject(ToastService);

  protected readonly roleLabels = ROLE_LABELS;
  protected readonly columns = tableColumns(USER_COLUMNS, [
    { icon: 'edit', label: 'Quản lý tài khoản', run: (row) => this.select(row) },
  ]);
  private readonly users = signal<UserSummary[]>([]);
  private readonly selectedId = signal<number | null>(null);
  protected readonly rows = computed(() => this.users() as unknown as Row[]);
  protected readonly selected = computed(() => this.users().find((user) => user.id === this.selectedId()));
  protected readonly takenStudentIds = computed(() => this.users().map((user) => user.studentId));
  protected readonly adding = signal(false);
  protected keyword = '';

  protected readonly filters = USER_FILTERS;
  protected readonly values = signal<FilterValues>({});
  protected readonly visible = computed(() => applyFilters(this.rows(), this.filters, this.values()));

  ngOnInit(): void {
    void this.load();
  }

  protected async load(): Promise<void> {
    try {
      this.users.set(await this.api.users());
    } catch (error) {
      this.toast.error(errorMessage(error));
    }
  }

  protected select(row: Row): void {
    this.selectedId.set(row['id'] as number);
  }

  protected deselect(): void {
    this.selectedId.set(null);
  }
}
