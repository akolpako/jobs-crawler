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
  cvCheck: null,
};

const CHECK = {
  method: 'keywords' as const,
  file: `${DIR}/CV_Andrea_Muster.pdf`,
  checkedAt: '2026-11-21T09:00:00Z',
  extractability: null,
  parseIssues: [],
  gaps: ['Kotlin'],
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
    minusQuotes: [{ n: 2, quote: 'Java 21' }],
  },
});

describe('PreparePane', () => {
  let fixture: ComponentFixture<PreparePane>;
  let events: string[];

  function render(inputs: Record<string, unknown> = {}): HTMLElement {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    fixture = TestBed.createComponent(PreparePane);
    fixture.componentRef.setInput('vacancy', SHORTLISTED);
    fixture.componentRef.setInput('list', 'todo');
    fixture.componentRef.setInput('sourceNames', { jobsch: 'jobs.ch' });
    for (const [name, value] of Object.entries(inputs)) fixture.componentRef.setInput(name, value);
    events = [];
    fixture.componentInstance.open.subscribe(() => events.push('open'));
    fixture.componentInstance.openPlace.subscribe((id) => events.push('place ' + id));
    fixture.componentInstance.markApplied.subscribe(() => events.push('applied'));
    fixture.componentInstance.reject.subscribe(() => events.push('reject'));
    fixture.componentInstance.reason.subscribe((key) => events.push('reason ' + key));
    fixture.detectChanges();
    return fixture.nativeElement;
  }

  function texts(element: HTMLElement, selector: string): string[] {
    return [...element.querySelectorAll(selector)].map(
      (el) => el.textContent?.replace(/\s+/g, ' ').trim() ?? '',
    );
  }

  it('shows the head, the facts, why its band, the company and the text', () => {
    const element = render({ company: company(), version: VERSION });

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

  it('offers Reject and Open on a vacancy not started yet, with the next step', () => {
    const element = render();

    expect(texts(element, '.actions button')).toEqual(['Reject x', 'Open o']);
    expect(texts(element, 'app-steps li')).toEqual(['Shortlisted', 'In work', 'Ready', 'Applied']);
    expect(element.querySelector('app-steps [aria-current]')?.textContent?.trim()).toBe(
      'Shortlisted',
    );
    expect(texts(element, '.next')).toEqual([
      'Shortlisted 18 Nov. Next: run /jobs prepare in Claude Code; it asks which vacancy to prepare.',
    ]);
    expect(element.querySelector('app-files')).toBeNull();
    expect(texts(element, 'h4')).not.toContain('Files');

    const [reject, open] = element.querySelectorAll<HTMLButtonElement>('.actions button');
    reject.click();
    open.click();
    expect(events).toEqual(['reject', 'open']);
  });

  it('offers Mark applied first on a ready vacancy and lists its note, then its files', () => {
    const element = render({
      list: 'ready',
      vacancy: { ...SHORTLISTED, status: 'prepared', history: HISTORY, preparation: PREPARATION },
    });

    expect(texts(element, '.actions button')).toEqual(['Mark applied', 'Reject x', 'Open o']);
    expect(texts(element, '.next')).toEqual([
      'Ready since 21 Nov. Send the files yourself, then mark it as applied.',
    ]);
    expect(element.querySelector('app-steps [aria-current]')?.textContent?.trim()).toBe('Ready');
    expect(texts(element, 'app-files li')).toEqual([
      `Note ${DIR}/Halden Pay.md`,
      `Cv ${DIR}/CV_Andrea_Muster.pdf`,
      `Letter ${DIR}/Motivationsschreiben_Andrea_Muster.pdf`,
    ]);

    (element.querySelector('.actions .primary') as HTMLButtonElement).click();
    expect(events).toEqual(['applied']);
  });

  it('says no files are recorded while the agent works without them', () => {
    const element = render({
      list: 'work',
      vacancy: {
        ...SHORTLISTED,
        status: 'preparing',
        history: HISTORY.slice(0, 3),
        preparation: { ...PREPARATION, notePath: null, files: [] },
      },
    });

    expect(texts(element, '.next')).toEqual([
      'In work since 19 Nov. The agent asks you in Claude Code as it goes; continue with /jobs prepare.',
    ]);
    expect(texts(element, '.no-files')).toEqual([
      'No files recorded yet. The agent records the note and the files as it writes them.',
    ]);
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

  it('shows what was done after Mark applied, all steps done and a link to its application', () => {
    const element = render({
      list: 'ready',
      vacancy: { ...SHORTLISTED, status: 'prepared', history: HISTORY, preparation: PREPARATION },
      outcome: { kind: 'applied', files: 3 },
    });

    expect(texts(element, '.state-note > span')).toEqual([
      'Applied today. Applied shows the application with its three files.',
    ]);
    expect(texts(element, '.actions button')).toEqual(['Open o']);
    expect(element.querySelectorAll('app-steps li.done')).toHaveLength(4);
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
    expect(element.querySelector('app-steps')).toBeNull();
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
      'Closed by the employer · 22 Nov. It was in work; there is nothing to send. Its files stay where they are.',
    ]);
    expect(element.querySelector('app-steps')).toBeNull();
    expect(element.querySelectorAll('app-files li')).toHaveLength(3);
  });

  it('shows the check of the CV under the files of a vacancy in work', () => {
    const element = render({
      list: 'work',
      vacancy: {
        ...SHORTLISTED,
        status: 'preparing',
        history: HISTORY.slice(0, 3),
        preparation: { ...PREPARATION, cvCheck: CHECK },
      },
    });

    expect(texts(element, 'section h4').slice(0, 3)).toEqual([
      'Application',
      'Files click a path to copy it',
      'CV check words only · 21 Nov',
    ]);
    expect(texts(element, 'app-cv-check .chip')).toEqual(['Kotlin']);
  });

  it('says no check is recorded for a CV file without one', () => {
    const element = render({
      list: 'ready',
      vacancy: { ...SHORTLISTED, status: 'prepared', history: HISTORY, preparation: PREPARATION },
    });

    expect(texts(element, 'app-cv-check .none')).toEqual(['No check of the CV recorded yet.']);
  });

  it('shows no CV check before the preparation has a CV file', () => {
    const element = render({
      list: 'work',
      vacancy: {
        ...SHORTLISTED,
        status: 'preparing',
        history: HISTORY.slice(0, 3),
        preparation: {
          ...PREPARATION,
          files: [{ kind: 'letter', path: `${DIR}/Motivationsschreiben_Andrea_Muster.pdf` }],
        },
      },
    });

    expect(element.querySelector('app-cv-check')).toBeNull();
  });

  it('shows no CV check on a vacancy not started yet', () => {
    const element = render();

    expect(element.querySelector('app-cv-check')).toBeNull();
  });

  it('shows no CV check in Closed, where nothing is sent', () => {
    const element = render({
      list: 'closed',
      vacancy: {
        ...SHORTLISTED,
        status: 'closed',
        history: [
          ...HISTORY.slice(0, 3),
          { at: '2026-11-22T09:00:00Z', from: 'preparing', to: 'closed', by: 'system', rules: [] },
        ],
        preparation: { ...PREPARATION, cvCheck: CHECK },
      },
    });

    expect(element.querySelectorAll('app-files li')).toHaveLength(3);
    expect(element.querySelector('app-cv-check')).toBeNull();
  });

  it('keeps the CV check on a vacancy applied in this visit', () => {
    const element = render({
      list: 'ready',
      vacancy: {
        ...SHORTLISTED,
        status: 'prepared',
        history: HISTORY,
        preparation: { ...PREPARATION, cvCheck: CHECK },
      },
      outcome: { kind: 'applied', files: 3 },
    });

    expect(element.querySelector('app-cv-check h4 small')?.textContent).toBe('words only · 21 Nov');
  });

  it('names a rule its version lost by its number and warns of the company red flags', () => {
    const element = render({
      company: company({
        redFlags: [{ fact: 'Cut 60 jobs.', source: 'https://n.example', date: '2026-10' }],
      }),
    });

    expect(texts(element, 'app-chip')).toEqual([
      'Plus: Plus 1',
      'Minus: Minus 2. Show in the text',
    ]);
    expect(element.querySelector('app-red-flag')?.textContent).toContain('Cut 60 jobs.');
  });

  it('draws no why without a rating', () => {
    const element = render({ vacancy: detail({ status: 'shortlisted', rating: null }) });

    expect(element.querySelector('app-rating-why')).toBeNull();
    expect(element.querySelector('app-vacancy-text')).not.toBeNull();
  });
});
