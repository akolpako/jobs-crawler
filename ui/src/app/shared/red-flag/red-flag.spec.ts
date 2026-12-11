import { TestBed } from '@angular/core/testing';
import { I18n } from '../../i18n/i18n';
import { RedFlag } from './red-flag';

describe('RedFlag', () => {
  function render(source: string | null, date = '2026-03-12'): HTMLElement {
    const fixture = TestBed.createComponent(RedFlag);
    fixture.componentRef.setInput('fact', 'Cut 200 jobs in March.');
    fixture.componentRef.setInput('source', source);
    fixture.componentRef.setInput('date', date);
    fixture.detectChanges();
    return fixture.nativeElement.querySelector('[role=note]');
  }

  /** The text as read, whatever the template's line breaks. */
  function text(note: HTMLElement): string {
    return (note.textContent ?? '')
      .replace(/\s+/g, ' ')
      .replace(/\(\s/g, '(')
      .replace(/\s([),])/g, '$1')
      .trim();
  }

  it('shows the fact with its source and date', () => {
    const note = render('https://news.example/cut');

    expect(text(note)).toBe('Cut 200 jobs in March. news.example, 12 Mar 2026');
    expect(note.getAttribute('aria-label')).toBe('Company red flag');
    expect(note.querySelector('a')?.getAttribute('href')).toBe('https://news.example/cut');
  });

  it('shows the date alone without a source', () => {
    const note = render(null);

    expect(note.querySelector('a')).toBeNull();
    expect(text(note)).toContain('March. 12 Mar 2026');
  });

  it('shows a month without a day', () => {
    expect(text(render(null, '2026-03'))).toContain('March. Mar 2026');
  });

  describe('in Russian', () => {
    beforeEach(() => TestBed.inject(I18n).use('ru'));

    afterEach(() => document.documentElement.setAttribute('lang', 'en'));

    it('says the date and the words in the language of the interface', () => {
      expect(text(render('https://news.example/cut'))).toBe(
        'Cut 200 jobs in March. news.example, 12 мар. 2026 г.',
      );
    });
  });
});
