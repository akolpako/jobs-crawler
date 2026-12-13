import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Formats } from '../../i18n/i18n';
import { DayField } from './day-field';

const TODAY = '2026-12-10';

describe('Formats.parseDay', () => {
  it.each([
    ['en-GB', 'today', '2026-12-10'],
    ['en-GB', ' Yesterday ', '2026-12-09'],
    ['en-GB', '9 Dec', '2026-12-09'],
    ['en-GB', '3 november', '2026-11-03'],
    ['en-GB', '20 Dec', '2025-12-20'],
    ['en-GB', '4 Jan 2026', '2026-01-04'],
    ['en-GB', '9.12.', '2026-12-09'],
    ['en-GB', '2026-11-30', '2026-11-30'],
    ['de', 'heute', '2026-12-10'],
    ['de', 'gestern', '2026-12-09'],
    ['de', '9. Dez.', '2026-12-09'],
    ['de', '1. März', '2026-03-01'],
    ['ru', 'сегодня', '2026-12-10'],
    ['ru', 'Вчера', '2026-12-09'],
    ['ru', '9 дек.', '2026-12-09'],
    ['ru', '1 мая', '2026-05-01'],
    ['ru', '1 май', '2026-05-01'],
    ['ru', '10 дек. 2025 г.', '2025-12-10'],
    ['ru', '10 дек 2025', '2025-12-10'],
  ])('reads %s "%s" as %s', (locale, text, day) => {
    expect(new Formats(locale).parseDay(text, TODAY)).toBe(day);
  });

  it.each(['en-GB', 'de', 'ru'])('reads a day of an earlier year as %s writes it', (locale) => {
    const formats = new Formats(locale);

    expect(formats.parseDay(formats.date('2025-12-10'), TODAY)).toBe('2025-12-10');
  });

  it.each(['', 'soon', '31 Feb', '9 Xyz', '32.12.', '2026-02-30'])(
    'reads "%s" as no day',
    (text) => {
      expect(new Formats('en-GB').parseDay(text, TODAY)).toBeNull();
    },
  );
});

@Component({
  imports: [DayField],
  template: `<label>Day <app-day-field [(value)]="day" [today]="today" [min]="min()" /></label>`,
})
class Host {
  readonly day = signal('2026-12-08');
  readonly today = TODAY;
  readonly min = signal<string | undefined>(undefined);
}

describe('DayField', () => {
  function setUp() {
    const fixture = TestBed.createComponent(Host);
    fixture.detectChanges();
    const input: HTMLInputElement = fixture.nativeElement.querySelector('input');
    const type = (text: string) => {
      input.value = text;
      input.dispatchEvent(new Event('input'));
      fixture.detectChanges();
    };
    const leave = () => {
      input.dispatchEvent(new Event('blur'));
      fixture.detectChanges();
    };
    const problem = () => fixture.nativeElement.querySelector('.day-problem') as HTMLElement | null;
    return { fixture, input, type, leave, problem };
  }

  afterEach(() => vi.useRealTimers());

  it('shows the day as the app writes it, today as its placeholder', () => {
    const { input } = setUp();

    expect(input.value).toBe('8 Dec');
    expect(input.placeholder).toBe('10 Dec');
  });

  it('takes yesterday and writes it as a day once left', () => {
    const { fixture, input, type } = setUp();

    type('yesterday');
    input.dispatchEvent(new Event('blur'));
    fixture.detectChanges();

    expect(fixture.componentInstance.day()).toBe('2026-12-09');
    expect(input.value).toBe('9 Dec');
    expect(input.getAttribute('aria-invalid')).toBe('false');
  });

  it('marks a text that names no day and empties the value', () => {
    const { fixture, input, type } = setUp();

    type('next week');

    expect(fixture.componentInstance.day()).toBe('');
    expect(input.value).toBe('next week');
    expect(input.getAttribute('aria-invalid')).toBe('true');
  });

  it('refuses a day after today or before the first day taken', () => {
    const { fixture, input, type } = setUp();
    fixture.componentInstance.min.set('2026-12-05');
    fixture.detectChanges();

    type('4 Dec');

    expect(fixture.componentInstance.day()).toBe('');
    expect(input.getAttribute('aria-invalid')).toBe('true');
  });

  it('takes again a day refused before once the first day taken moves before it', () => {
    const { fixture, input, type } = setUp();
    fixture.componentInstance.min.set('2026-12-05');
    fixture.detectChanges();
    type('4 Dec');

    fixture.componentInstance.min.set('2026-12-01');
    fixture.detectChanges();

    expect(fixture.componentInstance.day()).toBe('2026-12-04');
    expect(input.value).toBe('4 Dec');
    expect(input.getAttribute('aria-invalid')).toBe('false');
  });

  it('says under the field why its text names no day once the field is left', () => {
    const { input, type, leave, problem } = setUp();

    type('31 Feb');
    leave();

    expect(problem()?.textContent).toBe('Not a day. Write it as 10 Dec, today or yesterday.');
    expect(input.getAttribute('aria-describedby')).toBe(problem()?.id);
  });

  it('names the days taken when the day lies outside them', () => {
    const { fixture, type, leave, problem } = setUp();
    fixture.componentInstance.min.set('2026-12-05');
    fixture.detectChanges();

    type('1 Dec');
    leave();

    expect(problem()?.textContent).toBe('Pick a day from 5 Dec to 10 Dec.');
  });

  it('says what is wrong once typing pauses, and nothing for a day taken', () => {
    vi.useFakeTimers();
    const { fixture, input, type, problem } = setUp();

    type('abc');
    const whileTyping = problem();
    vi.advanceTimersByTime(800);
    fixture.detectChanges();
    const afterPause = problem()?.textContent;
    type('9 Dec');

    expect(whileTyping).toBeNull();
    expect(afterPause).toBe('Not a day. Write it as 10 Dec, today or yesterday.');
    expect(problem()).toBeNull();
    expect(input.hasAttribute('aria-describedby')).toBe(false);
  });

  it('keeps the message out of the name the label gives the field', () => {
    const { input, type, leave, problem } = setUp();

    type('abc');
    leave();

    expect(problem()?.getAttribute('aria-hidden')).toBe('true');
    expect(input.closest('label')).not.toBeNull();
  });
});
