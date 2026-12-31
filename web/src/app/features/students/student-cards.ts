import { Card } from '../../core/models';
import { isoDay } from '../../shared/filter/filters';
import { Row, Tone } from '../../shared/grid/grid-columns';

const BLANK = 0;
const LOCKED = 2;
const TERMINATED = 3;

/** Tình trạng thẻ của một sinh viên, theo đúng thứ tự cổng kiểm tra: hủy, bị chặn, khóa, hết hạn. */
export type CardStatus = 'none' | 'active' | 'locked' | 'blocked' | 'expired' | 'terminated';

export const CARD_STATUS_LABELS: Record<CardStatus, string> = {
  none: 'Chưa có thẻ',
  active: 'Đang hoạt động',
  locked: 'Đang bị khóa',
  blocked: 'Bị chặn (báo mất)',
  expired: 'Ngừng hoạt động (hết hạn hợp đồng)',
  terminated: 'Đã hủy',
};

/** Vị trí theo lượt quẹt cổng gần nhất của thẻ: vào là đang ở trong ký túc xá, ra là đang ở ngoài. */
export type Presence = 'inside' | 'outside' | 'unknown';

export const PRESENCE_LABELS: Record<Presence, string> = {
  inside: 'Đang ở trong KTX',
  outside: 'Đang ở ngoài',
  unknown: 'Chưa có lượt quẹt',
};

const DIRECTION_ENTER = 1;
const DIRECTION_EXIT = 2;

export function presenceOf(direction: number | null | undefined): Presence {
  if (direction === DIRECTION_ENTER) {
    return 'inside';
  }
  return direction === DIRECTION_EXIT ? 'outside' : 'unknown';
}

export function presenceTone(presence: string): Tone {
  return presence === 'inside' ? 'ok' : 'off';
}

/** Lượt quẹt mới nhất của một thẻ (API /api/access-logs/presence). */
export interface CardPresence {
  cardId: string;
  direction: number;
  timestamp: number;
}

/** Chỉ cấp thẻ cho sinh viên chưa có thẻ hoặc thẻ cũ đã hủy; thẻ hoạt động, khóa, bị chặn hay hết hạn thì không. */
export function canIssueCard(status: string): boolean {
  return status === 'none' || status === 'terminated';
}

export function cardStatusTone(status: string): Tone {
  if (status === 'active') {
    return 'ok';
  }
  return status === 'none' || status === 'terminated' ? 'off' : 'warn';
}

/**
 * Thẻ để hiện cho sinh viên: thẻ còn dùng, không có thì thẻ đã hủy mới nhất (cards xếp mới trước).
 * Thẻ trắng (đang phát hành dở) coi như chưa có thẻ.
 */
export function pickCard(cards: Card[]): Card | null {
  const issued = cards.filter((card) => card.state !== BLANK);
  return issued.find((card) => card.state !== TERMINATED) ?? issued[0] ?? null;
}

export function cardStatusOf(card: Card | null, contractEnd: string, today = isoDay(new Date())): CardStatus {
  if (!card) {
    return 'none';
  }
  if (card.state === TERMINATED) {
    return 'terminated';
  }
  if (card.blacklisted) {
    return 'blocked';
  }
  if (card.state === LOCKED) {
    return 'locked';
  }
  return contractEnd < today ? 'expired' : 'active';
}

/** Gắn vị trí vào/ra theo mã thẻ của từng dòng; sinh viên chưa có thẻ hoặc chưa quẹt thì là unknown. */
export function withPresence(students: Row[], presences: CardPresence[]): Row[] {
  const byCard = new Map(presences.map((item) => [item.cardId, item]));
  return students.map((student) => {
    const latest = byCard.get(String(student['cardId']));
    return { ...student, presence: presenceOf(latest?.direction), presenceAt: latest?.timestamp ?? null };
  });
}

/** Gắn thông tin thẻ vào từng dòng sinh viên để hiện cột và lọc theo thẻ. */
export function withCards(students: Row[], cards: Card[], today = isoDay(new Date())): Row[] {
  const byStudent = new Map<number, Card[]>();
  for (const card of cards) {
    byStudent.set(card.studentId, [...(byStudent.get(card.studentId) ?? []), card]);
  }
  return students.map((student) => {
    const card = pickCard(byStudent.get(Number(student['id'])) ?? []);
    return {
      ...student,
      cardId: card?.cardId ?? null,
      cardStatus: cardStatusOf(card, String(student['contractEnd']), today),
      cardBalance: card?.balance ?? null,
      needsReconciliation: card?.needsReconciliation ?? false,
    };
  });
}
