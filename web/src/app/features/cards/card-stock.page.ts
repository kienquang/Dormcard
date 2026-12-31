import { Component, OnInit, inject, signal } from '@angular/core';

import { AdminApi } from '../../core/admin.api';
import { errorMessage } from '../../core/error-messages';
import { SimulatorOutcome } from '../../core/models';
import { ToastService } from '../../core/toast.service';
import { PageHeader } from '../../layout/page-header';

/**
 * Bước 1 của cấp thẻ hàng loạt: ghi chip thẻ trắng vào kho, chưa gán cho sinh viên nào. Bước 2 (gán thẻ trong kho cho
 * sinh viên đã tick) làm ở màn Sinh viên và không cần đầu đọc.
 */
@Component({
  selector: 'app-card-stock-page',
  imports: [PageHeader],
  template: `
    <div class="page">
      <app-page-header title="Kho thẻ" />
      <main class="view">
        <div class="card">
          <h2>Thẻ trong kho: {{ available() }}</h2>
          <p class="hint">
            Đặt một thẻ trắng vào đầu đọc rồi bấm <b>Ghi chip vào kho</b>; lặp lại cho từng thẻ. Sau đó gán thẻ cho
            sinh viên hàng loạt ở màn <b>Sinh viên</b> (tick sinh viên, bấm Cấp thẻ từ kho).
          </p>
          <div class="toolbar">
            <button type="button" class="primary" [disabled]="busy()" (click)="writeOne()">Ghi chip vào kho</button>
          </div>
        </div>
      </main>
    </div>
  `,
})
export class CardStockPage implements OnInit {
  private readonly api = inject(AdminApi);
  private readonly toast = inject(ToastService);

  protected readonly available = signal(0);
  protected readonly busy = signal(false);

  ngOnInit(): void {
    void this.refresh();
  }

  protected async writeOne(): Promise<void> {
    this.busy.set(true);
    try {
      const outcome = (await this.api.post('/api/reader/stock', {})) as SimulatorOutcome;
      if (outcome.ok) {
        this.toast.show(outcome.message);
        await this.refresh();
      } else {
        this.toast.error(outcome.code ? `${outcome.message} (${outcome.code})` : outcome.message);
      }
    } catch (error) {
      this.toast.error(errorMessage(error));
    } finally {
      this.busy.set(false);
    }
  }

  private async refresh(): Promise<void> {
    try {
      this.available.set((await this.api.get<{ available: number }>('/api/card-stock')).available);
    } catch (error) {
      this.toast.error(errorMessage(error));
    }
  }
}
