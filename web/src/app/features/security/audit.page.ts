import { Component, OnInit, inject, signal } from '@angular/core';

import { AdminApi } from '../../core/admin.api';
import { errorMessage } from '../../core/error-messages';
import { AuditVerification, Page } from '../../core/models';
import { ToastService } from '../../core/toast.service';
import { Row } from '../../shared/grid/grid-columns';
import { tableColumns } from '../../shared/grid/table-columns';
import { ListScreen } from '../../shared/ui/list-screen';
import { AUDIT_FILTERS } from '../list/filter-defs';
import { AUDIT_COLUMNS } from '../list/columns';

@Component({
  selector: 'app-audit-page',
  imports: [ListScreen],
  template: `
    <app-list-screen title="Nhật ký" [filters]="filters" [rows]="rows()" [columns]="columns" (reload)="load()">
      <button screen-action type="button" class="primary" (click)="verify()">Kiểm tra chuỗi hash</button>
      @if (result(); as result) {
        <span screen-note class="chip verify-result" role="status" [class.ok]="result.intact" [class.warn]="!result.intact">
          {{ result.intact ? 'Chuỗi nhật ký còn nguyên vẹn' : 'Chuỗi bị đứt tại dòng ' + result.firstBrokenId }}
        </span>
      }
    </app-list-screen>
  `,
})
export class AuditPage implements OnInit {
  private readonly api = inject(AdminApi);
  private readonly toast = inject(ToastService);

  protected readonly columns = tableColumns(AUDIT_COLUMNS);
  protected readonly filters = AUDIT_FILTERS;
  protected readonly rows = signal<Row[]>([]);
  protected readonly result = signal<AuditVerification | null>(null);

  ngOnInit(): void {
    void this.load();
  }

  protected async load(): Promise<void> {
    try {
      this.rows.set((await this.api.get<Page<Row>>('/api/audit-logs?size=100')).items);
    } catch (error) {
      this.toast.error(errorMessage(error));
    }
  }

  protected async verify(): Promise<void> {
    try {
      this.result.set(await this.api.get<AuditVerification>('/api/audit-logs/verification'));
    } catch (error) {
      this.toast.error(errorMessage(error));
    }
  }
}
