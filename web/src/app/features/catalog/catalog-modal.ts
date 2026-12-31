import { Component, OnInit, computed, inject, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { AdminApi } from '../../core/admin.api';
import { errorMessage } from '../../core/error-messages';
import { Row } from '../../shared/grid/grid-columns';
import { Icon } from '../../shared/ui/icon';
import { Modal } from '../../shared/ui/modal';
import { CatalogConfig, CatalogOption } from './catalog';

/** Hộp thoại thêm, xem, sửa một mục danh mục. Mở ở chế độ xem thì có nút Sửa thay cho Lưu. */
@Component({
  selector: 'app-catalog-modal',
  imports: [FormsModule, Modal, Icon],
  template: `
    <app-modal [title]="title()" (closed)="closed.emit()">
      <form id="catalog-form" class="modal-form" (ngSubmit)="save()">
        @for (field of config().fields; track field.key) {
          <label class="form-row">
            <span class="field-label">{{ field.label }} <span class="req">*</span></span>
            @if (field.type === 'select') {
              <select [name]="field.key" [disabled]="viewing()" [(ngModel)]="model[field.key]">
                <option [ngValue]="null">-- Chọn --</option>
                @for (option of options()[field.key] ?? []; track option.value) {
                  <option [ngValue]="option.value">{{ option.label }}</option>
                }
              </select>
            } @else {
              <input
                [type]="field.type"
                [name]="field.key"
                [attr.maxlength]="field.maxLength ?? null"
                [attr.min]="field.min ?? null"
                [attr.max]="field.max ?? null"
                [disabled]="viewing()"
                [(ngModel)]="model[field.key]"
              />
            }
          </label>
        }
        @if (rangeError() || error()) {
          <p class="error-text" role="alert">{{ rangeError() || error() }}</p>
        }
      </form>
      @if (viewing()) {
        @if (config().editable !== false) {
          <button modal-footer type="button" class="primary" (click)="viewing.set(false)">
            <app-icon name="edit" />Sửa
          </button>
        }
      } @else {
        <button modal-footer type="submit" form="catalog-form" class="primary" [disabled]="busy() || !complete() || !!rangeError()">
          <app-icon name="save" />Lưu
        </button>
      }
      <button modal-footer type="button" (click)="closed.emit()"><app-icon name="close" />Đóng</button>
    </app-modal>
  `,
})
export class CatalogModal implements OnInit {
  readonly config = input.required<CatalogConfig>();
  readonly source = input.required<string>();
  /** Mục đang xem hoặc sửa; null là thêm mới. */
  readonly item = input<Row | null>(null);
  readonly readOnly = input(false);
  readonly saved = output<void>();
  readonly closed = output<void>();

  private readonly api = inject(AdminApi);
  protected readonly options = signal<Partial<Record<string, CatalogOption[]>>>({});
  protected readonly viewing = signal(false);
  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected readonly title = computed(() => {
    const action = !this.item() ? 'Thêm' : this.viewing() ? 'Chi tiết' : 'Cập nhật';
    return `${action} ${this.config().itemName}`;
  });
  protected model: Record<string, unknown> = {};

  ngOnInit(): void {
    const item = this.item();
    this.viewing.set(this.readOnly());
    this.model = Object.fromEntries(this.config().fields.map((field) => [field.key, item?.[field.key] ?? null]));
    void this.loadOptions();
  }

  protected complete(): boolean {
    return this.config().fields.every((field) => this.model[field.key] !== null && this.model[field.key] !== '');
  }

  /** Báo rõ ô số nằm ngoài khoảng cho phép, thay vì chờ máy chủ từ chối chung chung. */
  protected rangeError(): string {
    for (const field of this.config().fields) {
      const value = this.model[field.key];
      if (field.type !== 'number' || value === null || value === '') {
        continue;
      }
      const number = Number(value);
      if ((field.min !== undefined && number < field.min) || (field.max !== undefined && number > field.max)) {
        return `${field.label} phải từ ${field.min ?? '...'} đến ${field.max ?? '...'}`;
      }
    }
    return '';
  }

  protected async save(): Promise<void> {
    if (this.viewing() || !this.complete() || this.rangeError()) {
      return;
    }
    this.busy.set(true);
    this.error.set('');
    try {
      await this.api.saveCatalog(this.source(), this.model, this.item()?.['id'] as number | undefined);
      this.saved.emit();
    } catch (error) {
      this.error.set(errorMessage(error));
    } finally {
      this.busy.set(false);
    }
  }

  private async loadOptions(): Promise<void> {
    try {
      for (const field of this.config().fields) {
        if (field.options) {
          const loaded = await field.options(this.api);
          this.options.update((current) => ({ ...current, [field.key]: loaded }));
        }
      }
    } catch (error) {
      this.error.set(errorMessage(error));
    }
  }
}
