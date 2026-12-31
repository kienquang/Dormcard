import { HttpErrorResponse } from '@angular/common/http';

import { AdminApi } from '../../core/admin.api';
import { SimulatorOutcome } from '../../core/models';
import { toChipPhoto } from './photo';

type ChipPhotoApi = Pick<AdminApi, 'photo' | 'writeCardPhoto'>;

async function sameBytes(first: Blob, second: Blob): Promise<boolean> {
  const [a, b] = await Promise.all([first.arrayBuffer(), second.arrayBuffer()]);
  const right = new Uint8Array(b);
  return a.byteLength === b.byteLength && new Uint8Array(a).every((value, index) => value === right[index]);
}

/** Thu nhỏ ảnh hồ sơ cho vừa chip rồi ghi xuống thẻ. */
export async function writeChipPhoto(api: ChipPhotoApi, cardId: string, photo: Blob): Promise<SimulatorOutcome> {
  return api.writeCardPhoto(cardId, await toChipPhoto(photo));
}

/**
 * Thẻ chưa có ảnh hoặc giữ ảnh khác ảnh hồ sơ thì ghi lại. Trả về ảnh vừa ghi, null nếu không phải ghi
 * (thẻ đã đúng hoặc sinh viên chưa có ảnh).
 */
export async function syncChipPhoto(
  api: ChipPhotoApi,
  cardId: string,
  studentId: number,
  onCard: Blob | null,
): Promise<Blob | null> {
  let stored: Blob;
  try {
    stored = await api.photo(`/api/students/${studentId}/photo`);
  } catch (error) {
    if (error instanceof HttpErrorResponse && error.status === 404) {
      return null;
    }
    throw error;
  }
  const wanted = await toChipPhoto(stored);
  if (onCard && (await sameBytes(onCard, wanted))) {
    return null;
  }
  const outcome = await api.writeCardPhoto(cardId, wanted);
  if (!outcome.ok) {
    throw new Error(outcome.message);
  }
  return wanted;
}
