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
import { en } from '../i18n/en';
import { VacancyDetail, VacancyPage, VacancySummary } from '../api/vacancy';
import { duplicateVacancy, relatedMember, systemDecision } from '../duplicates/test-data';
import { company, detail, summary } from '../review/test-data';
import { Confirmation } from '../shared/confirm/confirmation';
import { FOLLOW_UP_MS } from '../shared/follow-up-clicks';
import { expectOneRequestPerPress } from '../api/write-testing';
import { PreparePage } from './prepare-page';
import { CvResponse } from '../api/cv';
import { cvFit, cvResponse, finding, storedCv } from './cv/test-data';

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
  breakdown: '+4 Lead scope; +3 Java, Spring, Kafka = 7, 88/100',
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
  /** The CV for a vacancy is not answered yet: its reads wait in `heldFits`. */
  let fitHeld = false;
  let heldFits: TestRequest[] = [];
  let fitReads: string[] = [];
  /** The addresses the server fails to read. */
  let down: string[] = [];
  /** The similar postings are not answered yet: their reads wait in `heldRelated`. */
  let relatedHeld = false;
  let heldRelated: TestRequest[] = [];
  /** What `performance.now()` gives the page: a step of the test is one press, `settle` lets the press end. */
  let now = 0;

  beforeEach(() => {
    vi.spyOn(performance, 'now').mockImplementation(() => now);
  });

  async function open(
    url: string,
    shown: Record<string, VacancySummary[]>,
    similar: RelatedMember[] = [],
  ): Promise<void> {
    lists = shown;
    listReads = [];
    fitReads = [];
    heldFits = [];
    heldRelated = [];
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
      respond('/api/criteria/versions', []);
    });
    respond('/api/sources', []);
    respond('/api/reject-reasons', REASONS);
    await settle();
    element = harness.routeNativeElement as HTMLElement;
  }

  function respond(url: string, body: object): void {
    const request = http.expectOne(url);
    if (down.includes(url)) flushProblem(request, 503, 'Down');
    else request.flush(body);
  }

  /** Answers the lists, the vacancy of the current row, its group and its company until nothing more is asked. */
  async function settle(): Promise<void> {
    now += FOLLOW_UP_MS;
    for (let round = 0; round < 10; round++) {
      harness.detectChanges();
      TestBed.tick();
      await new Promise((resolve) => setTimeout(resolve));
      const reads = http.match((r) => r.method === 'GET');
      for (const read of reads.filter((r) => !r.cancelled)) {
        if (down.includes(read.request.url)) flushProblem(read, 503, 'Down');
        else answer(read.request.url, read);
      }
    }
    harness.detectChanges();
  }

  function answer(url: string, read: TestRequest): void {
    if (url === '/api/vacancies' && read.request.params.get('status') === failing) {
      read.flush(null, { status: 503, statusText: 'Down' });
    } else if (url === '/api/vacancies') {
      listReads.push(read.request.urlWithParams);
      read.flush(page(lists['apply'] ?? []));
    } else if (url === '/api/vacancies/closed') {
      listReads.push(read.request.urlWithParams);
      read.flush(page(lists['closed'] ?? []));
    } else if (url.endsWith('/cv-fit')) {
      fitReads.push(url);
      if (fitHeld) heldFits.push(read);
      else read.flush(cvFit());
    } else if (url.endsWith('/related')) {
      answerRelated(url, read);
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

  function answerRelated(url: string, read: TestRequest): void {
    if (relatedHeld) heldRelated.push(read);
    else read.flush({ id: url.split('/')[3], members: group });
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
      preparation: vacancy.status === 'shortlisted' ? null : PREPARATION,
      history: [
        {
          at: '2026-11-20T09:00:00Z',
          from: 'new',
          to: 'shortlisted',
          by: 'user',
          rules: [],
          closedReason: null,
        },
      ],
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

  function scoreBubbles(): (string | null)[] {
    return [...element.querySelectorAll('app-eval-list app-score .score')].map((score) =>
      score.getAttribute('aria-description'),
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
    fitHeld = false;
    relatedHeld = false;
    vi.restoreAllMocks();
  });

  it('opens To apply, the lists counted in the side panel without labels, Closed behind Other on a phone', async () => {
    await open('/prepare', { apply: [HALDEN, SIHLTAL], closed: [LINDWURM] });

    expect(navRows()).toEqual(['Your CV', 'To apply 2', 'Closed by the employer 1']);
    expect(element.querySelector('app-screen-nav .rows .note')).toBeNull();
    expect(element.querySelector('app-screen-nav .rows .label')).toBeNull();
    expect(element.querySelector('app-screen-nav .rows .want')).toBeNull();
    expect(texts('app-screen-nav .menu-mode .tile:not(.other)')).toEqual(['Your CV', 'To apply 2']);
    expect(texts('app-screen-nav .menu-mode .menu-label')).toEqual(['Other']);
    expect(texts('app-screen-nav .menu-mode [role=menuitemradio] .name')).toEqual([
      'Closed by the employer',
    ]);
    expect(element.querySelector('.screen-head h2')?.textContent?.trim()).toBe('To apply');
    expect(element.querySelector('app-attention')).toBeNull();
    expect(texts('app-stage-hint h2, app-stage-hint .title').join(' ')).toContain('Your turn');
    expect(texts('app-stage-hint p')).toEqual([
      'Send each application yourself, then mark it as applied. One CV serves every application: Your CV checks it without a model and, with an API key, Claude recommends what to change. The agent does the same with /jobs prepare.',
    ]);
  });

  it('marks an old preparation of the agent with a quiet pill of its status', async () => {
    await open('/prepare?list=apply', {
      apply: [HALDEN, AAREBLICK, { ...ROTSEE, status: 'preparing' }],
    });

    expect(texts('app-eval-list li app-pill')).toEqual(['Prepared', 'In work']);
  });

  it('lists the vacancies in the rows of Review: score, its breakdown and the day posted, no status pill', async () => {
    await open('/prepare?list=apply', { apply: [HALDEN, SIHLTAL] });

    expect(texts('app-eval-list .role')).toEqual(['Tech Lead Payments', 'Senior Java Engineer']);
    expect(texts('app-eval-list app-score')).toEqual(['88', '64']);
    expect(
      element.querySelector('app-eval-list app-score .score')?.getAttribute('aria-description'),
    ).toBe('+4 Lead scope; +3 Java, Spring, Kafka = 7, 88/100');
    expect(texts('app-eval-list .when')).toEqual(['· 13 Nov', '· 11 Nov']);
    expect(element.querySelector('app-eval-list app-pill')).toBeNull();
    expect(element.querySelector('app-pager')).toBeNull();
  });

  it('counts the pluses, minuses and marks of a row, saying nothing about a red flag', async () => {
    await open('/prepare?list=apply', {
      apply: [
        {
          ...HALDEN,
          plus: [
            { n: 1, text: 'Lead scope: Lead or Staff', weight: 4, label: null, found: null },
            { n: 2, text: 'Java, Spring, Kafka', weight: 3, label: null, found: null },
          ],
          minus: [{ n: 3, text: 'Commute: 3 office days', weight: -1, label: null, found: null }],
          marks: ['Language'],
        },
      ],
    });

    expect(texts('app-eval-list app-row-counts .cell')).toEqual(['+2', '−1', '?1', '']);
    expect(texts('app-eval-list app-row-counts .sr-only')).toEqual([
      '2 pluses, 1 minus, 1 mark (Language)',
    ]);
  });

  it('prints nothing for the empty counts of a row', async () => {
    await open('/prepare?list=apply', { apply: [HALDEN] });

    expect(texts('app-eval-list app-row-counts .cell')).toEqual(['', '', '', '']);
  });

  it('keeps the pill of an old preparation after the date, beside the counts', async () => {
    await open('/prepare?list=apply', { apply: [AAREBLICK] });

    expect(texts('app-eval-list .where app-pill')).toEqual(['Prepared']);
  });

  it('says in the bubble of the score when a row was shortlisted, nothing for one never shortlisted', async () => {
    await open('/prepare?list=apply', {
      apply: [
        { ...HALDEN, shortlistedAt: '2026-11-21T09:00:00Z' },
        { ...AAREBLICK, breakdown: '+4 Lead scope = 4, 86/100', shortlistedAt: null },
      ],
    });

    expect(scoreBubbles()).toEqual([
      'Shortlisted 21 Nov. +4 Lead scope; +3 Java, Spring, Kafka = 7, 88/100',
      '+4 Lead scope = 4, 86/100',
    ]);
  });

  it('shows the current row with its actions and the CV for this vacancy', async () => {
    await open('/prepare?list=apply', { apply: [HALDEN, SIHLTAL] });

    const pane = element.querySelector('app-prepare-pane') as HTMLElement;
    expect(pane.querySelector('h3')?.textContent).toBe('Tech Lead Payments');
    expect(texts('app-prepare-pane .actions button')).toEqual([
      'Mark applied',
      'Reject x',
      'Open o',
    ]);
    expect(texts('app-prepare-pane [role=tab][aria-selected=true]')).toEqual([
      'CV for this vacancy',
    ]);
    expect(pane.querySelector('app-cv-fit .chip.found')?.textContent?.trim()).toBe('Kafka');
    expect(pane.querySelector('app-company-card')).toBeNull();

    button('Open o').click();
    await harness.fixture.whenStable();

    expect(TestBed.inject(Router).url).toBe('/vacancy/v1');
  });

  it('shows the list once the CV for the current vacancy answered, which it reads once', async () => {
    fitHeld = true;
    await open('/prepare?list=apply', { apply: [HALDEN, SIHLTAL] });

    expect(element.querySelector('app-eval-list')).toBeNull();
    expect(texts('app-sheet .note')).toEqual(['Loading…']);

    fitHeld = false;
    heldFits.forEach((read) => read.flush(cvFit()));
    await settle();

    expect(texts('app-eval-list .role')).toEqual(['Tech Lead Payments', SIHLTAL.role]);
    expect(element.querySelector('app-cv-fit .chip.found')?.textContent?.trim()).toBe('Kafka');
    expect(fitReads).toEqual(['/api/vacancies/v1/cv-fit']);
  });

  it('shows the pane once the similar postings of its vacancy answered', async () => {
    relatedHeld = true;
    await open('/prepare?list=apply', { apply: [HALDEN] });

    expect(element.querySelector('app-prepare-pane')).toBeNull();
    expect(texts('app-sheet .note')).toEqual(['Loading…']);

    relatedHeld = false;
    heldRelated.forEach((read) => read.flush({ id: 'v1', members: [] }));
    await settle();

    expect(element.querySelector('app-prepare-pane h3')?.textContent).toBe('Tech Lead Payments');
  });

  it('offers the similar postings in the head of the pane and opens them with r', async () => {
    await open('/prepare?list=apply', { apply: [HALDEN] }, [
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

  it('opens the Vacancy tab from the address, keeps it in the address and on the next row', async () => {
    await open('/prepare?list=apply&tab=vacancy', { apply: [HALDEN, SIHLTAL] });
    const router = TestBed.inject(Router);

    expect(element.querySelector('app-prepare-pane app-company-card')?.textContent).toContain(
      'Card acquirer for Swiss merchants.',
    );

    await press('j');

    expect(router.url).toBe('/prepare?list=apply&id=v2&tab=vacancy');
    expect(element.querySelector('app-prepare-pane app-vacancy-text')).not.toBeNull();

    button('CV for this vacancy').click();
    await settle();

    expect(router.url).toBe('/prepare?list=apply&id=v2');
    expect(element.querySelector('app-prepare-pane app-cv-fit')).not.toBeNull();
  });

  it('moves with j and k and opens the vacancy with o', async () => {
    await open('/prepare?list=apply', { apply: [HALDEN, SIHLTAL] });
    const router = TestBed.inject(Router);

    await press('j');

    expect(router.url).toBe('/prepare?list=apply&id=v2');
    expect(element.querySelector('app-prepare-pane h3')?.textContent).toBe('Senior Java Engineer');

    await press('o');

    expect(router.url).toBe('/vacancy/v2');
  });

  it('puts the first list with rows into the address and keeps the lists when a row is picked', async () => {
    await open('/prepare', { apply: [HALDEN, SIHLTAL] });
    expect(TestBed.inject(Router).url).toBe('/prepare?list=apply');
    listReads = [];

    await press('j');

    expect(TestBed.inject(Router).url).toBe('/prepare?list=apply&id=v2');
    expect(listReads).toEqual([]);
    expect(texts('app-eval-list .role')).toEqual(['Tech Lead Payments', 'Senior Java Engineer']);
  });

  describe('Mark applied', () => {
    it('asks first, then marks the vacancy applied and dims its row with what happened', async () => {
      await open('/prepare?list=apply', { apply: [AAREBLICK, ROTSEE] });

      expect(texts('app-prepare-pane .actions button')).toEqual([
        'Mark applied',
        'Reject x',
        'Open o',
      ]);
      button('Mark applied').click();
      const question = await vi.waitFor(() => TestBed.inject(Confirmation).question()!);
      expect(question).toEqual({
        title: 'Mark as applied?',
        text: 'Staff Software Engineer at Aareblick Health AG moves to Applied, dated today. This cannot be taken back.',
        confirm: 'Mark applied',
      });
      TestBed.inject(Confirmation).answer(true);
      const request = await patch('v3');
      expect(request.request.body).toEqual({ status: 'applied' });
      request.flush(detail({ id: 'v3', status: 'applied' }));
      await settle();

      expect(texts('app-eval-list li.decided .outcome')).toEqual(['Applied today.']);
      expect(texts('app-prepare-pane .state-note > span')).toEqual(['Applied today.']);
      expect(element.querySelector('app-prepare-pane .actions a')?.getAttribute('href')).toBe(
        '/applied?vacancy=v3',
      );
      expect(navRows()[1]).toBe('To apply 1');
    });

    it('sends nothing when the question is cancelled', async () => {
      await open('/prepare?list=apply', { apply: [AAREBLICK] });

      await markApplied(false);
      await settle();

      expect(http.match({ method: 'PATCH' })).toEqual([]);
      expect(element.querySelector('app-eval-list li.decided')).toBeNull();
    });

    it('says why the server refused on 409 and reads the vacancy and its list again', async () => {
      await open('/prepare?list=apply', { apply: [AAREBLICK] });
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
      expect(element.querySelector('app-eval-list li.decided')).toBeNull();
      expect(listReads).toEqual([
        '/api/vacancies?page=0&status=shortlisted&status=preparing&status=prepared',
      ]);
      expect(vacancyReads).toEqual(['/api/vacancies/v3']);
    });

    it('takes a shortlisted vacancy straight to applied', async () => {
      await open('/prepare?list=apply', { apply: [HALDEN] });

      await markApplied(true);
      const request = await patch('v1');
      expect(request.request.body).toEqual({ status: 'applied' });
      request.flush(detail({ id: 'v1', status: 'applied' }));
      await settle();

      expect(texts('app-eval-list li.decided .outcome')).toEqual(['Applied today.']);
      expect(texts('app-prepare-pane .actions .btn')).toEqual(['Show in Applied', 'Open o']);
    });
  });

  describe('Recommendations refused', () => {
    async function startAdvice(body?: Record<string, unknown>): Promise<void> {
      (element.querySelector('app-cv-advice button') as HTMLButtonElement).click();
      flushProblem(
        await vi.waitFor(() => http.expectOne({ method: 'POST', url: '/api/vacancies/v3/cv-fit' })),
        409,
        body ? 'Claude is already reading your CV.' : REFUSAL,
        body,
      );
      await settle();
    }

    const REFUSAL = 'Recommendations for a vacancy are written only in Prepare; status: Rejected';

    it('reads the vacancy and its list again after a status refusal and keeps the refusal', async () => {
      await open('/prepare?list=apply', { apply: [AAREBLICK] });
      listReads = [];
      vacancyReads = [];
      lists = { closed: [AAREBLICK] };

      await startAdvice();

      expect(listReads).toEqual([
        '/api/vacancies?page=0&status=shortlisted&status=preparing&status=prepared',
      ]);
      expect(vacancyReads).toEqual(['/api/vacancies/v3']);
      expect(texts('.notice-error')).toEqual([`Staff Software Engineer: ${REFUSAL}`]);
    });

    it('reads nothing again when the call already runs in another tab', async () => {
      await open('/prepare?list=apply', { apply: [AAREBLICK] });
      listReads = [];
      vacancyReads = [];

      await startAdvice({ runIds: ['run-1'] });

      expect(listReads).toEqual([]);
      expect(vacancyReads).toEqual([]);
    });
  });

  describe('Reject', () => {
    it('picks a reason with x and a number, dims the row and skips it with j and k', async () => {
      await open('/prepare?list=apply', { apply: [HALDEN, SIHLTAL] });

      await press('x');
      expect(element.querySelector('app-reason-picker')).not.toBeNull();
      document.body.dispatchEvent(new KeyboardEvent('keydown', { key: '1', bubbles: true }));
      const request = await patch('v1');
      expect(request.request.body).toEqual({ status: 'rejected', reason: 'commute' });
      request.flush(detail({ id: 'v1', status: 'rejected' }));
      await settle();

      expect(texts('app-eval-list li.decided .outcome')).toEqual(['Rejected: commute.']);
      expect(texts('app-prepare-pane .state-note > span')).toEqual(['Rejected: commute.']);
      expect(texts('app-prepare-pane .actions .btn')).toEqual(['Show in Rejected', 'Open o']);

      await press('j');
      await press('k');

      expect(TestBed.inject(Router).url).toBe('/prepare?list=apply&id=v2');
    });

    it('closes the reasons with Esc without a request', async () => {
      await open('/prepare?list=apply', { apply: [HALDEN] });

      await press('x');
      await press('Escape');

      expect(element.querySelector('app-reason-picker')).toBeNull();
      expect(http.match({ method: 'PATCH' })).toEqual([]);
    });
  });

  describe('a repeated press', () => {
    const confirmation = () => TestBed.inject(Confirmation);
    const reason = () => element.querySelector<HTMLButtonElement>('app-reason-picker button');
    const url = () => TestBed.inject(Router).url;

    function click(control: HTMLElement | null | undefined, detail: number): void {
      control?.dispatchEvent(new MouseEvent('click', { detail, bubbles: true, cancelable: true }));
      TestBed.tick();
    }

    function keydown(key: string, repeat = false): void {
      document.body.dispatchEvent(
        new KeyboardEvent('keydown', { key, repeat, bubbles: true, cancelable: true }),
      );
      TestBed.tick();
    }

    /** The two clicks of a double click on what is at the place of the control then; the second may find nothing. */
    function doubleClick(find: () => HTMLElement | null | undefined): () => void {
      let detail = 2;
      return () => {
        detail = detail === 1 ? 2 : 1;
        click(find(), detail);
      };
    }

    function fail(request: TestRequest, status: 409 | 500 | 0): void {
      if (status === 0) request.error(new ProgressEvent('error'));
      else if (status === 409) flushProblem(request, status, 'Changed meanwhile.');
      else request.flush(null, { status, statusText: 'Internal Server Error' });
    }

    async function asked(): Promise<void> {
      await vi.waitFor(() => expect(confirmation().question()).not.toBeNull());
    }

    it('asks once for a double click on Mark applied, sends once, and opens nothing under the pointer', async () => {
      await open('/prepare?list=apply', { apply: [AAREBLICK, ROTSEE] });
      const ask = vi.spyOn(confirmation(), 'ask');
      const before = url();

      click(button('Mark applied'), 1);
      click(button('Mark applied'), 2);
      await asked();
      click(button('Mark applied'), 1);
      confirmation().answer(true);
      (await patch('v3')).flush(detail({ id: 'v3', status: 'applied' }));
      await new Promise((resolve) => setTimeout(resolve));
      harness.detectChanges();
      click(element.querySelector<HTMLElement>('app-prepare-pane .actions a'), 1);
      await settle();

      expect(ask).toHaveBeenCalledTimes(1);
      expect(url()).toBe(before);
      expect(texts('app-prepare-pane .state-note > span')).toEqual(['Applied today.']);
    });

    it('holds Mark applied and Reject while the question is open and while its request is in flight', async () => {
      await open('/prepare?list=apply', { apply: [AAREBLICK] });
      const mark = button('Mark applied');
      mark.focus();

      click(mark, 1);
      await asked();
      harness.detectChanges();
      const held = () =>
        [button('Mark applied'), button('Reject x')].map((b) => [
          b.getAttribute('aria-disabled'),
          b.getAttribute('aria-busy'),
          b.disabled,
        ]);
      expect(held()).toEqual([
        ['true', 'true', false],
        ['true', 'true', false],
      ]);
      expect(document.activeElement).toBe(mark);
      confirmation().answer(true);
      const request = await patch('v3');
      click(button('Reject x'), 1);
      keydown('x');
      harness.detectChanges();

      expect(element.querySelector('app-reason-picker')).toBeNull();
      expect(held()[1]).toEqual(['true', 'true', false]);
      request.flush(detail({ id: 'v3', status: 'applied' }));
      await settle();
      http.expectNone({ method: 'PATCH' });
    });

    it.each([409, 500, 0] as const)(
      'offers Mark applied again after a %i, without a second request or message',
      async (status) => {
        await open('/prepare?list=apply', { apply: [AAREBLICK] });

        click(button('Mark applied'), 1);
        await asked();
        confirmation().answer(true);
        fail(await patch('v3'), status);
        await settle();
        const refused = texts('.notice-error');
        click(button('Mark applied'), 1);
        await asked();
        confirmation().answer(true);
        (await patch('v3')).flush(detail({ id: 'v3', status: 'applied' }));
        await settle();

        expect(refused).toHaveLength(1);
        expect(texts('.notice-error')).toEqual([]);
        expect(texts('app-prepare-pane .state-note > span')).toEqual(['Applied today.']);
      },
    );

    it('rejects once for a double click on a reason, also after a refusal', async () => {
      await open('/prepare?list=apply', { apply: [HALDEN, SIHLTAL] });
      const press = doubleClick(reason);

      const request = await expectOneRequestPerPress({
        http,
        request: { method: 'PATCH', url: '/api/vacancies/v1/status' },
        press: () => {
          if (!reason()) click(button('Reject x'), 1);
          press();
        },
        settle,
      });
      expect(request.request.body).toEqual({ status: 'rejected', reason: 'commute' });
      request.flush(detail({ id: 'v1', status: 'rejected' }));
      await settle();

      expect(texts('app-eval-list li.decided .outcome')).toEqual(['Rejected: commute.']);
    });

    it('rejects once for x and a held 1', async () => {
      await open('/prepare?list=apply', { apply: [HALDEN] });
      let repeat = true;

      const request = await expectOneRequestPerPress({
        http,
        request: { method: 'PATCH', url: '/api/vacancies/v1/status' },
        press: () => {
          repeat = !repeat;
          if (!reason()) keydown('x');
          harness.detectChanges();
          keydown('1', repeat);
        },
        settle,
      });
      request.flush(detail({ id: 'v1', status: 'rejected' }));
      await settle();

      expect(texts('app-prepare-pane .state-note > span')).toEqual(['Rejected: commute.']);
    });

    it('stays on Prepare when the second click lands on Show in Rejected', async () => {
      await open('/prepare?list=apply', { apply: [HALDEN] });
      const before = url();
      click(button('Reject x'), 1);
      harness.detectChanges();

      click(reason(), 1);
      (await patch('v1')).flush(detail({ id: 'v1', status: 'rejected' }));
      await new Promise((resolve) => setTimeout(resolve));
      harness.detectChanges();
      click(element.querySelector<HTMLElement>('app-prepare-pane .actions a'), 1);
      await settle();

      expect(url()).toBe(before);
    });
  });

  describe('Closed by the employer', () => {
    it('lists the closed vacancies of 30 days with the day of closing, and Open alone', async () => {
      await open('/prepare?list=closed', { closed: [LINDWURM] });

      expect(listReads).toContain('/api/vacancies/closed?page=0');
      expect(texts('.screen-head h2')).toEqual(['Closed by the employer last 30 days']);
      expect(texts('app-eval-list .when')).toEqual(['· closed 14 Nov']);
      expect(scoreBubbles()[0]).toMatch(/^Closed 14 Nov\./);
      expect(texts('app-prepare-pane .actions .btn')).toEqual(['Open o']);
      expect(element.querySelector('app-prepare-pane [role=tablist]')).toBeNull();
      expect(element.querySelector('app-attention')).toBeNull();

      await press('x');

      expect(element.querySelector('app-reason-picker')).toBeNull();
    });

    it('is never opened first and its empty state leads nowhere', async () => {
      await open('/prepare?list=closed', { apply: [HALDEN] });

      expect(element.querySelector('app-empty-state h3')?.textContent).toBe(
        'Nothing closed lately',
      );
      expect(element.querySelector('app-empty-state button')).toBeNull();
    });
  });

  it('leads to Review when nothing is shortlisted', async () => {
    await open('/prepare', {});

    expect(element.querySelector('.screen-head h2')?.textContent?.trim()).toBe('To apply');
    expect(element.querySelector('app-empty-state h3')?.textContent).toBe('Nothing to apply to');
    expect(element.querySelector('app-sheet .sheet.no-pane')).not.toBeNull();
    const go = element.querySelector('app-empty-state button') as HTMLButtonElement;
    expect(go.textContent?.trim()).toBe('Go to Review');

    go.click();
    await harness.fixture.whenStable();

    expect(TestBed.inject(Router).url).toBe('/review');
  });

  describe('Your CV', () => {
    it('opens above the lists with the file and what an ATS sees', async () => {
      await open('/prepare?list=cv', { apply: [HALDEN] });

      expect(element.querySelector('app-cv-panel h2')?.textContent).toBe('Your CV');
      expect(texts('app-cv-panel .file b')).toEqual(['CV_Mira_Beispiel.pdf']);
      expect(element.querySelector('app-eval-list')).toBeNull();
      expect(
        element.querySelector('app-screen-nav .rows button[aria-current=page] .name')?.textContent,
      ).toContain('Your CV');
    });

    it('opens by itself when nothing waits and there is no CV', async () => {
      cv = cvResponse(null);

      await open('/prepare', {});

      expect(TestBed.inject(Router).url).toBe('/prepare?list=cv');
      expect(element.querySelector('app-screen-nav .want')).toBeNull();
      expect(texts('app-cv-panel .drop h3')).toEqual(['Add your CV']);
    });

    it('leaves the lists first while a vacancy waits without a CV, the CV one row above them', async () => {
      cv = cvResponse(null);

      await open('/prepare', { apply: [HALDEN] });

      expect(TestBed.inject(Router).url).toBe('/prepare?list=apply');
      expect(navRows()[0]).toBe('Your CV');
      expect(texts('app-attention .text')).toEqual([
        'No CV yet: vacancies are not compared with it.',
      ]);
      expect(element.querySelector('app-attention a.btn')?.getAttribute('href')).toBe(
        '/prepare?list=cv',
      );
      expect(element.querySelector('app-prepare-pane [role=tablist]')).toBeNull();
      expect(element.querySelector('app-prepare-pane app-vacancy-text')).not.toBeNull();
    });

    it('says a CV of pictures has no text in one row above the list', async () => {
      cv = cvResponse(
        storedCv({
          findings: [finding({ key: 'extraction', severity: 'fail', level: 'none', chars: 0 })],
        }),
      );

      await open('/prepare?list=apply', { apply: [HALDEN] });

      expect(texts('app-attention .text')).toEqual([
        'Your CV has no text: vacancies are not compared with it.',
      ]);
      expect(texts('app-attention a.btn')).toEqual(['Upload a text PDF']);
      expect(element.querySelector('app-prepare-pane app-cv-fit')).toBeNull();
    });

    it('opens the lists when the CV cannot be read', async () => {
      cvDown = true;

      await open('/prepare', {});

      expect(TestBed.inject(Router).url).toBe('/prepare?list=apply');
      expect(navRows()[0]).toBe('Your CV');
      expect(texts('app-load-problem .text')).toEqual(['The server failed; its log says why.']);
    });

    it('says a CV that cannot be read above To apply and reads it again on Retry', async () => {
      cvDown = true;
      await open('/prepare?list=apply', { apply: [HALDEN] });

      expect(texts('app-load-problem .text')).toEqual(['The server failed; its log says why.']);
      expect(element.querySelector('app-prepare-pane [role=tablist]')).toBeNull();

      cvDown = false;
      (element.querySelector('app-load-problem button') as HTMLButtonElement).click();
      await settle();

      expect(element.querySelector('app-load-problem')).toBeNull();
      expect(texts('app-prepare-pane [role=tab][aria-selected=true]')).toEqual([
        'CV for this vacancy',
      ]);
    });

    it('says nothing about an unread CV on Closed', async () => {
      cvDown = true;

      await open('/prepare?list=closed', { closed: [LINDWURM] });

      expect(element.querySelector('app-load-problem')).toBeNull();
    });
  });

  it('says why a list could not be read', async () => {
    failing = 'shortlisted';
    await open('/prepare?list=apply', {});

    expect(texts('app-load-problem .text')).toEqual(['The server failed; its log says why.']);
    expect(element.querySelector('app-sheet .sheet.no-pane')).not.toBeNull();
  });

  it('says one line for a list and a CV that both failed, whose Retry reads both', async () => {
    failing = 'shortlisted';
    cvDown = true;
    await open('/prepare?list=apply', {});

    expect(texts('app-load-problem .text')).toEqual(['The server failed; its log says why.']);

    failing = null;
    cvDown = false;
    lists = { apply: [HALDEN] };
    (element.querySelector('app-load-problem button') as HTMLButtonElement).click();
    await settle();

    expect(element.querySelector('app-load-problem')).toBeNull();
    expect(texts('app-prepare-pane [role=tab][aria-selected=true]')).toEqual([
      'CV for this vacancy',
    ]);
  });

  describe('a failed read', () => {
    const APPLY = { apply: [HALDEN, SIHLTAL] };
    const URL = '/prepare?list=apply&id=v1&tab=vacancy';

    afterEach(() => (down = []));

    async function retry(): Promise<void> {
      element.querySelector<HTMLButtonElement>('app-load-problem button')!.click();
      await settle();
    }

    it('says why the vacancy of the row is missing, and Retry reads it', async () => {
      down = ['/api/vacancies/v1'];
      await open(URL, APPLY);
      expect(texts('app-load-problem .text')).toEqual([en.problem.serverFailed]);
      expect(element.querySelector('app-prepare-pane')).toBeNull();
      expect(element.textContent).not.toContain('Loading');

      down = [];
      await retry();

      expect(texts('app-load-problem .text')).toEqual([]);
      expect(element.querySelector('app-prepare-pane h3')?.textContent).toBe('Tech Lead Payments');
    });

    it('says why the company card is missing, and Retry reads the company', async () => {
      down = ['/api/companies/c1'];
      await open(URL, APPLY);
      expect(texts('app-prepare-pane app-load-problem .text')).toEqual([en.problem.serverFailed]);
      expect(element.querySelector('app-prepare-pane app-company-card')).toBeNull();

      down = [];
      await retry();

      expect(texts('app-load-problem .text')).toEqual([]);
      expect(element.querySelector('app-prepare-pane app-company-card')).not.toBeNull();
    });

    it('keeps the list and the pane without the criteria, sources and reasons', async () => {
      down = ['/api/criteria/versions', '/api/sources', '/api/reject-reasons'];
      await open(URL, APPLY);
      expect(texts('app-load-problem .text')).toEqual([en.problem.serverFailed]);
      expect(element.querySelectorAll('app-eval-list li')).toHaveLength(2);
      expect(element.querySelector('app-prepare-pane')).not.toBeNull();

      down = [];
      element.querySelector<HTMLButtonElement>('app-load-problem button')!.click();
      TestBed.tick();

      for (const url of ['/api/criteria/versions', '/api/sources', '/api/reject-reasons']) {
        http.expectOne(url).flush([]);
      }
      await settle();
      expect(texts('app-load-problem .text')).toEqual([]);
    });
  });
});
