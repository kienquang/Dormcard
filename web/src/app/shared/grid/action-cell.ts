import { Component, signal } from '@angular/core';
import { ICellRendererAngularComp } from 'ag-grid-angular';
import { ICellRendererParams } from 'ag-grid-community';

import { Icon, IconName } from '../ui/icon';
import { Row } from './grid-columns';

export interface RowAction {
  icon: IconName;
  label: string;
  run: (row: Row) => void;
}

type ActionCellParams = ICellRendererParams<Row> & { actions: RowAction[] };

/** Ô "Thao tác": mỗi hành động là một nút biểu tượng. */
@Component({
  selector: 'app-action-cell',
  imports: [Icon],
  template: `
    <div class="row-icons">
      @for (action of actions(); track action.label) {
        <button type="button" [attr.aria-label]="action.label" [title]="action.label" (click)="run(action, $event)">
          <app-icon [name]="action.icon" />
        </button>
      }
    </div>
  `,
})
export class ActionCell implements ICellRendererAngularComp {
  protected readonly actions = signal<RowAction[]>([]);
  private row: Row | undefined;

  agInit(params: ActionCellParams): void {
    this.refresh(params);
  }

  refresh(params: ActionCellParams): boolean {
    this.row = params.data;
    this.actions.set(params.actions);
    return true;
  }

  protected run(action: RowAction, event: Event): void {
    // Không để lần bấm nút bị tính là bấm vào dòng.
    event.stopPropagation();
    if (this.row) {
      action.run(this.row);
    }
  }
}
