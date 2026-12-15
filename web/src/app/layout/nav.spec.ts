import { ADMIN_NAV, groupOf, isGroup } from './nav';

describe('side menu', () => {
  it('should_find_the_group_of_the_open_page', () => {
    expect(groupOf(ADMIN_NAV, '/admin/rooms')).toBe('Quản lý nội trú');
  });

  it('should_keep_the_group_open_on_a_child_page', () => {
    expect(groupOf(ADMIN_NAV, '/admin/students/5?x=1')).toBe('Quản lý nội trú');
  });

  it('should_have_no_group_for_a_top_level_page', () => {
    expect(groupOf(ADMIN_NAV, '/admin/dashboard')).toBeUndefined();
  });

  it('should_still_list_every_admin_screen_once', () => {
    const links = ADMIN_NAV.flatMap((entry) => (isGroup(entry) ? entry.children : [entry])).map((item) => item.link);

    expect(new Set(links).size).toBe(20);
    expect(links.length).toBe(20);
  });
});
