import { TestBed } from '@angular/core/testing';

import { PasswordInput } from './password-input';

describe('password input', () => {
  function create() {
    const fixture = TestBed.createComponent(PasswordInput);
    fixture.componentRef.setInput('name', 'password');
    fixture.componentRef.setInput('label', 'Mật khẩu');
    fixture.detectChanges();
    const element: HTMLElement = fixture.nativeElement;
    return { fixture, input: element.querySelector('input')!, toggle: element.querySelector('button')! };
  }

  it('should_hide_the_password_by_default', () => {
    expect(create().input.type).toBe('password');
  });

  it('should_show_then_hide_the_password_when_toggled', () => {
    const { fixture, input, toggle } = create();

    toggle.click();
    fixture.detectChanges();
    expect(input.type).toBe('text');

    toggle.click();
    fixture.detectChanges();
    expect(input.type).toBe('password');
  });

  it('should_report_typed_text_to_the_parent', () => {
    const { fixture, input } = create();

    input.value = 'bi-mat';
    input.dispatchEvent(new Event('input'));

    expect(fixture.componentInstance.value()).toBe('bi-mat');
  });

  it('should_not_submit_the_surrounding_form_from_the_toggle', () => {
    expect(create().toggle.type).toBe('button');
  });
});
