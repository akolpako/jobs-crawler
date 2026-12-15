import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { IconButton, IconButtonIcon } from './icon-button';
import { tipOf } from '../tip/tip-testing';

@Component({
  imports: [IconButton],
  template: `<app-icon-button
    [icon]="icon()"
    label="Remove spelling 8005 Zürich"
    [hint]="hint()"
    [busy]="busy()"
    (click)="clicks = clicks + 1"
  />`,
})
class Host {
  readonly icon = signal<IconButtonIcon>('remove');
  readonly hint = signal<string | null>(null);
  readonly busy = signal(false);
  clicks = 0;
}

describe('IconButton', () => {
  async function render(icon: IconButtonIcon, hint: string | null = null) {
    const fixture = TestBed.createComponent(Host);
    fixture.componentInstance.icon.set(icon);
    fixture.componentInstance.hint.set(hint);
    await fixture.whenStable();
    const button = (fixture.nativeElement as HTMLElement).querySelector('button')!;
    return { fixture, button };
  }

  it('is a plain button named by its label, with the label in its bubble', async () => {
    const { button } = await render('edit');

    expect(button.type).toBe('button');
    expect(button.getAttribute('aria-label')).toBe('Remove spelling 8005 Zürich');
    expect(button.hasAttribute('aria-description')).toBe(false);
    expect(tipOf(button)).toBe('Remove spelling 8005 Zürich');
    expect(button.querySelector('svg[aria-hidden=true]')).not.toBeNull();
    expect(button.classList.contains('remove')).toBe(false);
  });

  it('shows the hint in its bubble and keeps the label as the name', async () => {
    const { button } = await render('remove', 'Remove: its vacancies become unrecognised again');

    expect(button.getAttribute('aria-description')).toBe(
      'Remove: its vacancies become unrecognised again',
    );
    expect(button.getAttribute('aria-label')).toBe('Remove spelling 8005 Zürich');
    expect(button.classList.contains('remove')).toBe(true);
  });

  it('draws a pencil for edit and a bin for remove', async () => {
    const pencil = (await render('edit')).button.querySelectorAll('path').length;
    const bin = (await render('remove')).button.querySelectorAll('path').length;

    expect([pencil, bin]).toEqual([2, 1]);
  });

  it('passes the click on', async () => {
    const { fixture, button } = await render('remove');

    button.click();

    expect(fixture.componentInstance.clicks).toBe(1);
  });

  it('takes no click while busy, and keeps the focus', async () => {
    const { fixture, button } = await render('remove');
    button.focus();
    fixture.componentInstance.busy.set(true);
    await fixture.whenStable();

    button.click();

    expect(button.disabled).toBe(false);
    expect(button.getAttribute('aria-disabled')).toBe('true');
    expect(button.getAttribute('aria-busy')).toBe('true');
    expect(document.activeElement).toBe(button);
    expect(fixture.componentInstance.clicks).toBe(0);
  });
});
