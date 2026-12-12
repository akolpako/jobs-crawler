import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { CriteriaVersion } from '../../api/criteria';
import { StatusChange, VacancyDetail } from '../../api/vacancy';
import { company, detail } from '../../review/test-data';
import { PreparePane } from './prepare-pane';

const VERSION: CriteriaVersion = {
  version: 3,
  createdAt: '2026-11-15T10:00:00Z',
  hardRules: [],
  plus: [{ n: 1, text: 'Lead scope', weight: 3, label: null }],
  minus: [{ n: 2, text: 'Consulting', weight: -1, label: null }],
  notes: '',
  lowest: -1,
  highest: 3,
  bands: [{ key: 'yellow', label: 'Yellow', from: 50, to: 79 }],
};

const HISTORY: StatusChange[] = [
  { at: '2026-11-16T06:00:00Z', from: null, to: 'discovered', by: 'system', rules: [] },
  { at: '2026-11-18T09:00:00Z', from: 'new', to: 'shortlisted', by: 'user', rules: [] },
  { at: '2026-11-19T09:00:00Z', from: 'shortlisted', to: 'preparing', by: 'agent', rules: [] },
  { at: '2026-11-21T09:00:00Z', from: 'preparing', to: 'prepared', by: 'agent', rules: [] },
];
const DIR = '/Users/me/Documents/applications/Halden Pay';
const PREPARATION: VacancyDetail['preparation'] = {
  startedAt: '2026-11-19T09:00:00Z',
  notePath: `${DIR}/Halden Pay.md`,
  files: [
    { kind: 'cv', path: `${DIR}/CV_Andrea_Muster.pdf` },
    { kind: 'letter', path: `${DIR}/Motivationsschreiben_Andrea_Muster.pdf` },
  ],
};

const SHORTLISTED = detail({
  status: 'shortlisted',
  history: HISTORY.slice(0, 2),
  rating: {
    group: 'yellow',
    plus: [1],
    minus: [2],
    summary: 'Leads six engineers.',
    raw: 2,
    score: 75,
    plusFound: [],
    minusFound: [],
    minusQuotes: [{ n: 2, quote: 'Java 21' }],
  },
});

describe('PreparePane', () => {
  let fixture: ComponentFixture<PreparePane>;
  let events: string[];

  function render(inputs: Record<string, unknown> = {}): HTMLElement {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    fixture = TestBed.createComponent(PreparePane);
    fixture.componentRef.setInput('vacancy', SHORTLISTED);
    fixture.componentRef.setInput('list', 'apply');
    fixture.componentRef.setInput('sourceNames', { jobsch: 'jobs.ch' });
    for (const [name, value] of Object.entries(inputs)) fixture.componentRef.setInput(name, value);
    events = [];
    fixture.componentInstance.open.subscribe(() => events.push('open'));
    fixture.componentInstance.openPlace.subscribe((id) => events.push('place ' + id));
    fixture.componentInstance.markApplied.subscribe(() => events.push('applied'));
    fixture.componentInstance.reject.subscribe(() => events.push('reject'));
    fixture.componentInstance.reason.subscribe((key) => events.push('reason ' + key));
    fixture.componentInstance.tab.subscribe((tab) => events.push('tab ' + tab));
    fixture.detectChanges();
    return fixture.nativeElement;
  }

  function texts(element: HTMLElement, selector: string): string[] {
    return [...element.querySelectorAll(selector)].map(
      (el) => el.textContent?.replace(/\s+/g, ' ').trim() ?? '',
    );
  }

  it('shows the head, the facts, why its band, the company and the text', () => {
    const element = render({ company: company(), version: VERSION, tab: 'vacancy' });

    expect(element.querySelector('h3')?.textContent).toBe('Tech Lead Payments');
    expect(element.querySelector('.pane-head p')?.textContent).toBe('Halden Pay AG, Zurich');
    expect(texts(element, 'app-fact-grid dt')).toEqual([
      'Posted',
      'Location',
      'Language',
      'Employment',
      'Source',
    ]);
    expect(element.querySelector('app-rating-why h4')?.textContent).toContain('Why Yellow');
    expect(element.querySelector('app-rating-why h4 small')?.textContent).toBe('Score 50 to 79');
    expect(element.querySelector('app-rating-why .breakdown')?.textContent).toContain(
      '+3 Lead scope, −1 Consulting',
    );
    expect(texts(element, 'app-chip')).toEqual([
      'Plus: Lead scope',
      'Minus: Consulting. Show in the text',
    ]);
    expect(element.querySelector('app-rating-why .summary')?.textContent).toBe(
      'Leads six engineers.',
    );
    expect(element.querySelector('app-company-card')?.textContent).toContain(
      'Card acquirer for Swiss merchants.',
    );
    expect(element.querySelector('app-vacancy-text mark.minus')?.textContent).toBe(
      'Java 21 (minus: Consulting)',
    );
  });

  it('offers Mark applied, Reject and Open on a shortlisted vacancy, then what comes next and its CV', () => {
    const element = render();

    expect(texts(element, '.actions button')).toEqual(['Mark applied', 'Reject x', 'Open o']);
    expect(texts(element, '.next')).toEqual([
      'Shortlisted 18 Nov. Send the application yourself, then mark it as applied.',
    ]);
    expect(element.querySelector('app-cv-fit')).not.toBeNull();
    expect(element.querySelector('app-files')).toBeNull();
    expect(texts(element, 'h4')).not.toContain('Files');

    const [applied, reject, open] = element.querySelectorAll<HTMLButtonElement>('.actions button');
    applied.click();
    reject.click();
    open.click();
    expect(events).toEqual(['applied', 'reject', 'open']);
  });

  it('shows no files of an old preparation and says nothing of them', () => {
    const element = render({
      vacancy: { ...SHORTLISTED, status: 'prepared', history: HISTORY, preparation: PREPARATION },
    });

    expect(texts(element, '.actions button')).toEqual(['Mark applied', 'Reject x', 'Open o']);
    expect(texts(element, '.next')).toEqual([
      'Shortlisted 18 Nov; the agent had it prepared. Send the application yourself, then mark it as applied.',
    ]);
    expect(element.querySelector('app-files')).toBeNull();
    expect(texts(element, 'h4')).not.toContain('Files');
  });

  it('shows the reasons instead of the actions while rejecting', () => {
    const element = render({
      rejecting: true,
      reasons: [{ key: 'commute', label: 'Commute', recent: 2 }],
    });

    expect(element.querySelector('.actions')).toBeNull();
    (element.querySelector('app-reason-picker button') as HTMLButtonElement).click();

    expect(events).toEqual(['reason commute']);
  });

  it('shows what was done after Mark applied and a link to its application', () => {
    const element = render({
      list: 'apply',
      vacancy: { ...SHORTLISTED, status: 'prepared', history: HISTORY, preparation: PREPARATION },
      outcome: { kind: 'applied' },
    });

    expect(texts(element, '.state-note > span')).toEqual([
      'Applied today. Applied shows the application.',
    ]);
    expect(texts(element, '.actions button')).toEqual(['Open o']);
    expect(element.querySelector('.next')).toBeNull();

    expect(element.querySelector('.state-note a')?.getAttribute('href')).toBe(
      `/applied?vacancy=${SHORTLISTED.id}`,
    );
  });

  it.each([
    [
      false,
      'Rejected: commute. Review → Rejected keeps it for 30 days; from there it can go back to Review.',
    ],
    [true, 'Rejected: commute. It does not come back: its application was started.'],
  ])('says where a rejected vacancy went, started %s', (started, said) => {
    const element = render({ outcome: { kind: 'rejected', label: 'Commute', started } });

    expect(texts(element, '.state-note > span')).toEqual([said]);
    expect(texts(element, '.actions button')).toEqual(['Open o']);
  });

  it('offers Open alone on a closed vacancy and says what it was', () => {
    const element = render({
      list: 'closed',
      vacancy: {
        ...SHORTLISTED,
        status: 'closed',
        history: [
          ...HISTORY.slice(0, 3),
          { at: '2026-11-22T09:00:00Z', from: 'preparing', to: 'closed', by: 'system', rules: [] },
        ],
        preparation: PREPARATION,
      },
    });

    expect(texts(element, '.actions button')).toEqual(['Open o']);
    expect(texts(element, '.state-note > span')).toEqual([
      'Closed by the employer · 22 Nov. It was in work; there is nothing to send.',
    ]);
    expect(element.querySelector('app-files')).toBeNull();
  });

  it('shows no CV for the vacancy in Closed, where nothing is sent', () => {
    const element = render({
      list: 'closed',
      vacancy: {
        ...SHORTLISTED,
        status: 'closed',
        history: [
          ...HISTORY.slice(0, 3),
          { at: '2026-11-22T09:00:00Z', from: 'preparing', to: 'closed', by: 'system', rules: [] },
        ],
        preparation: PREPARATION,
      },
    });

    expect(element.querySelector('app-cv-fit')).toBeNull();
    expect(element.querySelector('[role="tablist"]')).toBeNull();
    expect(element.querySelector('app-fact-grid')).not.toBeNull();
    expect(element.querySelector('app-vacancy-text')).not.toBeNull();
  });

  it('shows the CV and its recommendations alone on the CV tab, under the head and the actions', () => {
    const element = render({ company: company(), version: VERSION });

    expect(texts(element, '[role="tab"]')).toEqual(['CV & recommendations', 'Vacancy']);
    expect(element.querySelector('[role="tab"][aria-selected="true"]')?.id).toBe('prepare-tab-cv');
    expect(element.querySelector('[role="tabpanel"]')?.getAttribute('aria-labelledby')).toBe(
      'prepare-tab-cv',
    );
    expect(element.querySelector('[role="tabpanel"] app-cv-fit')).not.toBeNull();
    expect(element.querySelector('app-fact-grid')).toBeNull();
    expect(element.querySelector('app-rating-why')).toBeNull();
    expect(element.querySelector('app-company-card')).toBeNull();
    expect(element.querySelector('app-vacancy-text')).toBeNull();
    expect(texts(element, '.actions button')).toEqual(['Mark applied', 'Reject x', 'Open o']);
  });

  it('shows the vacancy alone on the Vacancy tab', () => {
    const element = render({ company: company(), version: VERSION, tab: 'vacancy' });

    expect(element.querySelector('[role="tab"][aria-selected="true"]')?.id).toBe(
      'prepare-tab-vacancy',
    );
    expect(element.querySelector('app-cv-fit')).toBeNull();
    expect(element.querySelector('[role="tabpanel"] app-fact-grid')).not.toBeNull();
    expect(element.querySelector('[role="tabpanel"] app-company-card')).not.toBeNull();
    expect(element.querySelector('[role="tabpanel"] app-vacancy-text')).not.toBeNull();
  });

  it('asks for the other tab on a click and on the arrow keys', () => {
    const element = render();
    const [cv, vacancy] = element.querySelectorAll<HTMLButtonElement>('[role="tab"]');

    vacancy.click();
    fixture.detectChanges();
    vacancy.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', bubbles: true }));
    vacancy.dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowLeft', bubbles: true }));

    expect(events).toEqual(['tab vacancy', 'tab cv']);
    expect(document.activeElement).toBe(cv);
  });

  it('names a rule its version lost by its number and warns of the company red flags', () => {
    const element = render({
      company: company({
        redFlags: [{ fact: 'Cut 60 jobs.', source: 'https://n.example', date: '2026-10' }],
      }),
      tab: 'vacancy',
    });

    expect(texts(element, 'app-chip')).toEqual([
      'Plus: Plus 1',
      'Minus: Minus 2. Show in the text',
    ]);
    expect(element.querySelector('app-red-flag')?.textContent).toContain('Cut 60 jobs.');
  });

  it('draws no why without a rating', () => {
    const element = render({
      vacancy: detail({ status: 'shortlisted', rating: null }),
      tab: 'vacancy',
    });

    expect(element.querySelector('app-rating-why')).toBeNull();
    expect(element.querySelector('app-vacancy-text')).not.toBeNull();
  });
});
