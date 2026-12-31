import { groupIssues } from './billing-preview';

describe('billing preview issues', () => {
  it('should_group_by_reason_and_list_each_room_once', () => {
    const groups = groupIssues([
      { roomCode: 'A1-102', kind: 'ELECTRIC', reason: 'NO_READING' },
      { roomCode: 'A1-101', kind: 'ELECTRIC', reason: 'NO_READING' },
      { roomCode: 'A1-101', kind: 'WATER', reason: 'NO_READING' },
      { roomCode: 'A1-103', kind: 'ROOM', reason: 'NO_ROOM_FEE' },
    ]);

    expect(groups.map((group) => group.rooms)).toEqual([['A1-101 (điện, nước)', 'A1-102 (điện)'], ['A1-103']]);
  });
});
