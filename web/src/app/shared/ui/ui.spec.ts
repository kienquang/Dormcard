import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';

import { tableColumns } from '../grid/table-columns';
import { Modal } from './modal';

@Component({
  imports: [Modal],
  template: `
    <app-modal title="Thêm tòa" (closed)="closed.set(true)">
      <p>noi dung</p>
      <button modal-footer type="button">Lưu</button>
    </app-modal>
  `,
})
class Host {
  readonly closed = signal(false);
}

describe('shared list screen parts', () => {
  function open() {
    const fixture = TestBed.createComponent(Host);
    fixture.detectChanges();
    const dialog: HTMLDialogElement = fixture.nativeElement.querySelector('dialog');
    return { fixture, dialog };
  }

  it('should_open_the_dialog_with_footer_buttons', () => {
    const { dialog } = open();

    expect(dialog.open).toBeTrue();
    expect(dialog.querySelector('footer')?.textContent).toContain('Lưu');
  });

  it('should_report_closing_when_escape_is_pressed', () => {
    const { fixture, dialog } = open();

    dialog.dispatchEvent(new Event('cancel', { cancelable: true }));

    expect(fixture.componentInstance.closed()).toBeTrue();
  });

  it('should_put_the_index_first_and_actions_last', () => {
    const columns = tableColumns([{ headerName: 'Mã' }], [{ icon: 'view', label: 'Xem', run: () => undefined }]);

    expect(columns.map((column) => column.headerName)).toEqual(['STT', 'Mã', 'Thao tác']);
  });

  it('should_omit_the_action_column_when_there_is_no_action', () => {
    expect(tableColumns([{ headerName: 'Mã' }]).map((column) => column.headerName)).toEqual(['STT', 'Mã']);
  });
});
