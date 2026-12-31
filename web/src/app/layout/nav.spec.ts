import { ADMIN_NAV, CASHIER_NAV, MANAGER_NAV, NavEntry, groupOf, isGroup } from './nav';

const linksOf = (nav: NavEntry[]) =>
  nav.flatMap((entry) => (isGroup(entry) ? entry.children : [entry])).map((item) => item.link);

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

    expect(new Set(links).size).toBe(21);
    expect(links.length).toBe(21);
  });

  it('should_keep_manager_and_cashier_menus_inside_the_admin_menu', () => {
    const adminLinks = new Set(linksOf(ADMIN_NAV));

    expect(linksOf(MANAGER_NAV).every((link) => adminLinks.has(link))).toBeTrue();
    expect(linksOf(CASHIER_NAV).every((link) => adminLinks.has(link))).toBeTrue();
  });

  it('should_not_show_accounts_or_card_screens_to_manager_or_cashier', () => {
    const staffLinks = [...linksOf(MANAGER_NAV), ...linksOf(CASHIER_NAV)];

    expect(staffLinks).not.toContain('/admin/users');
    expect(staffLinks).not.toContain('/admin/card-stock');
  });
});
