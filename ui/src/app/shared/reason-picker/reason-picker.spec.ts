import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ReasonPicker } from './reason-picker';

describe('ReasonPicker', () => {
  let fixture: ComponentFixture<ReasonPicker>;
  let chosen: string[];
  let cancelled: number;

  beforeEach(() => {
    fixture = TestBed.createComponent(ReasonPicker);
    fixture.componentRef.setInput('reasons', [
      { key: 'consulting', label: 'Consulting' },
      { key: 'other', label: 'Other' },
    ]);
    chosen = [];
    cancelled = 0;
    fixture.componentInstance.chosen.subscribe((key) => chosen.push(key));
    fixture.componentInstance.cancelled.subscribe(() => cancelled++);
    fixture.detectChanges();
  });

  function press(
    key: string,
    init: KeyboardEventInit = {},
    target: EventTarget = document.body,
  ): void {
    target.dispatchEvent(new KeyboardEvent('keydown', { key, bubbles: true, ...init }));
  }

  it('numbers the reasons from the settings', () => {
    const labels = [...fixture.nativeElement.querySelectorAll('button')].map((b: Element) =>
      b.textContent?.replace(/\s+/g, ' ').trim(),
    );
    expect(labels).toEqual(['1 Consulting', '2 Other', 'Esc Cancel']);
  });

  it('chooses a reason by its number or a click', () => {
    press('2');
    fixture.nativeElement.querySelector('button').click();

    expect(chosen).toEqual(['other', 'consulting']);
  });

  it('cancels with Esc', () => {
    press('Escape');

    expect(cancelled).toBe(1);
  });

  it('ignores numbers without a reason, with modifiers and inside inputs', () => {
    const input = document.createElement('input');
    document.body.append(input);

    press('3');
    press('1', { metaKey: true });
    press('1', {}, input);

    expect(chosen).toEqual([]);
    input.remove();
  });
});
