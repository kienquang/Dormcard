import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { StudentHomePage } from './student-home.page';

describe('student portal', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
  });

  const settle = () => new Promise((resolve) => setTimeout(resolve));

  it('should_load_only_the_signed_in_students_data', async () => {
    const fixture = TestBed.createComponent(StudentHomePage);
    const server = TestBed.inject(HttpTestingController);
    fixture.detectChanges();

    server.expectOne('/api/me/profile').flush({
      id: 7, studentCode: 'SV7', fullName: 'Nguyễn Văn Thử', dateOfBirth: '2004-10-16', className: 'CT7C',
      roomId: 1, roomCode: '101', buildingCode: 'A1', contractEnd: '2099-06-30',
    });
    await settle();
    fixture.detectChanges();
    await settle();

    // Không có yêu cầu nào mang mã sinh viên: máy chủ tự xác định.
    // Hai khối cần danh sách thẻ: tự phục vụ và tổng quan.
    const cardRequests = server.match('/api/me/cards');
    expect(cardRequests.length).toBe(2);
    cardRequests.forEach((request) => request.flush([{ cardId: 'AA', state: 1, balance: 51500, blacklisted: false }]));
    server.expectOne('/api/me/topup-orders').flush([]);
    server.expectOne('/api/me/requests').flush([]);
    server.expectOne('/api/me/transactions?size=100').flush({ items: [], total: 0 });
    server.expectOne('/api/me/invoices').flush([{ period: '2026-11', kind: 'ELECTRIC', amount: 31500, paid: false }]);
    server.expectOne('/api/me/access-logs?size=100').flush({ items: [], total: 0 });
    server.expectOne('/api/me/notices').flush([{ period: '2026-11', sentAt: '2026-12-03T08:00:00Z' }]);
    await settle();
    fixture.detectChanges();

    const text: string = fixture.nativeElement.textContent;
    for (const part of ['Nguyễn Văn Thử', 'A1-101', '51.500', '31.500', 'phiếu báo thu kỳ 11/2026']) {
      expect(text).toContain(part);
    }

    // Mỗi mục của hồ sơ hiện riêng: bấm mục để xem nội dung.
    const open = (label: string) => {
      const button = [...fixture.nativeElement.querySelectorAll('.profile-nav button')].find(
        (item) => (item as HTMLElement).textContent?.trim() === label,
      ) as HTMLElement;
      button.click();
      fixture.detectChanges();
      return fixture.nativeElement.querySelector('.profile-panel').textContent as string;
    };
    expect(open('Lịch sử giao dịch')).toContain('Chưa có giao dịch');
    expect(open('Lịch sử ra vào')).toContain('Chưa có lượt ra vào');
    expect(open('Thông tin cá nhân')).toContain('Nguyễn Văn Thử');
    expect(open('Thẻ')).toContain('AA');
    expect(open('Báo mất thẻ')).toContain('Báo mất thì thẻ bị chặn ngay');
    expect(open('Nạp tiền')).toContain('Chưa có lệnh nạp nào');
    server.verify();
  });
});
