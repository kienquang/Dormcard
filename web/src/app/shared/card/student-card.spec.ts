import { TestBed } from '@angular/core/testing';

import { centerCrop } from './photo';
import { StudentCard } from './student-card';

describe('printable student card', () => {
  it('should_crop_a_landscape_photo_from_the_middle', () => {
    expect(centerCrop(800, 400)).toEqual({ x: 250, y: 0, width: 300, height: 400 });
  });

  it('should_crop_a_tall_photo_from_the_middle', () => {
    expect(centerCrop(300, 600)).toEqual({ x: 0, y: 100, width: 300, height: 400 });
  });

  it('should_print_basic_information_and_the_grouped_card_number', () => {
    const fixture = TestBed.createComponent(StudentCard);
    fixture.componentRef.setInput('student', {
      id: 1, studentCode: 'SV1', fullName: 'Nguyễn Văn Thử', dateOfBirth: '2004-10-16', className: 'CT7C',
      roomId: 1, roomCode: '101', buildingCode: 'A1', contractEnd: '2027-06-30',
    });
    fixture.componentRef.setInput('cardId', '95C7464444D3C810');
    fixture.detectChanges();

    const text: string = fixture.nativeElement.textContent;
    for (const part of ['Nguyễn Văn Thử', 'SV1', '16/10/2004', 'A1-101', '30/06/2027', '95C7 4644 44D3 C810']) {
      expect(text).toContain(part);
    }
  });
});
