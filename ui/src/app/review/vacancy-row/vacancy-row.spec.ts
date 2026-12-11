import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { ReviewRow } from '../../api/review';
import { row } from '../test-data';
import { Outcome, VacancyRow } from './vacancy-row';
import { tipOf } from '../../shared/tip/tip-testing';

@Component({
  imports: [VacancyRow],
  template: `<ol>
    <li
      app-vacancy-row
      [row]="row()"
      [current]="current()"
      [expanded]="expanded()"
      [outcome]="outcome()"
      [logo]="logo()"
      (picked)="selected = selected + 1"
      (undone)="undone = undone + 1"
    >
      <p class="projected">Short version</p>
    </li>
  </ol>`,
})
class Host {
  readonly row = signal<ReviewRow>(row());
  readonly current = signal(false);
  readonly expanded = signal(false);
  readonly outcome = signal<Outcome | null>(null);
  readonly logo = signal<string | null>(null);
  selected = 0;
  undone = 0;
}

const LONG_ROLE = 'Senior Software Engineer Java, Card Payments Settlement Core';
const LONG_REASON = 'Full-stack with a large frontend share in the requirements';

describe('VacancyRow', () => {
  function render(change?: (host: Host) => void) {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    const fixture = TestBed.createComponent(Host);
    change?.(fixture.componentInstance);
    fixture.detectChanges();
    const li: HTMLElement = fixture.nativeElement.querySelector('li');
    return { fixture, li };
  }

  it('shows the score instead of the avatar, the role, then company, city and date in one line', () => {
    const { li } = render();

    expect(li.querySelector('app-company-avatar')).toBeNull();
    expect(li.querySelector('app-score .score')?.classList).toContain('tile');
    expect(li.querySelector('app-score')?.textContent?.trim()).toBe('79');
    expect(li.querySelector('app-score .score')?.getAttribute('aria-description')).toBe(
      '+2 Lead scope, +3 Java, Spring, Kafka = 5, 79/100',
    );
    expect(li.querySelector('.role')?.textContent).toBe('Tech Lead Payments');
    expect(li.querySelector('.where')?.textContent).toBe('Halden Pay AG, Zurich\u00a0· 13 Nov');
  });

  it('counts pluses, minuses and the marks of the criteria at the right edge, with the red flag', () => {
    const { li } = render((host) =>
      host.row.set(
        row({
          redFlags: [{ fact: 'Cut jobs', source: 'https://n.example', date: '2026-03' }],
          flags: [
            { key: 'language', label: 'Language', system: false, unclear: null },
            { key: 'quote_not_found', label: 'Quote not found', system: true, unclear: null },
          ],
        }),
      ),
    );

    expect(
      [...li.querySelectorAll('app-row-counts .cell')].map((cell) => cell.textContent?.trim()),
    ).toEqual(['+2', '', '?1', '']);
    expect(tipOf(li.querySelector('app-row-counts .mark')!)).toBe('Unclear: Language');
    expect(li.querySelector('app-row-counts .flag')?.classList).not.toContain('none');
  });

  it('shows a watch list row as a row of a band, without a watch pill', () => {
    const { li } = render((host) => host.row.set(row({ watched: true, companyWatched: true })));

    expect(li.querySelector('app-score')?.textContent).toContain('79');
    expect(li.querySelector('app-row-counts')).not.toBeNull();
    expect(li.querySelector('app-pill')).toBeNull();
  });

  it('says a hidden employer when the posting names none', () => {
    const { li } = render((host) => host.row.set(row({ company: null, city: null, places: [] })));

    expect(li.querySelector('.where')?.textContent).toBe('Hidden employer\u00a0· 13 Nov');
  });

  it('cuts a long role after two lines and keeps all of it for the bubble', () => {
    const { li } = render((host) => host.row.set(row({ role: LONG_ROLE })));
    const role = li.querySelector('.role') as HTMLElement;

    expect(role.textContent).toBe(LONG_ROLE);
    expect(role.hasAttribute('title')).toBe(false);
    expect(getComputedStyle(role).maxHeight).toBe('40px');
    expect(getComputedStyle(role).lineHeight).toBe('20px');
    expect(getComputedStyle(li.querySelector('.where') as HTMLElement).whiteSpace).toBe('nowrap');
  });

  it('is selected by a click anywhere on it, the role too, and never links away', () => {
    const { fixture, li } = render();

    (li.querySelector('.where') as HTMLElement).click();
    (li.querySelector('.role') as HTMLElement).click();
    expect(fixture.componentInstance.selected).toBe(2);
    expect(li.querySelector('a')).toBeNull();
  });

  it('shows the projected details only when current and expanded', () => {
    const { fixture, li } = render((host) => host.current.set(true));
    expect(li.classList).toContain('is-current');
    expect(li.querySelector('.projected')).toBeNull();

    fixture.componentInstance.expanded.set(true);
    fixture.detectChanges();
    expect(li.querySelector('.projected')?.textContent).toBe('Short version');
  });

  it('shows the outcome of a decided row and is selected by a click, to take the decision back', () => {
    const { fixture, li } = render((host) => {
      host.expanded.set(true);
      host.current.set(true);
      host.outcome.set({ text: 'Rejected: consulting.', tone: 'no' });
    });

    expect(li.classList).toContain('is-decided');
    expect(li.querySelector('.outcome .text')?.textContent).toBe('Rejected: consulting.');
    expect(li.querySelector('.projected')?.textContent).toBe('Short version');
    (li.querySelector('.head') as HTMLElement).click();
    expect(fixture.componentInstance.selected).toBe(1);
  });

  it('offers Undo on a decision that can be taken back', () => {
    const { fixture, li } = render((host) =>
      host.outcome.set({ text: 'Shortlisted.', tone: 'ok', undo: true }),
    );

    li.querySelector<HTMLButtonElement>('.outcome button')?.click();

    expect(fixture.componentInstance.undone).toBe(1);
    expect(fixture.componentInstance.selected).toBe(0);
  });

  it('offers Split instead of Undo on a merge', () => {
    const { fixture, li } = render((host) =>
      host.outcome.set({ text: 'Merged into one vacancy.', tone: 'ok', undo: true, split: true }),
    );

    const button = li.querySelector<HTMLButtonElement>('.outcome button')!;
    button.click();

    expect(button.textContent?.trim()).toBe('Split');
    expect(fixture.componentInstance.undone).toBe(1);
  });

  it('shows the reason and the day of a rejection on the right of a rejected row', () => {
    const { li } = render((host) =>
      host.row.set(
        row({
          rejection: {
            reason: 'minus_2',
            label: 'Consulting',
            at: '2026-11-21T09:00:00Z',
            prepared: false,
          },
        }),
      ),
    );

    expect(li.querySelector('app-score')).not.toBeNull();
    expect(li.querySelector('app-row-counts')).toBeNull();
    expect(li.querySelector('app-pill')?.textContent).toContain('Consulting');
    expect(li.querySelector('.date')?.textContent).toBe('21 Nov');
    expect(li.querySelector('.where')?.textContent).toBe('Halden Pay AG, Zurich');
  });

  it('keeps the role of a rejected row and puts a long reason whole into the bubble of its pill', () => {
    const { li } = render((host) =>
      host.row.set(
        row({
          rejection: {
            reason: 'other',
            label: LONG_REASON,
            at: '2026-11-21T09:00:00Z',
            prepared: false,
          },
        }),
      ),
    );

    expect(li.classList).toContain('rejected');
    expect(li.querySelector('.role')?.textContent).toBe('Tech Lead Payments');
    expect(li.querySelector('app-pill .text')?.textContent).toBe(LONG_REASON);
    expect(li.querySelector('app-pill .pill')?.getAttribute('aria-description')).toBe(
      `Rejected: ${LONG_REASON}`,
    );
  });

  it('shows the logo of the company in a row without a score', () => {
    const { li } = render((host) => {
      host.row.set(row({ score: null, group: null, breakdown: null }));
      host.logo.set('/api/companies/c1/logo');
    });

    expect(li.querySelector('app-company-avatar img')?.getAttribute('src')).toBe(
      '/api/companies/c1/logo',
    );
  });
});
