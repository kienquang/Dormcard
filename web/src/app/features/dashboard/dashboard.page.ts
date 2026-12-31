import { HttpClient } from '@angular/common/http';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AgCharts } from 'ag-charts-angular';
import { AgChartOptions } from 'ag-charts-community';
import { firstValueFrom } from 'rxjs';

import { errorMessage } from '../../core/error-messages';
import { SERVICE_LABELS, labelOf } from '../../core/labels';
import { Page, Room, Summary, Transaction } from '../../core/models';
import { MoneyPipe } from '../../core/money.pipe';
import { ToastService } from '../../core/toast.service';
import { PageHeader } from '../../layout/page-header';
import { AppGrid } from '../../shared/grid/app-grid';
import { Row } from '../../shared/grid/grid-columns';
import { TRANSACTION_COLUMNS } from '../list/columns';
import { buildingUsage, dailyAccess, dailyMoney } from './chart-data';

const PAYMENT = 2;
const RECENT_COUNT = 8;
const RED = '#c8102e';
const PINK = '#f2a3ae';
const DARK = '#6e0516';
/** Các sắc đỏ phân biệt được cho tối đa năm dịch vụ. */
const SLICES = [DARK, RED, '#e5606f', PINK, '#f9d0d6'];

interface ServiceTotal {
  service: string;
  total: number;
}

interface AccessEvent {
  result: number;
  timestamp: number;
}

interface ChartCard {
  title: string;
  hint: string;
  options: AgChartOptions;
}

/** Tổng tiền thanh toán theo dịch vụ (bỏ giao dịch nạp ví). */
export function totalsByService(transactions: Transaction[]): ServiceTotal[] {
  const totals = new Map<number, number>();
  for (const txn of transactions.filter((item) => item.type === PAYMENT)) {
    totals.set(txn.serviceCode, (totals.get(txn.serviceCode) ?? 0) + txn.amount);
  }
  return [...totals.entries()]
    .sort(([a], [b]) => a - b)
    .map(([code, total]) => ({ service: labelOf(SERVICE_LABELS, String(code)), total }));
}

/** [trường, tên hiển thị, màu] của từng đường hoặc cột. */
type SeriesSpec = [string, string, string];

function chart(options: object): AgChartOptions {
  return {
    background: { visible: false },
    overlays: { noData: { text: 'Chưa có dữ liệu' } },
    ...options,
  } as AgChartOptions;
}

/** Vòng khuyên: tỉ trọng từng phần trong tổng. */
function donutChart(data: object[], nameKey: string, valueKey: string): AgChartOptions {
  return chart({
    data,
    series: [
      {
        type: 'donut',
        angleKey: valueKey,
        legendItemKey: nameKey,
        calloutLabelKey: nameKey,
        innerRadiusRatio: 0.62,
        fills: SLICES,
        strokes: SLICES,
      },
    ],
    legend: { position: 'right' },
  });
}

/** Đường: so sánh xu hướng của vài đại lượng theo ngày. */
function lineChart(data: object[], xKey: string, series: SeriesSpec[]): AgChartOptions {
  return chart({
    data,
    series: series.map(([yKey, yName, color]) => ({
      type: 'line',
      xKey,
      yKey,
      yName,
      stroke: color,
      strokeWidth: 3,
      marker: { fill: color, stroke: color, size: 8 },
    })),
    legend: { position: 'bottom' },
  });
}

/** Miền chồng: tổng theo ngày và phần của từng loại. */
function areaChart(data: object[], xKey: string, series: SeriesSpec[]): AgChartOptions {
  return chart({
    data,
    series: series.map(([yKey, yName, color]) => ({
      type: 'area',
      xKey,
      yKey,
      yName,
      stacked: true,
      fill: color,
      stroke: color,
      fillOpacity: 0.75,
    })),
    legend: { position: 'bottom' },
  });
}

/** Thanh ngang chồng: so sức chứa giữa các tòa, nhãn tòa đọc dễ khi có nhiều tòa. */
function horizontalBarChart(data: object[], xKey: string, series: SeriesSpec[]): AgChartOptions {
  return chart({
    data,
    series: series.map(([yKey, yName, fill]) => ({
      type: 'bar',
      direction: 'horizontal',
      xKey,
      yKey,
      yName,
      fill,
      stacked: true,
    })),
    legend: { position: 'bottom' },
  });
}

@Component({
  selector: 'app-dashboard',
  imports: [PageHeader, RouterLink, MoneyPipe, AgCharts, AppGrid],
  template: `
    <div class="page">
      <app-page-header title="Tổng quan">
        <button type="button" (click)="load()">Tải lại</button>
      </app-page-header>
      <main class="view">
        @if (summary(); as s) {
          <div class="kpi-grid dashboard-kpi">
            <a class="kpi link-card" routerLink="/admin/students"><span class="kpi-label">Sinh viên</span><strong>{{ s.students }}</strong></a>
            <a class="kpi link-card ok" routerLink="/admin/students"><span class="kpi-label">Thẻ đang hoạt động</span><strong>{{ s.activeCards }}</strong></a>
            <a class="kpi link-card" routerLink="/admin/students"><span class="kpi-label">Tổng số dư trên thẻ</span><strong>{{ s.totalBalance | money }}</strong></a>
            <a class="kpi link-card" routerLink="/admin/invoices"><span class="kpi-label">Khoản thu chưa thanh toán</span><strong>{{ s.unpaidInvoices }}</strong></a>
            <a class="kpi link-card warn" routerLink="/admin/access-logs"><span class="kpi-label">Vi phạm giới nghiêm trong tháng</span><strong>{{ s.curfewViolationsThisMonth }}</strong></a>
            <a class="kpi link-card warn" routerLink="/admin/alerts"><span class="kpi-label">Cảnh báo chưa xử lý</span><strong>{{ s.openAlerts }}</strong></a>
          </div>
        }
        <div class="chart-grid">
          @for (card of charts(); track card.title) {
            <section class="card">
              <h2>{{ card.title }}</h2>
              <p class="hint">{{ card.hint }}</p>
              <ag-charts class="chart" [options]="card.options" />
            </section>
          }
        </div>
        <div class="card">
          <h2>Giao dịch gần đây</h2>
          <app-grid [rowData]="recent()" [columnDefs]="columns" [pagination]="false" />
        </div>
      </main>
    </div>
  `,
})
export class DashboardPage implements OnInit {
  private readonly http = inject(HttpClient);
  private readonly toast = inject(ToastService);
  protected readonly columns = TRANSACTION_COLUMNS;
  protected readonly summary = signal<Summary | null>(null);
  private readonly transactions = signal<Transaction[]>([]);
  private readonly access = signal<AccessEvent[]>([]);
  private readonly rooms = signal<Room[]>([]);
  protected readonly recent = computed(() => this.transactions().slice(0, RECENT_COUNT) as unknown as Row[]);
  protected readonly charts = computed<ChartCard[]>(() => [
    {
      title: 'Cơ cấu thanh toán',
      hint: 'Tỉ trọng từng dịch vụ trong 100 giao dịch gần nhất',
      options: donutChart(totalsByService(this.transactions()), 'service', 'total'),
    },
    {
      title: 'Nạp và chi tiêu 7 ngày',
      hint: 'Số tiền (đồng) theo ngày',
      options: lineChart(dailyMoney(this.transactions()), 'day', [
        ['topup', 'Nạp tiền', DARK],
        ['spend', 'Chi tiêu', '#e5606f'],
      ]),
    },
    {
      title: 'Ra vào 7 ngày',
      hint: 'Số lượt qua cổng theo ngày',
      options: areaChart(dailyAccess(this.access()), 'day', [
        ['valid', 'Hợp lệ', PINK],
        ['violation', 'Vi phạm giới nghiêm', RED],
      ]),
    },
    {
      title: 'Sức chứa theo tòa nhà',
      hint: 'Số chỗ đang ở và còn trống',
      options: horizontalBarChart(buildingUsage(this.rooms()), 'building', [
        ['occupied', 'Đang ở', RED],
        ['free', 'Còn trống', PINK],
      ]),
    },
  ]);

  ngOnInit(): void {
    void this.load();
  }

  protected async load(): Promise<void> {
    try {
      const [summary, transactions, access, rooms] = await Promise.all([
        firstValueFrom(this.http.get<Summary>('/api/reports/summary')),
        firstValueFrom(this.http.get<Page<Transaction>>('/api/transactions?size=100')),
        firstValueFrom(this.http.get<Page<AccessEvent>>('/api/access-logs?size=100')),
        firstValueFrom(this.http.get<Room[]>('/api/rooms')),
      ]);
      this.summary.set(summary);
      this.transactions.set(transactions.items);
      this.access.set(access.items);
      this.rooms.set(rooms);
    } catch (error) {
      this.toast.error(errorMessage(error));
    }
  }
}
