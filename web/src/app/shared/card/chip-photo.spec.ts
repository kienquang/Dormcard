import { HttpErrorResponse } from '@angular/common/http';

import { syncChipPhoto } from './chip-photo';
import { toChipPhoto } from './photo';

describe('chip photo sync', () => {
  let stored: Blob;
  let writeCardPhoto: jasmine.Spy;

  beforeEach(async () => {
    const canvas = document.createElement('canvas');
    canvas.width = 300;
    canvas.height = 400;
    canvas.getContext('2d')!.fillRect(0, 0, 150, 400);
    stored = await new Promise<Blob>((resolve) => canvas.toBlob((blob) => resolve(blob!), 'image/jpeg'));
    writeCardPhoto = jasmine.createSpy('writeCardPhoto').and.resolveTo({ ok: true, message: '' });
  });

  const api = () => ({ photo: () => Promise.resolve(stored), writeCardPhoto });

  it('should_write_the_photo_when_the_card_has_none', async () => {
    const written = await syncChipPhoto(api(), 'CARD', 1, null);

    expect(written).not.toBeNull();
    expect(writeCardPhoto).toHaveBeenCalledOnceWith('CARD', written!);
  });

  it('should_not_write_when_the_card_already_holds_the_photo', async () => {
    const onCard = await toChipPhoto(stored);

    const written = await syncChipPhoto(api(), 'CARD', 1, onCard);

    expect(written).toBeNull();
    expect(writeCardPhoto).not.toHaveBeenCalled();
  });

  it('should_not_write_when_the_student_has_no_photo', async () => {
    const missing = { photo: () => Promise.reject(new HttpErrorResponse({ status: 404 })), writeCardPhoto };

    const written = await syncChipPhoto(missing, 'CARD', 1, null);

    expect(written).toBeNull();
    expect(writeCardPhoto).not.toHaveBeenCalled();
  });

  it('should_report_a_refusal_from_the_card', async () => {
    writeCardPhoto.and.resolveTo({ ok: false, message: 'refused' });

    await expectAsync(syncChipPhoto(api(), 'CARD', 1, null)).toBeRejectedWithError('refused');
  });
});
