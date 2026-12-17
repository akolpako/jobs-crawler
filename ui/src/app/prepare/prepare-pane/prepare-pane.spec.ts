import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { CriteriaVersion } from '../../api/criteria';
import { StatusChange, VacancyDetail } from '../../api/vacancy';
import { company, detail } from '../../review/test-data';
import { tipOf } from '../../shared/tip/tip-testing';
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
  {
    at: '2026-11-16T06:00:00Z',
    from: null,
    to: 'discovered',
    by: 'system',
    rules: [],
    closedReason: null,
  },
  {
    at: '2026-11-18T09:00:00Z',
    from: 'new',
    to: 'shortlisted',
    by: 'user',
    rules: [],
    closedReason: null,
  },
  {
    at: '2026-11-19T09:00:00Z',
    from: 'shortlisted',
    to: 'preparing',
    by: 'agent',
    rules: [],
    closedReason: null,
  },
  {
    at: '2026-11-21T09:00:00Z',
    from: 'preparing',
    to: 'prepared',
    by: 'agent',
    rules: [],
    closedReason: null,
  },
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

  it('shows the head with the company, then why its band, the facts, the company and the text', () => {
    const element = render({ company: company(), version: VERSION, tab: 'vacancy' });

    expect(element.querySelector('h3')?.textContent).toBe('Tech Lead Payments');
    expect(element.querySelector('.pane-head p')?.textContent).toBe('Halden Pay AG');
    expect(texts(element, '.why h4')[0]).toContain('Why Yellow');
    expect(tipOf(element.querySelector('.why app-score .score')!)).toBe(
      'Shortlisted 18 Nov. +3 Lead scope; −1 Consulting = 2, 75/100',
    );
    expect(texts(element, 'app-fact-grid dt')).toEqual([
      'Posted',
      'Location',
      'Language',
      'Employment',
      'Source',
    ]);
    expect(texts(element, 'app-chip')).toEqual([
      'Plus: Lead scope',
      'Minus: Consulting. Show in the text',
    ]);
    expect(element.querySelector('app-company-card')?.textContent).toContain(
      'Card acquirer for Swiss merchants.',
    );
    expect(element.querySelector('app-vacancy-text mark.minus')?.textContent).toBe(
      'Java 21 (minus: Consulting)',
    );
  });

  it('offers Mark applied, Reject and Open on a shortlisted vacancy, then its CV', () => {
    const element = render();

    expect(texts(element, '.actions button')).toEqual(['Mark applied', 'Reject x', 'Open o']);
    expect(element.querySelector('.next')).toBeNull();
    expect(element.querySelector('app-cv-fit')).not.toBeNull();
    expect(element.querySelector('app-files')).toBeNull();

    const [applied, reject, open] = element.querySelectorAll<HTMLButtonElement>('.actions button');
    applied.click();
    reject.click();
    open.click();
    expect(events).toEqual(['applied', 'reject', 'open']);
  });

  it('offers the same on an old preparation and shows none of its files', () => {
    const element = render({
      vacancy: { ...SHORTLISTED, status: 'prepared', history: HISTORY, preparation: PREPARATION },
    });

    expect(texts(element, '.actions button')).toEqual(['Mark applied', 'Reject x', 'Open o']);
    expect(element.querySelector('app-files')).toBeNull();
    expect(texts(element, 'h4')).not.toContain('Files');
  });

  it('shows the vacancy alone without tabs when there is no CV to compare', () => {
    const element = render({ cvReadable: false, company: company() });

    expect(element.querySelector('[role="tablist"]')).toBeNull();
    expect(element.querySelector('app-cv-fit')).toBeNull();
    expect(element.querySelector('app-vacancy-text')).not.toBeNull();
  });

  it('leaves the head to the row on a phone and puts the actions first', () => {
    const element = render({ inline: true });

    expect(element.querySelector('.pane-head')).toBeNull();
    expect(element.querySelector('h3.sr-only')?.textContent).toBe('Tech Lead Payments');
    expect(element.classList).toContain('inline');
    expect(texts(element, '.actions button')).toEqual(['Mark applied', 'Reject x', 'Open o']);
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

  it('holds Mark applied, Reject and the reasons while a decision is busy, and Open still opens', () => {
    const element = render({ busy: true });
    const buttons = [...element.querySelectorAll<HTMLButtonElement>('.actions button')];

    expect(
      buttons.map((b) => [
        b.getAttribute('aria-busy'),
        b.getAttribute('aria-disabled'),
        b.disabled,
      ]),
    ).toEqual([
      ['true', 'true', false],
      ['true', 'true', false],
      [null, null, false],
    ]);
    buttons.forEach((b) => b.click());

    expect(events).toEqual(['open']);
  });

  it('holds the reasons while the rejection is busy', () => {
    const element = render({
      rejecting: true,
      busy: true,
      reasons: [{ key: 'commute', label: 'Commute', recent: 2 }],
    });

    (element.querySelector('app-reason-picker button') as HTMLButtonElement).click();

    expect(events).toEqual([]);
  });

  it('says it was applied today and leads to its application', () => {
    const element = render({
      list: 'apply',
      vacancy: { ...SHORTLISTED, status: 'prepared', history: HISTORY, preparation: PREPARATION },
      outcome: { kind: 'applied' },
    });

    expect(texts(element, '.state-note > span')).toEqual(['Applied today.']);
    expect(texts(element, '.actions .btn')).toEqual(['Show in Applied', 'Open o']);
    expect(element.querySelector('.actions a')?.getAttribute('href')).toBe(
      `/applied?vacancy=${SHORTLISTED.id}`,
    );
  });

  it('says why it was rejected and leads to Review → Rejected', () => {
    const element = render({ outcome: { kind: 'rejected', label: 'Commute', started: false } });

    expect(texts(element, '.state-note > span')).toEqual(['Rejected: commute.']);
    expect(texts(element, '.actions .btn')).toEqual(['Show in Rejected', 'Open o']);
    expect(element.querySelector('.actions a')?.getAttribute('href')).toBe('/review?list=rejected');
  });

  it('says a rejected application that was started cannot go back', () => {
    const element = render({ outcome: { kind: 'rejected', label: 'Commute', started: true } });

    expect(texts(element, '.state-note > span')).toEqual([
      'Rejected: commute; it cannot go back to Review.',
    ]);
    expect(texts(element, '.actions .btn')).toEqual(['Open o']);
  });

  it('offers Open alone on a closed vacancy and dates its closing in the bubble of the score', () => {
    const element = render({
      list: 'closed',
      version: VERSION,
      vacancy: {
        ...SHORTLISTED,
        status: 'closed',
        history: [
          ...HISTORY.slice(0, 3),
          {
            at: '2026-11-22T09:00:00Z',
            from: 'preparing',
            to: 'closed',
            by: 'system',
            rules: [],
            closedReason: null,
          },
        ],
        preparation: PREPARATION,
      },
    });

    expect(texts(element, '.actions .btn')).toEqual(['Open o']);
    expect(element.querySelector('.state-note')).toBeNull();
    expect(tipOf(element.querySelector('.why app-score .score')!)).toMatch(/^Closed 22 Nov\. /);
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
          {
            at: '2026-11-22T09:00:00Z',
            from: 'preparing',
            to: 'closed',
            by: 'system',
            rules: [],
            closedReason: null,
          },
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

    expect(texts(element, '[role="tab"]')).toEqual(['CV for this vacancy', 'Vacancy']);
    expect(element.querySelector('[role="tab"][aria-selected="true"]')?.id).toBe('prepare-tab-cv');
    expect(element.querySelector('[role="tabpanel"]')?.getAttribute('aria-labelledby')).toBe(
      'prepare-tab-cv',
    );
    expect(element.querySelector('[role="tabpanel"] app-cv-fit')).not.toBeNull();
    expect(element.querySelector('app-fact-grid')).toBeNull();
    expect(element.querySelector('.why')).toBeNull();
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

    expect(element.querySelector('.why')).toBeNull();
    expect(element.querySelector('app-vacancy-text')).not.toBeNull();
  });
});
