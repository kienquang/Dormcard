import { Component, OnInit, computed, inject, signal, viewChild } from '@angular/core';

import { AdminApi } from '../../core/admin.api';
import { errorMessage } from '../../core/error-messages';
import { Student } from '../../core/models';
import { PageHeader } from '../../layout/page-header';
import { Icon } from '../../shared/ui/icon';
import { Modal } from '../../shared/ui/modal';
import { CardPrint } from '../students/card-print';
import { initialsOf, isExpired } from '../students/profile';
import { StudentOverview } from '../students/student-overview';
import { SelfService } from './self-service';

/** Cổng sinh viên: xem thông tin và tự gửi yêu cầu. Máy chủ xác định sinh viên theo tài khoản, trang không gửi mã sinh viên nào. */
@Component({
  selector: 'app-student-home-page',
  imports: [PageHeader, Icon, Modal, CardPrint, StudentOverview, SelfService],
  template: `
    <div class="page">
      <app-page-header title="Hồ sơ của tôi">
        <button type="button" (click)="reload()"><app-icon name="reload" />Tải lại</button>
        @if (student()) {
          <button type="button" (click)="showingCard.set(true)">Xem thẻ</button>
        }
      </app-page-header>
      <main class="view">
        @if (error()) {
          <p class="error-text" role="alert">{{ error() }}</p>
        }
        @if (student(); as s) {
          <div class="card profile-header">
            <div class="avatar avatar-empty" aria-hidden="true">{{ initials() }}</div>
            <div class="profile-heading">
              <h2>{{ s.fullName }}</h2>
              <p class="hint">
                Mã sinh viên: <b>{{ s.studentCode }}</b> · Lớp: <b>{{ s.className || 'Chưa có' }}</b> · Phòng:
                <b>{{ room() }}</b>
              </p>
              <div class="tags">
                <span class="chip" [class.ok]="!expired()" [class.warn]="expired()">
                  {{ expired() ? 'Hết hạn hợp đồng' : 'Đang hợp đồng' }}
                </span>
              </div>
            </div>
          </div>
          <app-self-service />
          <app-student-overview [student]="s" [own]="true" />
          <p class="hint">Thông tin sai thì liên hệ ban quản lý ký túc xá để sửa.</p>
        }
      </main>
    </div>
    @if (showingCard() && student(); as s) {
      <app-modal title="Thẻ của tôi" [wide]="true" (closed)="showingCard.set(false)">
        <app-card-print [student]="s" />
        <button modal-footer type="button" (click)="showingCard.set(false)"><app-icon name="close" />Đóng</button>
      </app-modal>
    }
  `,
})
export class StudentHomePage implements OnInit {
  private readonly api = inject(AdminApi);
  private readonly overview = viewChild(StudentOverview);
  private readonly selfService = viewChild(SelfService);

  protected readonly student = signal<Student | null>(null);
  protected readonly showingCard = signal(false);
  protected readonly error = signal('');
  protected readonly initials = computed(() => initialsOf(this.student()?.fullName ?? ''));
  protected readonly expired = computed(() => isExpired(this.student()?.contractEnd ?? ''));
  protected readonly room = computed(() => {
    const student = this.student();
    return student?.roomCode ? `${student.buildingCode}-${student.roomCode}` : 'Chưa xếp';
  });

  ngOnInit(): void {
    void this.load();
  }

  protected async reload(): Promise<void> {
    await this.load();
    await Promise.all([this.overview()?.reload(), this.selfService()?.load()]);
  }

  private async load(): Promise<void> {
    this.error.set('');
    try {
      this.student.set(await this.api.get<Student>('/api/me/profile'));
    } catch (error) {
      this.error.set(errorMessage(error));
    }
  }
}
