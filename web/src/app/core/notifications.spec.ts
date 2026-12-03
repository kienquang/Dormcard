import { pendingNotices } from './notifications.service';
import { SupportRequest, TopupOrder } from './self-service';

const request = (status: string): SupportRequest => ({
  id: 1, studentId: 1, studentCode: 'SV1', fullName: 'A', type: 'UNLOCK_PIN', note: 'x', status, response: null,
  createdAt: '2026-12-03T00:00:00Z',
});

const order = (status: string): TopupOrder => ({
  id: 2, studentId: 1, studentCode: 'SV1', fullName: 'A', amount: 50000, status, appliedCard: null, sourceCard: null,
  createdAt: '2026-12-03T00:00:00Z',
});

describe('admin notifications', () => {
  it('should_list_work_that_still_needs_the_admin', () => {
    const notices = pendingNotices([order('WAITING_PAYMENT'), order('APPLYING')], [request('PENDING'), request('APPROVED')]);

    expect(notices.map((notice) => notice.tab)).toEqual(['requests', 'requests', 'orders', 'orders']);
  });

  it('should_skip_work_that_is_finished_or_waiting_for_the_student_to_scan', () => {
    const notices = pendingNotices(
      [order('PAID'), order('APPLIED'), order('CANCELLED')],
      [request('DONE'), request('REJECTED')],
    );

    expect(notices).toEqual([]);
  });
});
