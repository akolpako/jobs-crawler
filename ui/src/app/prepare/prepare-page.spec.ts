import {
  HttpTestingController,
  provideHttpClientTesting,
  TestRequest,
} from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router, withComponentInputBinding } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { RelatedMember } from '../api/duplicate';
import { flushProblem } from '../api/problem-testing';
import { VacancyDetail, VacancyPage, VacancySummary } from '../api/vacancy';
import { duplicateVacancy, relatedMember, systemDecision } from '../duplicates/test-data';
import { company, detail, summary } from '../review/test-data';
import { Confirmation } from '../shared/confirm/confirmation';
import { PreparePage } from './prepare-page';
import { CvResponse } from '../api/cv';
import { cvResponse } from './cv/test-data';

const LISTS: Readonly<Record<string, string>> = {
  prepared: 'ready',
  preparing: 'work',
  shortlisted: 'todo',
};

const REASONS = [
  { key: 'commute', label: 'Commute', recent: 2 },
  { key: 'other', label: 'Other', recent: 0 },
];

const HALDEN = summary({
  id: 'v1',
  company: 'Halden Pay AG',
  role: 'Tech Lead Payments',
  status: 'shortlisted',
  postedAt: '2026-11-13',
  group: 'green',
  score: 88,
  breakdown: '+4 Lead scope, +3 Java, Spring, Kafka = 7, 88/100',
  rules: [],
});
const SIHLTAL = summary({
  id: 'v2',
  company: 'Sihltal Logistics AG',
  role: 'Senior Java Engineer',
  status: 'shortlisted',
  postedAt: '2026-11-11',
  group: 'yellow',
  score: 64,
  rules: [],
});
const AAREBLICK = summary({
  id: 'v3',
  company: 'Aareblick Health AG',
  role: 'Staff Software Engineer',
  status: 'prepared',
  postedAt: '2026-11-12',
  group: 'green',
  score: 86,
  rules: [],
});
const ROTSEE = summary({ ...AAREBLICK, id: 'v4', role: 'Staff Engineer, Ticketing' });
const LINDWURM = summary({
  id: 'v5',
  company: 'Lindwurm Privatbank AG',
  role: 'Senior Backend Engineer',
  status: 'closed',
  postedAt: '2026-11-05',
  group: 'yellow',
  score: 71,
  rules: [],
  closedAt: '2026-11-14T09:00:00Z',
});
const PREPARATION: VacancyDetail['preparation'] = {
  startedAt: '2026-11-19T09:00:00Z',
  notePath: '/Users/me/Documents/applications/Aareblick Health/Aareblick Health.md',
  files: [
    { kind: 'cv', path: '/Users/me/Documents/applications/Aareblick Health/CV_Andrea_Muster.pdf' },
  ],
};

function page(items: VacancySummary[]): VacancyPage {
  return { items, page: 0, size: 50, total: items.length };
}

describe('PreparePage', () => {
  let http: HttpTestingController;
  let harness: RouterTestingHarness;
  let element: HTMLElement;
  let lists: Record<string, VacancySummary[]>;
  let listReads: string[];
  let vacancyReads: string[];
  let group: RelatedMember[];
  /** The status whose list the server fails to read; `null` for none. */
  let failing: string | null = null;
  /** What `GET /api/cv` answers. */
  let cv: CvResponse = cvResponse();
  let cvDown = false;

  async function open(
    url: string,
    shown: Record<string, VacancySummary[]>,
    similar: RelatedMember[] = [],
  ): Promise<void> {
    lists = shown;
    listReads = [];
    vacancyReads = [];
    group = similar;
    TestBed.configureTestingModule({
      providers: [
        provideHttpClientTesting(),
        provideRouter(
          [
            { path: 'prepare', component: PreparePage },
            { path: 'vacancy/:id', children: [] },
            { path: 'review', children: [] },
          ],
          withComponentInputBinding(),
        ),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    harness = await RouterTestingHarness.create();
    void harness.navigateByUrl(url);
    await vi.waitFor(() => {
      TestBed.tick();
      http.expectOne('/api/criteria/versions').flush([]);
    });
    http.expectOne('/api/sources').flush([]);
    http.expectOne('/api/reject-reasons').flush(REASONS);
    await settle();
    element = harness.routeNativeElement as HTMLElement;
  }

  /** Answers the lists, the vacancy of the current row, its group and its company until nothing more is asked. */
  async function settle(): Promise<void> {
    for (let round = 0; round < 10; round++) {
      harness.detectChanges();
      TestBed.tick();
      await new Promise((resolve) => setTimeout(resolve));
      const reads = http.match((r) => r.method === 'GET');
      for (const read of reads.filter((r) => !r.cancelled)) answer(read.request.url, read);
    }
    harness.detectChanges();
  }

  function answer(url: string, read: TestRequest): void {
    if (url === '/api/vacancies' && read.request.params.get('status') === failing) {
      read.flush(null, { status: 503, statusText: 'Down' });
    } else if (url === '/api/vacancies') {
      listReads.push(read.request.urlWithParams);
      read.flush(page(lists[LISTS[read.request.params.get('status')!]] ?? []));
    } else if (url === '/api/vacancies/closed') {
      listReads.push(read.request.urlWithParams);
      read.flush(page(lists['closed'] ?? []));
    } else if (url.endsWith('/related')) {
      read.flush({ id: url.split('/')[3], members: group });
    } else if (url.startsWith('/api/vacancies/')) {
      vacancyReads.push(url);
      read.flush(stored(url.split('/').at(-1)!));
    } else if (url === '/api/cv' && !cvDown) {
      read.flush(cv);
    } else if (url.startsWith('/api/companies/')) {
      read.flush(company());
    } else {
      read.flush(null, { status: 503, statusText: 'Down' });
    }
  }

  function stored(id: string): VacancyDetail {
    const vacancy = Object.values(lists)
      .flat()
      .find((item) => item.id === id)!;
    return detail({
      id,
      role: vacancy.role,
      company: vacancy.company,
      status: vacancy.status,
      preparation: vacancy.status === 'prepared' ? PREPARATION : null,
    });
  }

  function texts(selector: string): string[] {
    return [...element.querySelectorAll(selector)].map(
      (el) => el.textContent?.replace(/\s+/g, ' ').trim() ?? '',
    );
  }

  function navRows(): string[] {
    return [...element.querySelectorAll('app-screen-nav .rows button')].map((button) =>
      [button.querySelector('.name')?.textContent, button.querySelector('.n')?.textContent]
        .join(' ')
        .replace(/\s+/g, ' ')
        .trim(),
    );
  }

  async function press(key: string): Promise<void> {
    document.body.dispatchEvent(
      new KeyboardEvent('keydown', { key, bubbles: true, cancelable: true }),
    );
    await settle();
  }

  function button(label: string): HTMLButtonElement {
    return [...element.querySelectorAll<HTMLButtonElement>('app-prepare-pane button')].find(
      (b) => b.textContent?.replace(/\s+/g, ' ').trim() === label,
    )!;
  }

  function patch(id: string) {
    return vi.waitFor(() =>
      http.expectOne({ method: 'PATCH', url: `/api/vacancies/${id}/status` }),
    );
  }

  /** Mark applied, answered by the user in the question the shell shows. */
  async function markApplied(yes: boolean): Promise<void> {
    button('Mark applied').click();
    const confirmation = TestBed.inject(Confirmation);
    await vi.waitFor(() => expect(confirmation.question()).not.toBeNull());
    confirmation.answer(yes);
    await new Promise((resolve) => setTimeout(resolve));
    TestBed.tick();
  }

  afterEach(() => {
    http.verify();
    failing = null;
    cv = cvResponse();
    cvDown = false;
  });

  it('opens the first list with rows, the lists counted in the side panel, Closed under Other', async () => {
    await open('/prepare', { work: [], todo: [HALDEN, SIHLTAL], closed: [LINDWURM] });

    expect(navRows()).toEqual([
      'Your CV',
      'Ready to apply 0',
      'In work 0',
      'Not started 2',
      'Closed by the employer 1',
    ]);
    expect(texts('app-screen-nav .rows .note')).toEqual(['CV_Mira_Beispiel.pdf']);
    expect(texts('app-screen-nav .rows .label')).toEqual(['Other']);
    expect(texts('app-screen-nav .segments button')).toEqual([
      'CV',
      'Ready 0',
      'In work 0',
      'Not started 2',
      'Closed 1',
    ]);
    expect(element.querySelector('.screen-head h2')?.textContent).toBe('Not started');
    expect(texts('.screen-head p')).toEqual([
      'Shortlisted. Start with /jobs prepare in Claude Code; it asks which one.',
    ]);
    expect(element.querySelector('app-stage-hint')?.textContent).toContain(
      'Run /jobs prepare in Claude Code.',
    );
  });

  it('lists the vacancies with their score, its breakdown and the day posted, no status pill', async () => {
    await open('/prepare?list=todo', { todo: [HALDEN, SIHLTAL] });

    expect(texts('app-pick-list .role')).toEqual(['Tech Lead Payments', 'Senior Java Engineer']);
    expect(texts('app-pick-list app-score')).toEqual(['88', '64']);
    expect(element.querySelector('app-pick-list app-score .score')?.getAttribute('title')).toBe(
      '+4 Lead scope, +3 Java, Spring, Kafka = 7, 88/100',
    );
    expect(texts('app-pick-list .date')).toEqual(['13 Nov', '11 Nov']);
    expect(element.querySelector('app-pick-list app-pill')).toBeNull();
    expect(element.querySelector('app-pager')).toBeNull();
  });

  it('shows the current row with its actions, its application and the Review pane', async () => {
    await open('/prepare?list=todo', { todo: [HALDEN, SIHLTAL] });

    const pane = element.querySelector('app-prepare-pane') as HTMLElement;
    expect(pane.querySelector('h3')?.textContent).toBe('Tech Lead Payments');
    expect(texts('app-prepare-pane .actions button')).toEqual(['Reject x', 'Open o']);
    expect(pane.querySelector('app-steps')).not.toBeNull();
    expect(pane.querySelector('app-company-card')?.textContent).toContain(
      'Card acquirer for Swiss merchants.',
    );

    button('Open o').click();
    await harness.fixture.whenStable();

    expect(TestBed.inject(Router).url).toBe('/vacancy/v1');
  });

  it('offers the similar postings in the head of the pane and opens them with r', async () => {
    await open('/prepare?list=todo', { todo: [HALDEN] }, [
      relatedMember(duplicateVacancy({ id: 'v1' })),
      relatedMember(duplicateVacancy({ id: 'v9', role: 'Tech Lead, Payments' }), {
        mergedInto: 'v1',
        decision: systemDecision({ vacancyId: 'v9', otherId: 'v1' }),
      }),
    ]);

    expect(element.querySelector('app-prepare-pane .rel-btn')?.textContent).toContain('1 similar');

    await press('r');

    expect(element.querySelector('[aria-label="Similar postings"]')).not.toBeNull();
  });

  it('moves with j and k and opens the vacancy with o', async () => {
    await open('/prepare?list=todo', { todo: [HALDEN, SIHLTAL] });
    const router = TestBed.inject(Router);

    await press('j');

    expect(router.url).toBe('/prepare?list=todo&id=v2');
    expect(element.querySelector('app-prepare-pane h3')?.textContent).toBe('Senior Java Engineer');

    await press('o');

    expect(router.url).toBe('/vacancy/v2');
  });

  it('puts the first list with rows into the address and keeps the lists when a row is picked', async () => {
    await open('/prepare', { todo: [HALDEN, SIHLTAL] });
    expect(TestBed.inject(Router).url).toBe('/prepare?list=todo');
    listReads = [];

    await press('j');

    expect(TestBed.inject(Router).url).toBe('/prepare?list=todo&id=v2');
    expect(listReads).toEqual([]);
    expect(texts('app-pick-list .role')).toEqual(['Tech Lead Payments', 'Senior Java Engineer']);
  });

  describe('Mark applied', () => {
    it('asks first, then marks the vacancy applied and dims its row with what happened', async () => {
      await open('/prepare?list=ready', { ready: [AAREBLICK, ROTSEE] });

      expect(texts('app-prepare-pane .actions button')).toEqual([
        'Mark applied',
        'Reject x',
        'Open o',
      ]);
      button('Mark applied').click();
      const question = await vi.waitFor(() => TestBed.inject(Confirmation).question()!);
      expect(question).toEqual({
        title: 'Mark as applied?',
        text: 'Staff Software Engineer at Aareblick Health AG moves to Applied with today as the day it was sent and its two files. This cannot be taken back.',
        confirm: 'Mark applied',
      });
      TestBed.inject(Confirmation).answer(true);
      const request = await patch('v3');
      expect(request.request.body).toEqual({ status: 'applied' });
      request.flush(detail({ id: 'v3', status: 'applied' }));
      await settle();

      expect(texts('app-pick-list li.is-decided .outcome')).toEqual(['Applied today.']);
      expect(texts('app-prepare-pane .state-note > span')).toEqual([
        'Applied today. Applied shows the application with its two files.',
      ]);
      expect(element.querySelector('app-prepare-pane .state-note a')?.getAttribute('href')).toBe(
        '/applied?vacancy=v3',
      );
      expect(navRows()[1]).toBe('Ready to apply 1');
    });

    it('sends nothing when the question is cancelled', async () => {
      await open('/prepare?list=ready', { ready: [AAREBLICK] });

      await markApplied(false);
      await settle();

      expect(http.match({ method: 'PATCH' })).toEqual([]);
      expect(element.querySelector('app-pick-list li.is-decided')).toBeNull();
    });

    it('says why the server refused on 409 and reads the vacancy and its list again', async () => {
      await open('/prepare?list=ready', { ready: [AAREBLICK] });
      listReads = [];
      vacancyReads = [];

      await markApplied(true);
      flushProblem(
        await patch('v3'),
        409,
        'Vacancy v3 is APPLIED, expected [SHORTLISTED, PREPARING, PREPARED]',
      );
      await settle();

      expect(texts('.notice-error')).toEqual([
        'Staff Software Engineer: Vacancy v3 is APPLIED, expected [SHORTLISTED, PREPARING, PREPARED]',
      ]);
      expect(element.querySelector('app-pick-list li.is-decided')).toBeNull();
      expect(listReads).toEqual(['/api/vacancies?page=0&status=prepared']);
      expect(vacancyReads).toEqual(['/api/vacancies/v3']);
    });

    it('is not offered outside Ready to apply', async () => {
      await open('/prepare?list=work', { work: [{ ...HALDEN, status: 'preparing' }] });

      expect(texts('app-prepare-pane .actions button')).toEqual(['Reject x', 'Open o']);
    });
  });

  describe('Reject', () => {
    it('picks a reason with x and a number, dims the row and skips it with j and k', async () => {
      await open('/prepare?list=todo', { todo: [HALDEN, SIHLTAL] });

      await press('x');
      expect(element.querySelector('app-reason-picker')).not.toBeNull();
      document.body.dispatchEvent(new KeyboardEvent('keydown', { key: '1', bubbles: true }));
      const request = await patch('v1');
      expect(request.request.body).toEqual({ status: 'rejected', reason: 'commute' });
      request.flush(detail({ id: 'v1', status: 'rejected' }));
      await settle();

      expect(texts('app-pick-list li.is-decided .outcome')).toEqual(['Rejected: commute.']);
      expect(texts('app-prepare-pane .state-note > span')).toEqual([
        'Rejected: commute. Review → Rejected keeps it for 30 days; from there it can go back to Review.',
      ]);
      expect(texts('app-prepare-pane .actions button')).toEqual(['Open o']);

      await press('j');
      await press('k');

      expect(TestBed.inject(Router).url).toBe('/prepare?list=todo&id=v2');
    });

    it('closes the reasons with Esc without a request', async () => {
      await open('/prepare?list=todo', { todo: [HALDEN] });

      await press('x');
      await press('Escape');

      expect(element.querySelector('app-reason-picker')).toBeNull();
      expect(http.match({ method: 'PATCH' })).toEqual([]);
    });
  });

  describe('Closed by the employer', () => {
    it('lists the closed vacancies with the day of closing, the day posted in its hint, and Open alone', async () => {
      await open('/prepare?list=closed', { closed: [LINDWURM] });

      expect(listReads).toContain('/api/vacancies/closed?page=0');
      expect(element.querySelector('.screen-head h2')?.textContent).toBe('Closed by the employer');
      expect(texts('app-pick-list .date')).toEqual(['closed 14 Nov']);
      expect(element.querySelector('app-pick-list .date')?.getAttribute('title')).toBe(
        'Posted 5 Nov',
      );
      expect(texts('app-prepare-pane .actions button')).toEqual(['Open o']);

      await press('x');

      expect(element.querySelector('app-reason-picker')).toBeNull();
    });

    it('is never opened first and its empty state leads nowhere', async () => {
      await open('/prepare?list=closed', { todo: [HALDEN] });

      expect(element.querySelector('app-empty-state h3')?.textContent).toBe(
        'Nothing closed lately',
      );
      expect(element.querySelector('app-empty-state button')).toBeNull();
    });
  });

  it('leads an empty list to the next list with rows', async () => {
    await open('/prepare?list=ready', { todo: [HALDEN, SIHLTAL] });

    expect(texts('.screen-head p')).toEqual(['Send the files yourself, then mark it as applied.']);
    expect(element.querySelector('app-empty-state h3')?.textContent).toBe('Nothing ready yet');
    expect(element.querySelector('.pane-empty')?.textContent).toBe('Nothing selected');
    const go = element.querySelector('app-empty-state button') as HTMLButtonElement;
    expect(go.textContent?.trim()).toBe('Go to Not started (2)');

    go.click();
    await settle();

    expect(TestBed.inject(Router).url).toBe('/prepare?list=todo');
    expect(element.querySelector('.screen-head h2')?.textContent).toBe('Not started');
  });

  it('leads to Review when nothing is shortlisted', async () => {
    await open('/prepare', {});

    expect(element.querySelector('.screen-head h2')?.textContent).toBe('Ready to apply');
    const go = element.querySelector('app-empty-state button') as HTMLButtonElement;
    expect(go.textContent?.trim()).toBe('Go to Review');

    go.click();
    await harness.fixture.whenStable();

    expect(TestBed.inject(Router).url).toBe('/review');
  });

  describe('Your CV', () => {
    it('opens above the lists with the file and what an ATS sees', async () => {
      await open('/prepare?list=cv', { todo: [HALDEN] });

      expect(element.querySelector('app-cv-panel h2')?.textContent).toBe('Your CV');
      expect(texts('app-cv-panel .file b')).toEqual(['CV_Mira_Beispiel.pdf']);
      expect(element.querySelector('app-pick-list')).toBeNull();
      expect(
        element.querySelector('app-screen-nav .rows button[aria-current=page] .name')?.textContent,
      ).toContain('Your CV');
    });

    it('opens by itself when nothing waits and there is no CV, Add CV violet', async () => {
      cv = cvResponse(null);

      await open('/prepare', {});

      expect(TestBed.inject(Router).url).toBe('/prepare?list=cv');
      expect(texts('app-screen-nav .rows button.want')).toEqual(['Add CV']);
      expect(texts('app-screen-nav .segments button.want')).toEqual(['Add CV']);
      expect(texts('app-cv-panel .drop h3')).toEqual(['Add your CV']);
    });

    it('leaves the lists first while a vacancy waits, even without a CV', async () => {
      cv = cvResponse(null);

      await open('/prepare', { todo: [HALDEN] });

      expect(TestBed.inject(Router).url).toBe('/prepare?list=todo');
      expect(texts('app-screen-nav .rows button')[0]).toBe('Add CV');
    });

    it('opens the lists when the CV cannot be read', async () => {
      cvDown = true;

      await open('/prepare', {});

      expect(TestBed.inject(Router).url).toBe('/prepare?list=ready');
      expect(navRows()[0]).toBe('Your CV');
    });
  });

  it('says why a list could not be read', async () => {
    failing = 'shortlisted';
    await open('/prepare?list=todo', {});

    expect(texts('.notice-error')).toEqual(['The server failed; its log says why.']);
  });
});
