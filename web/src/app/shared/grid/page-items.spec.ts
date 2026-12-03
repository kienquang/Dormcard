import { pageItems } from './page-items';

describe('pageItems', () => {
  it('should_list_every_page_when_there_are_few', () => {
    expect(pageItems(1, 5)).toEqual([1, 2, 3, 4, 5]);
  });

  it('should_return_nothing_when_there_are_no_pages', () => {
    expect(pageItems(1, 0)).toEqual([]);
  });

  it('should_collapse_the_tail_when_on_the_first_page', () => {
    expect(pageItems(1, 20)).toEqual([1, 2, 3, 'gap-end', 20]);
  });

  it('should_collapse_the_head_when_on_the_last_page', () => {
    expect(pageItems(20, 20)).toEqual([1, 'gap-start', 18, 19, 20]);
  });

  it('should_collapse_both_sides_when_in_the_middle', () => {
    expect(pageItems(10, 20)).toEqual([1, 'gap-start', 8, 9, 10, 11, 12, 'gap-end', 20]);
  });

  it('should_not_add_a_gap_when_the_window_touches_the_ends', () => {
    expect(pageItems(4, 10)).toEqual([1, 2, 3, 4, 5, 6, 'gap-end', 10]);
  });
});
