import {
  HttpTestingController,
  provideHttpClientTesting,
  TestRequest,
} from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router, withComponentInputBinding } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { run } from '../collect/test-data';
import { PipelineStore } from '../pipeline/pipeline-store';
import { attention, PIPELINE, withBuiltIn } from '../pipeline/test-data';
import { flushProblem } from '../api/problem-testing';
import { expectBusy, expectIdle } from '../api/write-testing';
import { Pipeline } from '../api/pipeline';
import { Run, SkippedVacancy } from '../api/run';
import { BuiltInRun } from './built-in-run';
import { AiTask, ProviderKind } from '../api/model';
import { company, detail, summary } from '../review/test-data';
import { EvaluatePage } from './evaluate-page';
import { evaluationDays } from './runs-view';
import { builtIn, builtInRunOf, modelCallOf, NO_JOURNAL, SONNET } from './test-data';
import { ModelCalls } from '../api/model-calls';
import { OPTIONS } from '../settings/ai/plan-testing';
import { en } from '../i18n/en';
import { Formats } from '../i18n/i18n';
import { ru } from '../i18n/ru';

const F = new Formats('en-GB');

type JournalAnswer = (request: TestRequest) => void;
const isJournal = (request: { readonly url: string }) => request.url.endsWith('/model-calls');

function page<T>(items: T[]) {
  return { items, page: 0, size: 50, total: items.length };
}

const CRITERIA = {
  version: 3,
  createdAt: '2026-11-15T10:00:00Z',
  hardRules: [
    { key: 'language', label: 'Language', fail: 'German C1', pass: 'English', unclear: null },
  ],
  plus: [],
  minus: [],
  lowest: 0,
  highest: 0,
  bands: [],
  notes: '',
};

const VERSION_2 = {
  ...CRITERIA,
  version: 2,
  hardRules: [
    {
      key: 'office',
      label: 'Office',
      unclear: 'The office mode is not stated',
      fail: null,
      pass: null,
    },
  ],
};

type RunTask = BuiltInRun['tasks'][number];

describe('EvaluatePage', () => {
  let http: HttpTestingController;
  let harness: RouterTestingHarness;
  let element: HTMLElement;

  async function open(url: string, pipelineFirst = true): Promise<void> {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClientTesting(),
        provideRouter(
          [
            { path: 'evaluate', component: EvaluatePage },
            { path: 'vacancy/:id', children: [] },
          ],
          withComponentInputBinding(),
        ),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    harness = await RouterTestingHarness.create();
    void harness.navigateByUrl(url);
    await vi.waitFor(() => http.expectOne('/api/criteria').flush(CRITERIA));
    if (pipelineFirst) http.expectOne('/api/pipeline').flush(PIPELINE);
    element = harness.routeNativeElement as HTMLElement;
  }

  async function answer(url: string, body: object): Promise<void> {
    await vi.waitFor(() => {
      TestBed.tick();
      http.expectOne(url).flush(body);
    });
  }

  function texts(selector: string): string[] {
    return [...element.querySelectorAll(selector)].map((node) =>
      [...node.childNodes]
        .filter((child) => child.nodeType !== Node.COMMENT_NODE)
        .map((child) => child.textContent)
        .join(' ')
        .replace(/\s+/g, ' ')
        .trim(),
    );
  }

  /** The names of the chips of the pane, without the words a screen reader hears before them. */
  function chips(): string[] {
    return [...element.querySelectorAll('[pane] app-chip')].map(
      (chip) => chip.querySelector('.sr-only')?.nextSibling?.textContent?.trim() ?? '',
    );
  }

  /** The bubble of the Filtered fact: when, by whom and by which criteria. */
  function filteredTip(): string {
    return element.querySelector('app-fact-grid .dotted')?.getAttribute('aria-description') ?? '';
  }

  function phoneTiles(): string[] {
    return texts('app-screen-nav .menu-mode > .tile');
  }

  function phoneMenu(): string[] {
    return texts('app-screen-nav .menu > *');
  }

  function rowPills(): string[][] {
    return [...element.querySelectorAll('app-eval-list li')].map((li) =>
      [...li.querySelectorAll('app-pill')].map((pill) => pill.textContent?.trim() ?? ''),
    );
  }

  async function render(): Promise<void> {
    TestBed.tick();
    http.match('/api/pipeline').forEach((request) => request.flush(PIPELINE));
    http.match(isJournal).forEach((request) => request.flush(NO_JOURNAL));
    await harness.fixture.whenStable();
    harness.detectChanges();
  }

  afterEach(() => {
    http.match('/api/pipeline');
    http.verify();
  });

  it.each(['/evaluate', '/evaluate?view=nothing'])(
    'opens To evaluate at %s and marks it in the menu',
    async (url) => {
      await open(url);
      await answer('/api/vacancies?page=0&status=fetched&status=passed', page([]));
      await answer('/api/sources', []);
      await answer('/api/evaluation/skipped', []);
      await render();

      expect(element.querySelector('app-waiting-view')).not.toBeNull();
      expect(element.querySelector('app-screen-nav .rows [aria-current]')?.textContent).toContain(
        'To evaluate',
      );
    },
  );

  it('counts all filtered vacancies once, though one may count under several rules', async () => {
    await open('/evaluate?view=filtered');
    await answer('/api/vacancies?page=0&status=filtered', page([]));
    await answer('/api/sources', []);
    await answer('/api/criteria/versions', []);
    await render();

    expect(phoneMenu().slice(0, 3)).toEqual(['Filtered by rule', 'Language 20', 'Level 13']);
  });

  it('names every rule of a filtered vacancy in its row, its facts and a quote of each', async () => {
    await open('/evaluate?view=filtered');
    await answer(
      '/api/vacancies?page=0&status=filtered',
      page([
        summary({ rules: ['level', 'language'] }),
        summary({ id: 'v2', rules: ['contract', 'level', 'language'] }),
      ]),
    );
    await answer('/api/sources', []);
    await answer('/api/criteria/versions', []);
    await answer(
      '/api/vacancies/v1',
      detail({
        status: 'filtered',
        filter: {
          verdict: 'reject',
          rules: [
            { criterion: 'level', quote: 'Junior', found: null },
            { criterion: 'language', quote: 'Deutsch zwingend', found: null },
          ],
          unconfirmed: [],
          step: 'filter',
        },
        text: 'Junior Entwickler\n- Deutsch zwingend erforderlich',
      }),
    );
    await render();

    expect(texts('app-eval-list li app-pill')).toEqual(['Level, Language', 'Contract +2']);
    expect(chips()).toEqual(['Level', 'Language']);
    expect(texts('app-quote blockquote')).toEqual(['Junior', 'Deutsch zwingend']);
    expect(
      [...element.querySelectorAll('app-vacancy-text mark')].map((mark) => mark.textContent),
    ).toEqual(['Junior', 'Deutsch zwingend']);
  });

  it('lists filtered out by criterion, rated by band, waiting and runs in the side panel', async () => {
    await open('/evaluate?view=filtered');
    await answer('/api/vacancies?page=0&status=filtered', page([]));
    await answer('/api/sources', []);
    await answer('/api/criteria/versions', []);
    await render();

    const items = [...element.querySelectorAll('app-screen-nav .rows button')].map((b) =>
      [b.querySelector('.name')?.textContent, b.querySelector('.n')?.textContent].join(' ').trim(),
    );
    expect(items).toEqual([
      'Filtered 31',
      'Language 20',
      'Level 13',
      'Rated 42',
      'Green 6',
      'Yellow 18',
      'Red 15',
      'Watch list 3',
      'To evaluate 9',
      'Runs',
    ]);
    expect(element.querySelector('app-empty-state h3')?.textContent).toBe('Nothing filtered');
    expect(phoneTiles()).toEqual(['Filtered 31', 'Rated 42', 'To evaluate 9', '··· Other lists']);
    expect(phoneMenu()).toEqual([
      'Filtered by rule',
      'Language 20',
      'Level 13',
      'Rated by band',
      'Green 6',
      'Yellow 18',
      'Red 15',
      'Watch list 3',
      'History',
      'Runs',
    ]);
  });

  it('opens To evaluate from an old link to the skipped vacancies', async () => {
    await open('/evaluate?view=skipped');
    await answer('/api/vacancies?page=0&status=fetched&status=passed', page([]));
    await answer('/api/sources', []);
    await answer('/api/evaluation/skipped', []);
    await render();

    expect(element.querySelector('app-waiting-view h2')?.textContent).toBe('To evaluate');
    expect(element.querySelector('app-screen-nav .rows [aria-current]')?.textContent).toContain(
      'To evaluate',
    );
  });

  it('puts the bands in the menu of a phone, each with the dot of its colour, the picked one on its button', async () => {
    await open('/evaluate?view=rated&key=green');
    await answer(
      '/api/vacancies?page=0&status=new&status=shortlisted&status=rejected&status=preparing&status=prepared&status=applied&status=closed&group=green',
      page([]),
    );
    await answer('/api/sources', []);
    await answer('/api/criteria/versions', []);
    await render();

    expect(phoneTiles().at(-1)).toBe('Green 6');
    expect(element.querySelector('.menu-mode .other')?.getAttribute('aria-current')).toBe('page');
    expect(element.querySelector('.menu [aria-checked="true"]')?.textContent).toContain('Green');
    expect(
      [...element.querySelectorAll('.menu [role=menuitemradio] .dot')]
        .map((dot) => (dot as HTMLElement).style.background)
        .slice(2, 6),
    ).toEqual(['var(--plus)', 'var(--yellow-fill)', 'var(--red)', 'var(--faint)']);
  });

  it('names the rules by their keys when the versions of the criteria cannot be read', async () => {
    await open('/evaluate?view=filtered');
    await answer(
      '/api/vacancies?page=0&status=filtered',
      page([summary({ status: 'filtered', rules: ['language'] })]),
    );
    await answer('/api/sources', []);
    await vi.waitFor(() => {
      TestBed.tick();
      http.expectOne('/api/criteria/versions').flush(null, { status: 500, statusText: 'Down' });
    });
    await answer(
      '/api/vacancies/v1',
      detail({
        status: 'filtered',
        filter: {
          verdict: 'reject',
          rules: [{ criterion: 'language', quote: 'Deutsch zwingend', found: null }],
          unconfirmed: [],
          step: 'filter',
        },
      }),
    );
    await render();

    expect(element.querySelector('.screen-head h2')?.textContent).toBe('Filtered');
    expect(texts('app-eval-list app-pill')).toEqual(['Language']);
    expect(chips()).toEqual(['Language']);
  });

  it('shows the quote of a filtered vacancy marked in its text, its marks as badges, and returns it to the queue', async () => {
    await open('/evaluate?view=filtered&key=language');
    await answer('/api/vacancies?page=0&status=filtered&criterion=language', page([summary()]));
    await answer('/api/sources', []);
    await answer('/api/criteria/versions', [VERSION_2]);
    await answer(
      '/api/vacancies/v1',
      detail({
        status: 'filtered',
        criteriaVersion: 2,
        filter: {
          verdict: 'reject',
          rules: [{ criterion: 'language', quote: 'Deutsch zwingend', found: null }],
          unconfirmed: [],
          step: 'filter',
        },
        marks: [
          { key: 'office', text: null },
          { key: 'other', text: 'Client name not given' },
        ],
        text: 'Profil\n- Deutsch zwingend erforderlich',
      }),
    );
    await render();

    expect(chips()).toEqual(['Language', 'Office', 'Client name not given']);
    expect(
      [...element.querySelectorAll('[pane] app-chip .mark')].map((chip) =>
        chip.getAttribute('aria-description'),
      ),
    ).toEqual(['The office mode is not stated', "The agent's own words: no hard rule fit."]);
    expect(element.querySelector('.screen-head h2')?.textContent).toBe('Language');
    expect(element.querySelectorAll('app-eval-list app-pill')).toHaveLength(0);
    expect(element.querySelector('app-quote')?.textContent).toContain('Deutsch zwingend');
    expect(element.querySelector('app-vacancy-text mark')?.textContent).toBe('Deutsch zwingend');
    expect(element.querySelector('app-fact-grid')?.textContent).toContain(
      'version 2, older than the current one',
    );
    expect(filteredTip()).toContain('agent, filter step');

    (element.querySelector('.actions button') as HTMLButtonElement).click();
    const patch = await vi.waitFor(() =>
      http.expectOne({ method: 'PATCH', url: '/api/vacancies/v1/status' }),
    );
    expect(patch.request.body).toEqual({ status: 'fetched' });
    patch.flush(detail({ status: 'fetched' }));
    await answer('/api/vacancies?page=0&status=filtered&criterion=language', page([]));
    await render();

    expect(element.querySelector('[aria-live]')?.textContent).toContain(
      'Tech Lead Payments is back in the queue of the filters.',
    );
    await render();
    expect(document.activeElement).toBe(element.querySelector('[list] [aria-live] .message'));
  });

  it('says that the card filtered the vacancy out and returns it for its text', async () => {
    await open('/evaluate?view=filtered&key=level');
    await answer('/api/vacancies?page=0&status=filtered&criterion=level', page([summary()]));
    await answer('/api/sources', []);
    await answer('/api/criteria/versions', []);
    await answer(
      '/api/vacancies/v1',
      detail({
        status: 'filtered',
        text: null,
        filter: {
          verdict: 'reject',
          rules: [{ criterion: 'level', quote: 'Junior', found: null }],
          unconfirmed: [],
          step: 'card',
        },
      }),
    );
    await render();

    expect(element.querySelector('[pane]')?.textContent).toContain('Filtered by the card.');
    expect(element.querySelector('app-quote')?.textContent).toContain('Junior');
    expect(element.querySelector('app-vacancy-text')?.textContent?.trim()).toBe(
      'The text was not loaded.',
    );
    expect(filteredTip()).toContain('card check');

    (element.querySelector('.actions button') as HTMLButtonElement).click();
    (
      await vi.waitFor(() => http.expectOne({ method: 'PATCH', url: '/api/vacancies/v1/status' }))
    ).flush(detail({ status: 'discovered' }));
    await answer('/api/vacancies?page=0&status=filtered&criterion=level', page([]));
    await render();

    expect(element.querySelector('[aria-live]')?.textContent).toContain(
      'Tech Lead Payments is back in the queue: the next collection loads its text.',
    );
  });

  it('sends one return to the queue for two presses, busy and focused while it runs, and again after a 500', async () => {
    await open('/evaluate?view=filtered&key=language');
    await answer('/api/vacancies?page=0&status=filtered&criterion=language', page([summary()]));
    await answer('/api/sources', []);
    await answer('/api/criteria/versions', [VERSION_2]);
    await answer('/api/vacancies/v1', detail({ status: 'filtered', criteriaVersion: 2 }));
    await render();
    const back = () => element.querySelector('.actions button') as HTMLButtonElement;
    const PATCH = { method: 'PATCH', url: '/api/vacancies/v1/status' };
    back().focus();

    back().click();
    back().click();
    const first = await vi.waitFor(() => http.expectOne(PATCH));
    TestBed.tick();
    expectBusy(back());
    expect(document.activeElement).toBe(back());
    first.flush(null, { status: 500, statusText: 'Down' });
    await vi.waitFor(() => {
      TestBed.tick();
      expectIdle(back());
    });

    back().click();
    (await vi.waitFor(() => http.expectOne(PATCH))).flush(detail({ status: 'fetched' }));
    await answer('/api/vacancies?page=0&status=filtered&criterion=language', page([]));
    await render();
  });

  it('tells a vacancy the rating filtered out by a quote from its city', async () => {
    await open('/evaluate?view=filtered&key=country');
    await answer('/api/vacancies?page=0&status=filtered&criterion=country', page([summary()]));
    await answer('/api/sources', []);
    await answer('/api/criteria/versions', []);
    await answer(
      '/api/vacancies/v1',
      detail({
        status: 'filtered',
        city: 'Bangalore',
        filter: {
          verdict: 'reject',
          rules: [{ criterion: 'country', quote: 'Bangalore', found: null }],
          unconfirmed: [],
          step: 'rating',
        },
      }),
    );
    await render();

    expect(chips()).toEqual(['Country']);
    expect(filteredTip()).toContain('agent, rating step');
  });

  it('names the built-in run that filtered a vacancy out', async () => {
    await open('/evaluate?view=filtered&key=country');
    await answer('/api/vacancies?page=0&status=filtered&criterion=country', page([summary()]));
    await answer('/api/sources', []);
    await answer('/api/criteria/versions', []);
    await answer(
      '/api/vacancies/v1',
      detail({
        status: 'filtered',
        filter: {
          verdict: 'reject',
          rules: [{ criterion: 'country', quote: 'Bangalore', found: null }],
          unconfirmed: [],
          step: 'rating',
        },
        history: [
          {
            at: '2026-12-05T10:00:00Z',
            from: 'fetched',
            to: 'passed',
            by: 'built_in',
            rules: [],
            closedReason: null,
          },
          {
            at: '2026-12-05T10:01:00Z',
            from: 'passed',
            to: 'filtered',
            by: 'built_in',
            rules: ['country'],
            closedReason: null,
          },
        ],
      }),
    );
    await render();

    expect(filteredTip()).toContain('built-in run, rating step');
  });

  it('reads the open list again once the pipeline shows the evaluation decided more', async () => {
    await open('/evaluate?view=filtered');
    await answer('/api/vacancies?page=0&status=filtered', page([]));
    await answer('/api/sources', []);
    await answer('/api/criteria/versions', []);
    await render();

    TestBed.inject(PipelineStore).reload();
    await answer('/api/pipeline', {
      ...PIPELINE,
      evaluate: { ...PIPELINE.evaluate, filtered: PIPELINE.evaluate.filtered + 3 },
    });

    await answer('/api/vacancies?page=0&status=filtered', page([summary()]));
    await answer('/api/vacancies/v1', detail({ status: 'filtered' }));
    await render();
    expect(element.querySelectorAll('app-eval-list li')).toHaveLength(1);
  });

  it('says in the bubble of the score that the built-in evaluation rated the vacancy', async () => {
    await open('/evaluate?view=rated');
    await answer(
      '/api/vacancies?page=0&status=new&status=shortlisted&status=rejected&status=preparing&status=prepared&status=applied&status=closed&group=rated',
      page([summary({ status: 'new', group: 'green', score: 90, rules: [] })]),
    );
    await answer('/api/criteria/versions', []);
    await answer('/api/sources', []);
    await answer(
      '/api/vacancies/v1',
      detail({
        status: 'new',
        rating: {
          group: 'green',
          plus: [],
          minus: [],
          summary: 'Payments platform.',
          raw: 0,
          score: 90,
          plusFound: [],
          minusFound: [],
          minusQuotes: [],
        },
        history: [
          {
            at: '2026-12-05T10:00:00Z',
            from: 'passed',
            to: 'new',
            by: 'built_in',
            rules: [],
            closedReason: null,
          },
        ],
      }),
    );
    await answer('/api/companies/c1', company());
    await render();

    expect(
      element
        .querySelector('[pane] .why app-score [aria-description]')
        ?.getAttribute('aria-description'),
    ).toContain('rated 16 Nov by the built-in evaluation');
  });

  it('shows rated vacancies of a band with their score and why the selected one is in it', async () => {
    await open('/evaluate?view=rated&key=yellow&id=v2');
    await answer(
      '/api/vacancies?page=0&status=new&status=shortlisted&status=rejected&status=preparing&status=prepared&status=applied&status=closed&group=yellow',
      page([
        summary({ status: 'new', group: 'yellow', score: 66, rules: [] }),
        summary({ id: 'v2', status: 'shortlisted', group: 'yellow', score: 58, rules: [] }),
      ]),
    );
    await answer('/api/criteria/versions', [
      {
        ...CRITERIA,
        plus: [{ n: 1, text: 'Stack', weight: 3, label: null }],
        minus: [{ n: 2, text: 'Commute', weight: -2, label: null }],
        bands: [{ key: 'yellow', label: 'Yellow', from: 50, to: 79 }],
      },
    ]);
    await answer('/api/sources', []);
    await answer(
      '/api/vacancies/v2',
      detail({
        id: 'v2',
        status: 'shortlisted',
        text: 'Office\n- three days a week in Lausanne',
        rating: {
          group: 'yellow',
          plus: [1],
          minus: [2],
          summary: 'Customer data platform.',
          raw: 1,
          score: 58,
          plusFound: [],
          minusFound: [],
          minusQuotes: [{ n: 2, quote: 'three days a week in Lausanne' }],
        },
      }),
    );
    await answer('/api/companies/c1', company());
    await render();

    expect(element.querySelector('.screen-head h2')?.textContent).toBe('Yellow');
    expect(element.querySelector('.screen-head p')).toBeNull();
    const rows = [...element.querySelectorAll('app-eval-list li')];
    expect(rows.map((li) => li.querySelector('app-score')?.textContent?.trim())).toEqual([
      '66',
      '58',
    ]);
    expect(rows[0].querySelector('app-pill')).toBeNull();
    expect(rows[1].classList).toContain('is-current');
    expect(rows[1].querySelector('app-pill')?.textContent).toContain('Shortlisted');
    const why = element.querySelector('[pane] .why') as HTMLElement;
    expect(why.querySelector('h4')?.textContent?.replace(/\s+/g, ' ').trim()).toMatch(
      /^Why Yellow/,
    );
    expect(
      why.querySelector('app-score [aria-description]')?.getAttribute('aria-description'),
    ).toBe('+3 Stack; −2 Commute = 1, 58/100 · rated 16 Nov by the agent');
    expect(why.querySelector('app-chip button')?.textContent).toContain('Commute');
    expect(element.querySelector('[pane] .summary')).toBeNull();
    expect(element.querySelector('app-vacancy-text mark')?.textContent).toBe(
      'three days a week in Lausanne (minus: Commute)',
    );
  });

  it('moves the current row with j and k in the query and opens it with o', async () => {
    await open('/evaluate?view=rated');
    await answer(
      '/api/vacancies?page=0&status=new&status=shortlisted&status=rejected&status=preparing&status=prepared&status=applied&status=closed&group=rated',
      page([
        summary({ status: 'new', group: 'green', score: 90, rules: [] }),
        summary({ id: 'v2', status: 'new', group: 'red', score: 20, rules: [] }),
      ]),
    );
    await answer('/api/criteria/versions', []);
    await answer('/api/sources', []);
    await answer('/api/vacancies/v1', detail());
    await answer('/api/companies/c1', company());
    await render();
    const router = TestBed.inject(Router);

    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'j' }));
    await vi.waitFor(() => expect(router.url).toBe('/evaluate?view=rated&id=v2'));
    await answer('/api/vacancies/v2', detail({ id: 'v2', companyId: null }));
    await render();
    expect(element.querySelectorAll('app-eval-list li')[1].classList).toContain('is-current');

    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'o' }));
    await vi.waitFor(() => expect(router.url).toBe('/vacancy/v2'));
  });

  it('shows what waits for evaluation with the step, its batch and the beginning of the text', async () => {
    vi.useFakeTimers({ toFake: ['Date'], now: new Date('2026-11-19T06:30:00Z') });
    await open('/evaluate?view=waiting');
    await answer(
      '/api/vacancies?page=0&status=fetched&status=passed',
      page([summary({ status: 'passed' })]),
    );
    await answer('/api/sources', []);
    await answer('/api/evaluation/skipped', []);
    await answer(
      '/api/vacancies/v1',
      detail({
        status: 'passed',
        rating: null,
        text: 'About us\n- We build ' + 'payments '.repeat(100),
        lease: { batchId: 'b1', step: 'rating', expiresAt: '2026-11-19T06:42:00Z' },
      }),
    );
    await render();
    vi.useRealTimers();

    expect(element.querySelector('app-toolbar')?.textContent?.replace(/\s+/g, ' ')).toContain(
      'Filter 6',
    );
    expect(element.querySelector('app-eval-list app-pill')?.textContent).toContain('Rating');
    const facts = element.querySelector('app-fact-grid')?.textContent ?? '';
    expect(facts).toMatch(/in a batch until \d\d:42/);
    const start = element.querySelector('.text-start')?.textContent ?? '';
    expect(start.startsWith('About us We build payments')).toBe(true);
    expect(start.endsWith('…')).toBe(true);
    expect(start.length).toBeLessThanOrEqual(601);
  });

  it('says above the list that the built-in evaluation stopped, with the button of the fix', async () => {
    await open('/evaluate?view=filtered', false);
    await answer(
      '/api/pipeline',
      withBuiltIn({}, [attention({ kind: 'evaluation_failed', reason: 'key_rejected' })]),
    );
    await answer('/api/vacancies?page=0&status=filtered', page([]));
    await answer('/api/sources', []);
    await answer('/api/criteria/versions', []);
    await render();

    expect(element.querySelector('app-stage-problems .text')?.textContent).toBe(
      'Evaluation stopped: the provider rejected the API key.',
    );
    const fix = element.querySelector('app-stage-problems a.btn');
    expect(fix?.textContent?.trim()).toBe('Replace key');
    expect(fix?.getAttribute('href')).toBe('/settings/ai');
  });

  async function openFiltered(url: string, listUrl: string): Promise<void> {
    await open(url);
    await answer(
      listUrl,
      page([
        summary({
          status: 'filtered',
          rules: ['language', 'level'],
          rulesFound: { language: 'German required', level: '1–3 years' },
        }),
        summary({
          id: 'v2',
          status: 'filtered',
          rules: ['contract', 'language'],
          rulesFound: { language: 'German and French' },
        }),
        summary({ id: 'v3', status: 'filtered', rules: ['language'] }),
      ]),
    );
    await answer('/api/sources', []);
    await answer('/api/criteria/versions', [CRITERIA]);
    await answer(
      '/api/vacancies/v1',
      detail({
        status: 'filtered',
        criteriaVersion: 3,
        filter: {
          verdict: 'reject',
          rules: [
            { criterion: 'language', quote: 'Deutsch zwingend', found: 'German required' },
            { criterion: 'level', quote: 'Junior', found: null },
          ],
          unconfirmed: [],
          step: 'filter',
        },
      }),
    );
    await render();
  }

  it('says what was found on a filtered vacancy, else the name of the rule', async () => {
    await openFiltered('/evaluate?view=filtered', '/api/vacancies?page=0&status=filtered');

    expect(rowPills()).toEqual([
      ['German required', '1–3 years'],
      ['Contract', 'German and French'],
      ['Language'],
    ]);
    expect(chips()).toEqual(['German required', 'Level']);
    expect(element.querySelector('[pane] app-chip .chip')?.getAttribute('aria-description')).toBe(
      'Language. Rejects when: German C1',
    );
    expect(texts('app-quote blockquote')).toEqual(['Deutsch zwingend', 'Junior']);
    expect(phoneMenu()[1]).toBe('Language 20');
  });

  it('says on the rows of one rule only what was found for it', async () => {
    await openFiltered(
      '/evaluate?view=filtered&key=language',
      '/api/vacancies?page=0&status=filtered&criterion=language',
    );

    expect(element.querySelector('.screen-head h2')?.textContent).toBe('Language');
    expect(rowPills()).toEqual([['German required'], ['German and French'], []]);
  });

  async function openRated(
    query: string,
    listUrl: string,
    pipeline: Pipeline = REVIEWING,
  ): Promise<void> {
    await open(`/evaluate?view=rated${query}`, false);
    await answer('/api/pipeline', pipeline);
    await answer(listUrl, page([]));
    await answer('/api/sources', []);
    await answer('/api/criteria/versions', []);
    await render();
  }

  const REVIEWING: Pipeline = {
    ...PIPELINE,
    review: { ...PIPELINE.review, byGroup: { green: 2, yellow: 3, red: 0 }, watched: 1 },
  };

  const RATED_URL =
    '/api/vacancies?page=0&status=new&status=shortlisted&status=rejected&status=preparing&status=prepared&status=applied&status=closed';

  it.each([
    ['', 'rated', ['All 42', 'Still new 6', 'Decided 36']],
    ['&key=yellow', 'yellow', ['All 18', 'Still new 3', 'Decided 15']],
    ['&key=watch', 'watch', ['All 3', 'Still new 1', 'Decided 2']],
    ['&key=red', 'red', ['All 15', 'Still new', 'Decided 15']],
  ])('counts the segments of the rated list %s', async (query, group, segments) => {
    await openRated(query, `${RATED_URL}&group=${group}`);

    expect(texts('app-toolbar .seg button')).toEqual(segments);
  });

  it('prints no count on the segments when nothing is rated', async () => {
    await openRated('', `${RATED_URL}&group=rated`, {
      ...PIPELINE,
      evaluate: { ...PIPELINE.evaluate, rated: 0, ratedByGroup: {} },
      review: { ...PIPELINE.review, byGroup: {}, watched: 0 },
    });

    expect(texts('app-toolbar .seg button')).toEqual(['All', 'Still new', 'Decided']);
    expect(element.querySelector('app-empty-state h3')?.textContent).toBe('No rated vacancies');
  });

  it('keeps the counts of the whole group while a search narrows the list', async () => {
    await openRated('', `${RATED_URL}&group=rated`);
    const search = element.querySelector('app-toolbar input') as HTMLInputElement;

    search.value = 'payments';
    search.dispatchEvent(new Event('input'));
    await answer(`${RATED_URL}&group=rated&q=payments`, page([]));
    await render();

    expect(texts('app-toolbar .seg button')).toEqual(['All 42', 'Still new 6', 'Decided 36']);
  });

  it('shows nothing of a list until it is read, then the list and its pane together', async () => {
    await open('/evaluate?view=filtered');
    await answer('/api/vacancies?page=0&status=filtered', page([summary()]));
    await answer('/api/sources', []);
    await answer('/api/criteria/versions', []);
    TestBed.tick();
    harness.detectChanges();

    expect(element.querySelector('app-filtered-view [role=status]')?.textContent).toBe('Loading…');
    expect(element.querySelector('app-eval-list')).toBeNull();

    await answer('/api/vacancies/v1', detail({ status: 'filtered' }));
    await render();
    expect(element.querySelectorAll('app-eval-list li')).toHaveLength(1);
    expect(element.querySelector('app-filtered-view [role=status]')).toBeNull();
  });

  const SKIPPED: SkippedVacancy[] = [
    {
      vacancyId: 'v2',
      reason: 'The model quoted a line the text does not have',
      refusedAt: '2026-11-18T06:00:00Z',
      runId: 'e1',
      stage: 'filter',
      title: 'Backend Engineer',
      company: 'Example Systems AG',
    },
  ];

  async function openWaiting(
    skipped: SkippedVacancy[],
    pipeline: Pipeline = withBuiltIn({ skipped: skipped.length }),
  ): Promise<void> {
    await open('/evaluate?view=waiting&id=v2', false);
    await answer('/api/pipeline', pipeline);
    await answer(
      '/api/vacancies?page=0&status=fetched&status=passed',
      page([summary({ status: 'fetched' }), summary({ id: 'v2', status: 'fetched' })]),
    );
    await answer('/api/sources', []);
    await answer('/api/evaluation/skipped', skipped);
    await answer('/api/vacancies/v2', detail({ id: 'v2', status: 'fetched', rating: null }));
    await render();
  }

  async function readAgain(skipped: SkippedVacancy[]): Promise<void> {
    await answer('/api/evaluation/skipped', skipped);
    await answer('/api/pipeline', withBuiltIn({ skipped: skipped.length }));
    TestBed.tick();
    http.match('/api/evaluation/skipped').forEach((request) => request.flush(skipped));
  }

  it('marks the vacancies the built-in evaluation skipped and says why in the pane', async () => {
    await openWaiting(SKIPPED);

    expect(rowPills()).toEqual([['Filter'], ['Filter', 'Skipped']]);
    expect(element.querySelector('[list] .notice')?.textContent).toContain(
      '1 vacancy was skipped by the built-in evaluation.',
    );
    expect(element.querySelector('[pane] .notice')?.textContent).toContain(
      'Skipped: The model quoted a line the text does not have',
    );
  });

  it('says why they are skipped, for how long and what Evaluate again does', async () => {
    await openWaiting(SKIPPED);

    expect(element.querySelector('app-waiting-view [list] .notice > span')?.textContent).toContain(
      'The model gave no usable answer, so new runs pass over it for up to 7 days; Evaluate again makes the next run take it.',
    );
  });

  it('lets the next built-in run take the skipped vacancies again', async () => {
    await openWaiting(SKIPPED);

    (element.querySelector('[list] .notice button') as HTMLButtonElement).click();
    http.expectOne({ method: 'POST', url: '/api/evaluation/skipped/reset' }).flush(null);
    await readAgain([]);
    await render();

    expect(element.querySelector('[aria-live] .note')?.textContent?.trim()).toBe(
      'The next built-in run takes them again.',
    );
    expect(element.querySelector('[list] .notice')).toBeNull();
    expect(rowPills()).toEqual([['Filter'], ['Filter']]);
    expect(document.activeElement).toBe(element.querySelector('[list] [aria-live] .note'));
  });

  it('sends one reset for two presses on Evaluate again, busy and focused while it runs', async () => {
    await openWaiting(SKIPPED);
    const all = () => element.querySelector('[list] .notice button') as HTMLButtonElement;
    const RESET = { method: 'POST', url: '/api/evaluation/skipped/reset' };
    all().focus();

    all().click();
    all().click();
    const request = http.expectOne(RESET);
    TestBed.tick();

    expectBusy(all());
    expect(document.activeElement).toBe(all());
    request.flush(null);
    await readAgain([]);
    await render();
  });

  it('says a built-in run started meanwhile when the server refuses Evaluate again', async () => {
    await openWaiting(SKIPPED);

    (element.querySelector('[list] .notice button') as HTMLButtonElement).click();
    flushProblem(
      http.expectOne({ method: 'POST', url: '/api/evaluation/skipped/reset' }),
      409,
      'A built-in run is going.',
    );
    await readAgain(SKIPPED);
    await render();

    expect(element.querySelector('[aria-live] [role=alert]')?.textContent?.trim()).toBe(
      'A built-in run started meanwhile; evaluate them again once it has ended.',
    );
    expect(rowPills()[1]).toContain('Skipped');
    expect(document.activeElement).toBe(element.querySelector('[list] [aria-live] [role=alert]'));
  });

  function oneAgain(): HTMLButtonElement {
    return element.querySelector('[pane] .notice button') as HTMLButtonElement;
  }

  const ONE_RESET = { method: 'POST', url: '/api/evaluation/skipped/v2/reset' };

  it('lets the next built-in run take one skipped vacancy again, under its own label', async () => {
    await openWaiting(SKIPPED);
    expect(texts('.notice button')).toEqual(['Evaluate again', 'Evaluate this one again']);

    oneAgain().click();
    http.expectOne(ONE_RESET).flush(null);
    await readAgain([]);
    await render();

    expect(element.querySelector('[pane] [aria-live] .note')?.textContent?.trim()).toBe(
      'The next built-in run takes it again.',
    );
    expect(element.querySelector('.notice')).toBeNull();
    expect(rowPills()).toEqual([['Filter'], ['Filter']]);
    expect(document.activeElement).toBe(element.querySelector('[pane] [aria-live] .note'));
  });

  it('sends one reset for two presses on Evaluate this one again, busy and focused while it runs', async () => {
    await openWaiting(SKIPPED);
    oneAgain().focus();

    oneAgain().click();
    oneAgain().click();
    const request = http.expectOne(ONE_RESET);
    TestBed.tick();

    expectBusy(oneAgain());
    expect(document.activeElement).toBe(oneAgain());
    request.flush(null);
    await readAgain([]);
    await render();
  });

  it.each<[409 | 404, string, SkippedVacancy[]]>([
    [409, 'A built-in run is going.', SKIPPED],
    [409, 'The vacancy is not skipped.', []],
    [404, 'No vacancy v2.', []],
  ])(
    'shows the message of the server when it refuses one vacancy with %i %s',
    async (status, detail, left) => {
      await openWaiting(SKIPPED);

      oneAgain().click();
      flushProblem(http.expectOne(ONE_RESET), status, detail);
      await readAgain(left);
      await render();

      expect(element.querySelector('[pane] [role=alert]')?.textContent?.trim()).toBe(detail);
      expect(document.activeElement).toBe(element.querySelector('[pane] [role=alert]'));
      expect(rowPills()[1].includes('Skipped')).toBe(left.length > 0);
    },
  );

  it('offers Evaluate again only while no built-in run goes', async () => {
    await openWaiting(SKIPPED, withBuiltIn({ state: 'running', skipped: 1 }));

    expect(element.querySelector('[list] .notice')).toBeNull();
    expect(element.querySelector('[pane] .notice button')).toBeNull();
    expect(rowPills()[1]).toContain('Skipped');
  });

  describe('the next step of the queue without an API key', () => {
    const nextStep = () => element.querySelector('app-waiting-view [list] .next-step');
    const words = () => nextStep()?.textContent?.replace(/\s+/g, ' ').trim();
    const heldByAgent: Pipeline = {
      ...PIPELINE,
      evaluate: { ...PIPELINE.evaluate, leased: 2 },
    };

    it('names the command above the list', async () => {
      await openWaiting([]);

      expect(words()).toBe('Run /jobs evaluate in Claude Code to evaluate them.');
      expect(nextStep()?.querySelector('code')?.textContent).toBe('/jobs evaluate');
      expect(nextStep()?.nextElementSibling?.tagName).toBe('APP-EVAL-LIST');
    });

    it('names the command while Evaluate is left to the agent', async () => {
      await openWaiting([], withBuiltIn({ blockedBy: 'by_agent' }));

      expect(words()).toBe('Run /jobs evaluate in Claude Code to evaluate them.');
    });

    it.each<[string, Pipeline]>([
      ['a key is set', withBuiltIn({ blockedBy: null, canStart: true })],
      ['the agent holds vacancies of the queue', heldByAgent],
    ])('says nothing while %s', async (_, pipeline) => {
      await openWaiting([], pipeline);

      expect(rowPills()).toHaveLength(2);
      expect(nextStep()).toBeNull();
    });

    it('says nothing of one for an empty list, where the empty state speaks', async () => {
      await open('/evaluate?view=waiting', false);
      await answer('/api/pipeline', PIPELINE);
      await answer('/api/vacancies?page=0&status=fetched&status=passed', page([]));
      await answer('/api/sources', []);
      await answer('/api/evaluation/skipped', []);
      await render();

      expect(element.querySelector('app-waiting-view app-empty-state')).not.toBeNull();
      expect(nextStep()).toBeNull();
    });

    it('speaks of one vacancy as one', async () => {
      await open('/evaluate?view=waiting', false);
      await answer('/api/pipeline', PIPELINE);
      await answer(
        '/api/vacancies?page=0&status=fetched&status=passed',
        page([summary({ status: 'fetched' })]),
      );
      await answer('/api/sources', []);
      await answer('/api/evaluation/skipped', []);
      await answer('/api/vacancies/v1', detail({ status: 'fetched', rating: null }));
      await render();

      expect(words()).toBe('Run /jobs evaluate in Claude Code to evaluate it.');
    });

    it('says nothing while the pipeline is not read', async () => {
      await open('/evaluate?view=waiting&id=v2', false);
      await vi.waitFor(() => {
        TestBed.tick();
        http.expectOne('/api/pipeline').flush(null, { status: 503, statusText: 'Down' });
      });
      await answer(
        '/api/vacancies?page=0&status=fetched&status=passed',
        page([summary({ status: 'fetched' }), summary({ id: 'v2', status: 'fetched' })]),
      );
      await answer('/api/sources', []);
      await answer('/api/evaluation/skipped', []);
      await answer('/api/vacancies/v2', detail({ id: 'v2', status: 'fetched', rating: null }));
      await render();

      expect(rowPills()).toHaveLength(2);
      expect(nextStep()).toBeNull();
    });
  });

  it.each<[string, Pipeline, boolean]>([
    ['promises', PIPELINE, true],
    ['does not promise', withBuiltIn({ blockedBy: 'by_agent' }), false],
  ])('%s the key in the hint', async (_, pipeline, promised) => {
    await openWaiting([], pipeline);

    const hint = element.querySelector('app-stage-hint')?.textContent ?? '';
    expect(hint).toContain('/jobs evaluate');
    expect(hint.includes('API key')).toBe(promised);
  });

  it('says why To evaluate could not be read and reads it again', async () => {
    await open('/evaluate?view=waiting');
    await vi.waitFor(() => {
      TestBed.tick();
      http
        .expectOne('/api/vacancies?page=0&status=fetched&status=passed')
        .flush(null, { status: 503, statusText: 'Down' });
    });
    await answer('/api/sources', []);
    await answer('/api/evaluation/skipped', []);
    await render();

    expect(element.querySelector('app-load-problem [role=alert]')?.textContent).toContain('server');
    (element.querySelector('app-load-problem button') as HTMLButtonElement).click();
    await answer('/api/vacancies?page=0&status=fetched&status=passed', page([]));
    await render();
    expect(element.querySelector('app-empty-state h3')?.textContent).toBe(
      'Nothing waits for evaluation',
    );
  });

  it('shows the runs of both steps by day and the selected one in the pane', async () => {
    await open('/evaluate?view=runs');
    await answer(
      '/api/runs?stage=filter&page=0',
      page([
        run({
          id: 'f1',
          stage: 'filter',
          counters: { ...run().counters, taken: 9, submitted: 6 },
          marks: ['limit'],
          errors: ['Lease expired'],
        }),
      ]),
    );
    await answer('/api/runs?stage=rating&page=0', page([]));
    await answer('/api/runs?stage=evaluate&page=0', page([]));
    await answer('/api/model/options', OPTIONS);
    await render();

    expect(element.querySelectorAll('app-run-list li')).toHaveLength(1);
    expect(element.querySelector('app-run-list .sub')?.textContent).toBe('6 of 9 evaluated');
    expect(element.querySelector('[pane] app-attention .text')?.textContent).toBe(
      '3 vacancies were not returned in time; they wait for evaluation again.',
    );
    expect(element.querySelector('[pane] app-attention a.btn')?.getAttribute('href')).toBe(
      '/evaluate?view=waiting',
    );
    expect(element.querySelector('[pane] app-kv')?.textContent).toContain('Agent');
    expect(element.querySelector('[pane] .notice-error')).toBeNull();
    expect(element.querySelector('[pane] app-more summary')?.textContent?.trim()).toBe(
      'The server sent back 1 answer',
    );
    const mark = element.querySelectorAll('[pane] app-kv')[1];
    expect(mark.querySelector('dt')?.textContent?.trim()).toBe('Text budget ran out');
    expect(mark.querySelector('dt [aria-description]')?.getAttribute('aria-description')).toBe(
      'limit',
    );
  });
  async function openRuns(
    agent: object[],
    builtIns: object[],
    pipeline: Pipeline = PIPELINE,
    journal: ModelCalls | JournalAnswer | null = null,
  ): Promise<void> {
    await open('/evaluate?view=runs', false);
    await answer('/api/pipeline', pipeline);
    await answer('/api/runs?stage=filter&page=0', page(agent));
    await answer('/api/runs?stage=rating&page=0', page([]));
    await answer('/api/runs?stage=evaluate&page=0', page(builtIns));
    await answer('/api/model/options', OPTIONS);
    if (journal) await answerJournal(journal);
    await render();
  }

  async function openAgentRun(changes: Partial<Run>): Promise<void> {
    await openRuns([{ ...AGENT_RUN, ...changes }], []);
  }

  function counted(taken: number, submitted: number, rejected: number | null): Run['counters'] {
    return { ...run().counters, taken, submitted, rejected };
  }

  function paneVacancies(): string | undefined {
    const term = [...element.querySelectorAll('[pane] app-kv dt')].find(
      (dt) => dt.textContent?.trim() === 'Vacancies',
    );
    return term?.nextElementSibling?.textContent?.trim();
  }

  const REFUSALS = [
    'Vacancies appear more than once: vacancy-made-up-1',
    'Unknown plus numbers: 7',
  ];

  it.each([
    ['filter', 'ok', 37, 37, 6, '37 taken: 31 passed, 6 filtered', '31 passed, 6 filtered'],
    ['rating', 'ok', 72, 72, 10, '72 taken: 62 rated, 10 filtered', '62 rated, 10 filtered'],
    ['filter', 'ok', 5, 5, 0, '5 taken: 5 passed', '5 passed'],
    ['rating', 'ok', 5, 5, 5, '5 taken: 5 filtered', '5 filtered'],
    ['filter', 'ok', 9, 6, 1, '9 taken: 5 passed, 1 filtered', '9 taken: 5 passed, 1 filtered'],
    [
      'filter',
      'running',
      9,
      9,
      1,
      '9 taken: 8 passed, 1 filtered',
      '9 taken: 8 passed, 1 filtered',
    ],
    ['filter', 'running', 9, 0, 0, '9 taken', '9 taken'],
    ['filter', 'ok', 0, 0, 0, '0 taken', '0 taken'],
    ['filter', 'ok', 37, 37, null, '37 evaluated', '37 evaluated'],
    ['rating', 'ok', 9, 6, null, '6 of 9 evaluated', '6 of 9 evaluated'],
  ] as const)(
    'says in the pane and the row of a %s run (%s) what came of %i taken, %i back and %s filtered',
    async (stage, status, taken, submitted, rejected, fact, row) => {
      await openAgentRun({ stage, status, counters: counted(taken, submitted, rejected) });

      expect(paneVacancies()).toBe(fact);
      expect(element.querySelector('app-run-list .sub')?.textContent).toBe(row);
    },
  );

  it('folds the refusals of a run that succeeded behind one line, closed at first', async () => {
    await openAgentRun({ errors: REFUSALS });

    const more = element.querySelector<HTMLDetailsElement>('[pane] app-more details');
    expect(more?.open).toBe(false);
    expect(more?.querySelector('summary')?.textContent?.trim()).toBe(
      'The server sent back 2 answers; the agent corrected them',
    );
    expect([...(more?.querySelectorAll('p') ?? [])].map((p) => p.textContent)).toEqual(REFUSALS);
    expect(element.querySelector('[pane] .notice-error')).toBeNull();
  });

  it.each([
    ['running', 4, 4],
    ['ok', 4, 3],
    ['ok', 0, 0],
  ] as const)(
    'does not say the agent corrected its answers: the run is %s, %i taken, %i back',
    async (status, taken, submitted) => {
      await openAgentRun({ status, counters: counted(taken, submitted, 0), errors: REFUSALS });

      expect(element.querySelector('[pane] app-more summary')?.textContent?.trim()).toBe(
        'The server sent back 2 answers',
      );
    },
  );

  it('shows the errors of a failed run as errors', async () => {
    await openAgentRun({ status: 'failed', errors: REFUSALS });

    expect([...element.querySelectorAll('[pane] .notice-error')].map((p) => p.textContent)).toEqual(
      REFUSALS,
    );
    expect(element.querySelector('[pane] app-more')).toBeNull();
  });

  it('closes the refusals again when another run is picked', async () => {
    await openRuns(
      [
        { ...AGENT_RUN, errors: REFUSALS },
        {
          ...AGENT_RUN,
          id: 'f2',
          startedAt: new Date(2026, 10, 15, 8, 0).toISOString(),
          errors: REFUSALS,
        },
      ],
      [],
    );
    const refusals = () => element.querySelector<HTMLDetailsElement>('[pane] app-more details');
    element.querySelector<HTMLElement>('[pane] app-more summary')?.click();
    expect(refusals()?.open).toBe(true);

    element.querySelectorAll<HTMLElement>('app-run-list .runrow')[1].click();
    await render();

    expect(refusals()?.open).toBe(false);
  });

  async function answerJournal(journal: ModelCalls | JournalAnswer): Promise<void> {
    const reply: JournalAnswer =
      typeof journal === 'function' ? journal : (request) => request.flush(journal);
    await vi.waitFor(() => {
      TestBed.tick();
      expect(http.match(isJournal).map(reply)).toHaveLength(1);
    });
  }

  function rows(): string[] {
    return [...element.querySelectorAll('app-run-list .runrow')].map(
      (row) => row.textContent?.replace(/\s+/g, ' ').trim() ?? '',
    );
  }

  async function pickKind(label: string): Promise<void> {
    const button = [...element.querySelectorAll<HTMLButtonElement>('app-toolbar button')].find(
      (candidate) => candidate.textContent?.includes(label),
    );
    button?.click();
    await render();
  }

  const AGENT_RUN = run({
    id: 'f1',
    stage: 'filter',
    startedAt: new Date(2026, 10, 16, 8, 0).toISOString(),
    finishedAt: new Date(2026, 10, 16, 8, 2).toISOString(),
    counters: { ...run().counters, taken: 4, submitted: 4 },
  });

  it('tells built-in runs from the steps of the agent and filters them', async () => {
    await openRuns([AGENT_RUN], [builtInRunOf()]);

    expect(
      [...element.querySelectorAll('app-toolbar button')].map((b) =>
        b.textContent?.replace(/\s+/g, ' ').trim(),
      ),
    ).toEqual(['All 2', 'Agent 1', 'Built-in 1']);
    expect(element.querySelector('app-run-list b')?.textContent).toBe('09:12, Built-in');
    expect(element.querySelector('app-run-list .sub')?.textContent).toBe('12 evaluated · $0.37');

    await pickKind('Agent');
    expect(rows()).toHaveLength(1);
    expect(rows()[0]).toContain('Agent');

    await pickKind('Built-in');
    expect(rows()).toHaveLength(1);
    expect(rows()[0]).toContain('Built-in');
  });

  it('shows the steps a built-in run opened in its pane, not as steps of the agent', async () => {
    const run = builtInRunOf();
    await openRuns(
      [
        AGENT_RUN,
        { ...AGENT_RUN, id: 'f2', builtInRunId: run.id, status: 'running', finishedAt: null },
      ],
      [run],
    );

    expect(
      [...element.querySelectorAll('app-toolbar button')].map((b) =>
        b.textContent?.replace(/\s+/g, ' ').trim(),
      ),
    ).toEqual(['All 2', 'Agent 1', 'Built-in 1']);
    expect(rows().join(' ')).not.toContain('Running');
  });

  it('counts the translations a run left out', async () => {
    await openRuns([], [builtInRunOf({}, { translated: 0, translationsSkipped: 3 })]);

    const pane = element.querySelector('[pane]')?.textContent?.replace(/\s+/g, ' ') ?? '';
    expect(pane).toContain('0, 3 skipped');
  });

  const paneText = () => element.querySelector('[pane]')?.textContent?.replace(/\s+/g, ' ') ?? '';
  const modelRows = () =>
    [...element.querySelectorAll('[pane] .models app-kv dt')].map((term) => [
      term.textContent?.trim(),
      term.nextElementSibling?.textContent?.replace(/\s+/g, ' ').trim(),
    ]);

  it('shows the models, the steps, tokens and cost of a built-in run in the pane', async () => {
    await openRuns([], [builtInRunOf()]);
    const pane = paneText();

    expect(modelRows()).toEqual([
      ['Hard rules', 'Haiku 5.5, effort medium'],
      ['Rejection check', 'Haiku 5.5, effort medium'],
      ['Rating', 'Sonnet 5.5, effort high'],
      ['Company briefs', 'Sonnet 5.5, effort high'],
      ['Translation', 'Haiku 5.5, effort medium'],
    ]);
    expect(pane).toContain('Built-in evaluation, Anthropic');
    expect(pane).toContain('12 taken: 7 passed, 5 filtered');
    expect(pane).toContain('7 taken: 6 rated, 1 rejected by a red flag');
    expect(pane).toContain('total $0.37 of $2.00');
    expect(pane).not.toContain('Ended');
    expect(element.querySelector('[pane] h4 small')?.getAttribute('aria-description')).toContain(
      'At the prices of',
    );
    expect(element.querySelector('[pane] app-more details')?.hasAttribute('open')).toBe(false);
    expect(element.querySelectorAll('[pane] .usage tbody tr')).toHaveLength(2);
    expect(element.querySelector('[pane] .usage tbody tr')?.textContent).toContain('61.8k');
    expect(
      [...element.querySelectorAll('[pane] .usage thead th')].map((th) => th.textContent?.trim()),
    ).toEqual(['Model', 'Cost', 'Input', 'Output', 'Cache write', 'Cache read', 'Searches']);
    expect(
      [...element.querySelectorAll('[pane] .usage tbody tr:first-child td')].map((td) =>
        td.getAttribute('data-label'),
      ),
    ).toEqual(['Cost', 'Input', 'Output', 'Cache write', 'Cache read', 'Searches']);
  });

  const paneOfSpend = (costUsd: number | null, limit: number) =>
    openRuns(
      [],
      [builtInRunOf({}, { limits: { vacanciesPerStage: 100, costUsd: limit }, costUsd })],
    );
  const totalText = () => element.querySelector('[pane] h4 small')?.textContent;
  const overMark = () => element.querySelector('[pane] h4 app-pill');

  it('marks how far a run that has ended went over its money limit', async () => {
    await paneOfSpend(0.067, 0.01);

    expect(totalText()).toBe('total $0.07 of $0.01');
    expect(overMark()?.textContent?.trim()).toBe('over the limit by $0.06');
    expect(overMark()?.querySelector('.pill')?.classList).toContain('warn');
  });

  it.each([
    ['half a cent and more over', 0.016, 0.01, 'over the limit by $0.01'],
    ['less than half a cent over', 0.014, 0.01, undefined],
    ['under the limit', 0.37, 2, undefined],
    ['of a run without a money limit', 0.37, 0, undefined],
    ['of a run nobody can price', null, 2, undefined],
  ])('marks the spend %s only when it would read above $0.00', async (_, cost, limit, mark) => {
    await paneOfSpend(cost, limit);

    expect(overMark()?.textContent?.trim()).toBe(mark);
  });

  it('names no limit in the total of a run without one', async () => {
    await paneOfSpend(0.37, 0);

    expect(totalText()).toBe('total $0.37');
  });

  it('leaves out the columns of tokens and the steps that are zero', async () => {
    await openRuns(
      [],
      [
        builtInRunOf(
          {},
          {
            passed: 0,
            filtered: 4,
            rated: 2,
            ratingRejected: 0,
            usage: [
              {
                provider: 'anthropic',
                model: 'claude-haiku-5-5',
                inputTokens: 4800,
                outputTokens: 700,
                cacheWriteTokens: 0,
                cacheReadTokens: 0,
                webSearches: 0,
                costUsd: 0.01,
              },
            ],
          },
        ),
      ],
    );

    expect(
      [...element.querySelectorAll('[pane] .usage thead th')].map((th) => th.textContent?.trim()),
    ).toEqual(['Model', 'Cost', 'Input', 'Output']);
    const steps = element.querySelectorAll('[pane] section')[2]?.textContent ?? '';
    expect(steps).toContain('4 taken: 4 filtered');
    expect(steps).toContain('2 taken: 2 rated');
    expect(steps).not.toContain(' 0 ');
  });

  it('leaves the cell of a zero empty in a column another model fills', async () => {
    const usage = {
      inputTokens: 4800,
      outputTokens: 700,
      cacheWriteTokens: 0,
      cacheReadTokens: 0,
      webSearches: 0,
      costUsd: 0.01,
    };
    await openRuns(
      [],
      [
        builtInRunOf(
          {},
          {
            usage: [
              { ...usage, provider: 'anthropic', model: 'claude-haiku-5-5' },
              { ...usage, provider: 'anthropic', model: 'claude-sonnet-5-5', webSearches: 3 },
            ],
          },
        ),
      ],
    );

    const searches = [...element.querySelectorAll('[pane] .usage td[data-label="Searches"]')];
    expect(searches.map((cell) => cell.textContent)).toEqual(['', '3']);
  });

  const taskOf = (name: AiTask, changes: Partial<RunTask>): RunTask => ({
    ...builtIn().tasks.find((task) => task.task === name)!,
    ...changes,
  });

  it('says what a model stood in for and why a task had none', async () => {
    await openRuns(
      [],
      [
        builtInRunOf(
          {},
          {
            tasks: [
              taskOf('rating', { model: 'claude-sonnet-5', insteadOf: SONNET }),
              taskOf('hard_rules', { model: null, effort: null, problem: 'model_unavailable' }),
              taskOf('company_briefs', { problem: 'no_web_search' }),
              taskOf('translation', { model: 'claude-next', problem: 'price_unknown' }),
            ],
          },
        ),
      ],
    );

    expect(modelRows()).toEqual([
      ['Rating', 'Sonnet 5, effort high. Stands in for Sonnet 5.5, which this key does not offer.'],
      ['Hard rules', 'The run could not do this task: the key does not offer the model.'],
      [
        'Company briefs',
        'Sonnet 5.5, effort high. Off for this run: the model cannot search the web.',
      ],
      [
        'Translation',
        'claude-next, effort medium. Off for this run: the price of the model is unknown, so the money limit cannot be kept.',
      ],
    ]);
    expect(paneText()).not.toContain('_');
  });

  it('names the provider of each model when a run used two', async () => {
    const other = 'openai' as ProviderKind;
    await openRuns(
      [],
      [
        builtInRunOf(
          {},
          { tasks: [taskOf('hard_rules', {}), taskOf('rating', { provider: other })] },
        ),
      ],
    );

    expect(modelRows()[0][1]).toBe('Haiku 5.5 (Anthropic), effort medium');
  });

  it.each<[Run['status'], string]>([
    ['ok', 'the run chose no model'],
    ['running', 'not chosen yet'],
  ])('says so for a run that is %s and has no tasks', async (status, words) => {
    await openRuns([], [builtInRunOf({ status }, { tasks: [] })]);

    expect(modelRows()).toEqual([]);
    expect(element.querySelector('[pane] .models .note')?.textContent).toBe(words);
    expect(paneText()).toContain('Built-in evaluation, Anthropic');
  });

  it('says how many a built-in run evaluated and what it cost', async () => {
    await openRuns([], [builtInRunOf({}, { evaluated: 1 })]);

    expect(element.querySelector('app-run-list .sub')?.textContent).toBe('1 evaluated · $0.37');
  });

  it('reads the runs only once the pipeline has answered, and the built-in ones once', async () => {
    await open('/evaluate?view=runs', false);
    TestBed.tick();
    http.expectNone('/api/runs?stage=evaluate&page=0');
    await answer('/api/pipeline', PIPELINE);
    await answer('/api/runs?stage=filter&page=0', page([]));
    await answer('/api/runs?stage=rating&page=0', page([]));
    await answer('/api/runs?stage=evaluate&page=0', page([builtInRunOf()]));
    await answer('/api/model/options', OPTIONS);
    await render();

    http.expectNone('/api/runs?stage=evaluate&page=0');
  });

  async function openRunsBeforeTheOptions(): Promise<void> {
    await open('/evaluate?view=runs', false);
    await answer('/api/pipeline', PIPELINE);
    await answer('/api/runs?stage=filter&page=0', page([]));
    await answer('/api/runs?stage=rating&page=0', page([]));
    await answer('/api/runs?stage=evaluate&page=0', page([builtInRunOf()]));
    TestBed.tick();
  }

  it('draws the runs only once the names of the models have answered', async () => {
    await openRunsBeforeTheOptions();
    expect(element.querySelector('[pane]')?.textContent?.trim()).toBe('');

    await answer('/api/model/options', OPTIONS);
    await render();

    expect(element.querySelector('[pane] .models')).not.toBeNull();
  });

  it('draws the runs with the ids of the models when their names cannot be read', async () => {
    await openRunsBeforeTheOptions();

    http.expectOne('/api/model/options').flush(null, { status: 503, statusText: 'Unavailable' });
    TestBed.tick();
    await answerJournal(NO_JOURNAL);
    await render();

    expect(element.querySelector('[pane] .models')?.textContent).toContain('claude-haiku-5-5');
  });

  it('reads the built-in runs again only when the pipeline shows a change of the built-in evaluation', async () => {
    await openRuns([], [builtInRunOf()]);
    const store = TestBed.inject(PipelineStore);

    store.reload();
    await answer('/api/pipeline', PIPELINE);
    await render();
    http.expectNone('/api/runs?stage=evaluate&page=0');

    store.reload();
    await answer('/api/pipeline', {
      ...PIPELINE,
      evaluate: {
        ...PIPELINE.evaluate,
        builtIn: { ...PIPELINE.evaluate.builtIn, state: 'running', runId: 'e2', taken: 4 },
      },
    });
    await answer('/api/runs?stage=evaluate&page=0', page([builtInRunOf()]));
  });

  describe('vacancies an earlier built-in run refused', () => {
    const LATER_DONE = builtInRunOf({ id: 'e2' }, { stopReason: 'done' });

    function skippedRow(): Element | null {
      return element.querySelector('app-evaluation-runs-view [list] app-attention li');
    }

    async function openAfterLaterRun(builtIn: Partial<Pipeline['evaluate']['builtIn']>) {
      await openRuns([], [LATER_DONE], withBuiltIn(builtIn));
    }

    it('says how many are skipped after a later run that is done, and leads to them', async () => {
      await openAfterLaterRun({ skipped: 2 });

      expect(skippedRow()?.querySelector('.text')?.textContent).toBe(
        '2 vacancies were skipped by the built-in evaluation.',
      );
      expect(skippedRow()?.querySelector('a')?.textContent?.trim()).toBe('To evaluate');
      expect(skippedRow()?.querySelector('a')?.getAttribute('href')).toBe('/evaluate?view=waiting');
    });

    it.each([
      ['none is skipped', { skipped: 0 }],
      ['a run goes', { skipped: 2, state: 'running' as const, runId: 'e3' }],
      ['a run stops', { skipped: 2, state: 'stopping' as const, runId: 'e3' }],
    ])('says nothing while %s', async (_, builtIn) => {
      await openAfterLaterRun(builtIn);

      expect(skippedRow()).toBeNull();
    });
  });

  describe('the model calls of a built-in run', () => {
    const SHAPE = 'quote is longer than 300 characters';
    const NOT_IN_TEXT = 'the quote is not in the text';
    const REFUSED_RUN = builtInRunOf(
      {},
      {
        refused: [
          {
            vacancyId: 'vacancy-1',
            stage: 'filter',
            criteriaVersion: 3,
            reason: 'The model gave no verdict after two corrections',
            role: 'Senior Java Engineer',
            company: 'Example Systems AG',
          },
        ],
      },
    );
    const FIRST = modelCallOf({
      asked: ['vacancy-1', 'vacancy-2', 'vacancy-3', 'vacancy-4'],
      returned: 4,
      accepted: ['vacancy-3', 'vacancy-4'],
      errors: [
        { vacancyId: 'vacancy-1', kind: 'part_shape', problem: SHAPE },
        { vacancyId: 'vacancy-2', kind: 'server_refused', problem: NOT_IN_TEXT },
      ],
    });
    const CORRECTION = modelCallOf({
      id: 'call-2',
      attempt: 2,
      cause: 'correction',
      asked: ['vacancy-1', 'vacancy-2'],
      returned: 1,
      accepted: [],
      errors: [{ vacancyId: 'vacancy-2', kind: 'server_refused', problem: NOT_IN_TEXT }],
      missing: ['vacancy-1'],
      answerUntil: null,
    });
    const TOKENS = { input: 5200, output: 640, cacheWrite: 0, cacheRead: 0 };
    const JOURNAL: ModelCalls = {
      calls: [FIRST, modelCallOf({ id: 'call-3', asked: ['vacancy-9'] }), CORRECTION],
      retries: [
        { stage: 'filter', reason: 'part_shape', calls: 1, tokens: TOKENS, costUsd: 0.12 },
        { stage: 'filter', reason: 'server_refused', calls: 1, tokens: TOKENS, costUsd: 0.12 },
      ],
    };
    const ANSWER_URL = '/api/runs/e1/model-calls/call-1/answer';

    function retriesSection(): HTMLElement | undefined {
      return [...element.querySelectorAll<HTMLElement>('[pane] section')].find((section) =>
        section.querySelector('h4')?.textContent?.trim().startsWith('Retries'),
      );
    }

    function flatTexts(selector: string): string[] {
      return [...element.querySelectorAll(selector)].map(
        (node) => node.textContent?.replace(/\s+/g, ' ').trim() ?? '',
      );
    }

    async function answerWith(flush: (request: TestRequest) => void): Promise<void> {
      element.querySelector<HTMLElement>('[pane] app-model-answer summary')?.click();
      await vi.waitFor(() => flush(http.expectOne(ANSWER_URL)));
      await render();
    }

    it('says under a skipped vacancy at which attempt and why it was lost', async () => {
      await openRuns([], [REFUSED_RUN], PIPELINE, JOURNAL);

      expect(flatTexts('[pane] .attempts > li')).toEqual([
        `Attempt 1: returned 4 of 4, 2 with errors this one: wrong shape: ${SHAPE} Answer of the model`,
        'Attempt 2, correction: returned 1 of 2, 1 with errors this one: not in the answer',
      ]);
    });

    it('lists the retries by reason with their calls, tokens and cost', async () => {
      await openRuns([], [REFUSED_RUN], PIPELINE, JOURNAL);

      expect(texts('[pane] dt').slice(-2)).toEqual([
        'Filter · wrong shape',
        'Filter · did not pass the checks',
      ]);
      expect(retriesSection()?.querySelectorAll('dd')[0]?.textContent?.trim()).toBe(
        '1 call · 5.2k in, 640 out · $0.12',
      );
      expect(retriesSection()?.querySelector('app-status-icon')).not.toBeNull();
    });

    it('shows the kept answer of a call, indented, once the user opens it', async () => {
      await openRuns([], [REFUSED_RUN], PIPELINE, JOURNAL);

      await answerWith((request) => request.flush({ answer: '{"verdicts":[]}' }));

      expect(element.querySelector('[pane] app-model-answer pre')?.textContent).toBe(
        '{\n  "verdicts": []\n}',
      );
    });

    it('says an answer that is no longer kept is gone, not that the read failed', async () => {
      await openRuns([], [REFUSED_RUN], PIPELINE, JOURNAL);

      await answerWith((request) =>
        flushProblem(request, 404, 'The answer of this model call is not kept (any more)'),
      );

      expect(element.querySelector('[pane] app-model-answer .note')?.textContent).toBe(
        en.evaluate.runs.history.answerGone,
      );
      expect(element.querySelector('[pane] app-model-answer app-load-problem')).toBeNull();
    });

    it('opens a run without a journal as before: no attempts and no retries', async () => {
      await openRuns([], [REFUSED_RUN], PIPELINE, NO_JOURNAL);

      expect(texts('[pane] .refused > li')).toHaveLength(1);
      expect(element.querySelector('[pane] .attempts')).toBeNull();
      expect(retriesSection()).toBeUndefined();
    });

    const NO_ANSWER = { key: 'musterlingen', problem: 'no answer under its key' };
    const PLACES = { asked: 1, answered: 0, wrong: [NO_ANSWER] };
    const PLACES_ONLY = modelCallOf({ id: 'call-4', asked: [], returned: 0, places: PLACES });

    function placesSection(): Element | null {
      return element.querySelector('[pane] .places-not-taken');
    }

    it('names a place not taken under the attempt of a skipped vacancy, and only there', async () => {
      await openRuns([], [REFUSED_RUN], PIPELINE, {
        calls: [{ ...FIRST, places: PLACES }],
        retries: [],
      });

      expect(flatTexts('[pane] .attempts app-wrong-places li')).toEqual([
        'musterlingen: no answer under its key',
      ]);
      expect(texts('[pane] .attempts .places-label')).toEqual(['Places not taken:']);
      expect(placesSection()).toBeNull();
    });

    it('lists the places not taken of a call that stands under no skipped vacancy', async () => {
      await openRuns([], [REFUSED_RUN], PIPELINE, {
        calls: [FIRST, PLACES_ONLY],
        retries: [],
      });

      expect(placesSection()?.querySelector('h4')?.textContent?.trim()).toBe('Places not taken');
      expect(texts('[pane] .places-not-taken .calls .head')).toEqual(['Attempt 1']);
      expect(flatTexts('[pane] .places-not-taken app-wrong-places li')).toEqual([
        'musterlingen: no answer under its key',
      ]);
      expect(element.querySelector('[pane] .attempts app-wrong-places')).toBeNull();
    });

    it.each([
      ['without a wrong place', { calls: [FIRST, CORRECTION], retries: [] }],
      [
        'without places',
        { calls: [{ ...FIRST, places: undefined }], retries: [] } as unknown as ModelCalls,
      ],
    ])('says nothing about places for calls %s', async (_, journal) => {
      await openRuns([], [REFUSED_RUN], PIPELINE, journal);

      expect(element.querySelector('[pane] .attempts')).not.toBeNull();
      expect(element.querySelector('[pane] app-wrong-places')).toBeNull();
      expect(placesSection()).toBeNull();
    });

    it('says when the journal could not be read, and Retry reads it', async () => {
      await openRuns([], [REFUSED_RUN], PIPELINE, (request) =>
        request.flush(null, { status: 503, statusText: 'Down' }),
      );

      element.querySelector<HTMLButtonElement>('[pane] app-load-problem button')?.click();
      await answerJournal(JOURNAL);
      await render();

      expect(element.querySelector('[pane] app-load-problem')).toBeNull();
      expect(texts('[pane] .attempts > li')).toHaveLength(2);
    });
  });

  it('marks a run stopped at its limit and lists the vacancies it skipped', async () => {
    await openRuns(
      [],
      [
        builtInRunOf(
          { marks: ['limit'] },
          {
            stopReason: 'limit_cost',
            refused: [
              {
                vacancyId: 'vacancy-1',
                stage: 'filter',
                criteriaVersion: 3,
                reason: 'Vacancy vacancy-1: quote not found',
                role: 'Senior Java Engineer',
                company: 'Example Systems AG',
              },
              {
                vacancyId: 'vacancy-2',
                stage: 'rating',
                criteriaVersion: 3,
                reason: 'Vacancy vacancy-2: summary missing',
                role: null,
                company: null,
              },
            ],
          },
        ),
      ],
    );

    expect(element.querySelector('app-run-list .end app-pill')?.textContent?.trim()).toBe('Limit');
    expect(element.querySelector('app-run-list .sub')?.textContent).toMatch(/ · 2 skipped · \$/);
    expect(element.querySelector('[pane] app-kv')?.textContent).toContain('Limit of money reached');
    expect(element.querySelector('[pane] .refused a')?.getAttribute('href')).toBe(
      '/vacancy/vacancy-1',
    );
    expect(element.querySelector('[pane] .refused a')?.classList).toContain('link');
    expect(
      [...element.querySelectorAll('[pane] .refused li')].map((li) =>
        li.firstChild?.parentElement?.textContent?.replace(/\s+/g, ' ').split(' · ')[0].trim(),
      ),
    ).toEqual(['Senior Java Engineer, Example Systems AG', 'vacancy-2']);
    expect(element.querySelector('[pane] .refused span')?.textContent).toBe(
      'Vacancy vacancy-1: quote not found',
    );
    expect(element.querySelector('[pane] h4:has(+ .refused) small')?.textContent).toBe('2');
    expect(
      element.querySelector('[pane] h4:has(+ .refused) app-status-icon .sr-only')?.textContent,
    ).toBe(
      'The agent evaluates them; the built-in evaluation tries again after 7 days, with new criteria or after Evaluate again',
    );
  });

  it('promises no Evaluate again in the note on skipped vacancies with Evaluate on /jobs', async () => {
    const skipped = {
      vacancyId: 'vacancy-1',
      role: null,
      company: null,
      stage: 'rating' as const,
      criteriaVersion: 1,
      reason: 'quote not found',
    };
    await openRuns(
      [],
      [builtInRunOf({}, { refused: [skipped] })],
      withBuiltIn({ blockedBy: 'by_agent' }),
    );

    expect(
      element.querySelector('[pane] h4:has(+ .refused) app-status-icon .sr-only')?.textContent,
    ).toBe('The agent evaluates them');
  });

  it('names a replaced model the key no longer lists', async () => {
    await openRuns(
      [],
      [
        builtInRunOf(
          {},
          { tasks: [taskOf('rating', { model: SONNET, insteadOf: 'claude-sonnet-5' })] },
        ),
      ],
    );

    expect(modelRows()[0][1]).toContain('Stands in for Sonnet 5, which this key does not offer.');
  });

  it('names the task and the model which stopped a run', async () => {
    await openRuns(
      [],
      [
        builtInRunOf(
          { status: 'failed', errors: ['No model was called.'] },
          {
            stopReason: 'model_unavailable',
            failed: { task: 'rating', provider: 'anthropic', model: 'Claude Opus 5.5' },
          },
        ),
      ],
    );

    expect(element.querySelector('[pane] app-attention .text')?.textContent).toBe(
      'Evaluation stopped: the task “Rating” could not use Opus 5.5 (Anthropic).',
    );
  });

  it('says why a run that found no model stopped, with the button of the fix', async () => {
    await openRuns(
      [],
      [
        builtInRunOf(
          { status: 'failed', errors: ['No model was called.'] },
          { tasks: [], usage: [], costUsd: 0, stopReason: 'model_unavailable' },
        ),
      ],
    );
    const pane = element.querySelector('[pane]')?.textContent?.replace(/\s+/g, ' ') ?? '';

    expect(pane).toContain('the run chose no model');
    expect(pane.match(/Models/g)).toHaveLength(1);
    expect(element.querySelector('[pane] app-attention .text')?.textContent).toBe(
      'Evaluation stopped: a task had no model it could use.',
    );
    expect(element.querySelector('[pane] app-attention .btn')?.textContent).toBe('Choose model');
    expect(element.querySelector('[pane] .fault-log')).toBeNull();
    expect(element.querySelector('[pane] .usage')).toBeNull();
    expect(element.querySelector('app-run-list .sub')?.textContent).toBe(
      'Stopped: a task had no model',
    );
  });

  it.each([
    [
      [
        'No brief of Example Systems AG: no answer',
        'Fault of the server: java.lang.IllegalStateException: No rules',
      ],
      'Evaluation stopped by a server error (java.lang.IllegalStateException: No rules).',
    ],
    [[], 'Evaluation stopped by a server error.'],
  ])(
    'gives the error that ended a run on a fault and where the log is: %j',
    async (errors, sentence) => {
      await openRuns([], [builtInRunOf({ status: 'failed', errors }, { stopReason: 'fault' })]);

      expect(element.querySelector('[pane] app-attention .text')?.textContent).toBe(sentence);
      expect(element.querySelector('[pane] .fault-log code')?.textContent).toBe(
        'docker compose logs app',
      );
    },
  );

  it('stops a running built-in run from its pane', async () => {
    await openRuns(
      [],
      [builtInRunOf({ status: 'running', finishedAt: null }, { stopReason: null })],
    );
    expect(rows()[0]).toContain('running');

    (element.querySelector('[pane] .actions button') as HTMLButtonElement).click();

    http
      .expectOne({ method: 'POST', url: '/api/evaluation/runs/e1/stop' })
      .flush(
        builtInRunOf(
          { status: 'running', finishedAt: null },
          { stopRequested: true, stopReason: null },
        ),
      );
    expect(element.querySelector('[pane] app-pill')?.textContent).toContain('Running');
  });

  it('sends one stop from the pane and stays busy until the runs are read again', async () => {
    const running = builtInRunOf({ status: 'running', finishedAt: null }, { stopReason: null });
    await openRuns([], [running]);
    const stop = () => element.querySelector<HTMLButtonElement>('[pane] .actions button')!;

    stop().click();
    stop().click();
    const post = http.expectOne({ method: 'POST', url: '/api/evaluation/runs/e1/stop' });
    post.flush(running);
    const reread = await vi.waitFor(() => {
      TestBed.tick();
      return http.expectOne('/api/runs?stage=evaluate&page=0');
    });
    stop().click();

    expect(stop().getAttribute('aria-disabled')).toBe('true');
    http.expectNone({ method: 'POST', url: '/api/evaluation/runs/e1/stop' });
    reread.flush(page([running]));
    await vi.waitFor(async () => {
      await render();
      expect(stop().hasAttribute('aria-disabled')).toBe(false);
    });
  });
});

describe('EvaluatePage after a failed read', () => {
  let http: HttpTestingController;
  let harness: RouterTestingHarness;
  let element: HTMLElement;
  /** The addresses the server fails to read. */
  let down: string[] = [];

  const DOWN = { status: 503, statusText: 'Down' };

  /** Answers every read of the view until nothing more is asked. */
  async function settle(): Promise<string[]> {
    const read: string[] = [];
    for (let round = 0; round < 10; round++) {
      TestBed.tick();
      await new Promise((resolve) => setTimeout(resolve));
      for (const request of http.match((r) => r.method === 'GET')) {
        if (request.cancelled) continue;
        const url = request.request.url;
        read.push(url);
        if (down.includes(url)) request.flush(null, DOWN);
        else request.flush(body(url));
      }
    }
    harness.detectChanges();
    return read;
  }

  function body(url: string): object {
    if (url === '/api/pipeline') return PIPELINE;
    if (url === '/api/criteria') return CRITERIA;
    if (url === '/api/vacancies') return page([summary({ status: 'filtered' })]);
    if (url.startsWith('/api/vacancies/')) return detail({ status: 'filtered' });
    if (url.startsWith('/api/companies/')) return company();
    return [];
  }

  async function open(view: string, failing: string[]): Promise<void> {
    down = failing;
    TestBed.configureTestingModule({
      providers: [
        provideHttpClientTesting(),
        provideRouter([{ path: 'evaluate', component: EvaluatePage }], withComponentInputBinding()),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    harness = await RouterTestingHarness.create();
    void harness.navigateByUrl(`/evaluate?view=${view}`);
    await settle();
    element = harness.routeNativeElement as HTMLElement;
  }

  const problems = (part: string) =>
    [...element.querySelectorAll(`${part} app-load-problem .text`)].map((line) => line.textContent);

  async function retry(part: string): Promise<string[]> {
    down = [];
    element.querySelector<HTMLButtonElement>(`${part} app-load-problem button`)!.click();
    return (await settle()).filter((url) => url !== '/api/pipeline');
  }

  it.each(['filtered', 'rated', 'waiting'])(
    'says in the pane of %s why the vacancy is missing, and Retry reads it',
    async (view) => {
      await open(view, ['/api/vacancies/v1']);
      expect(problems('[pane]')).toEqual([en.problem.serverFailed]);
      expect(element.querySelector('[pane] [role=status]')).toBeNull();

      const read = await retry('[pane]');

      expect(read[0]).toBe('/api/vacancies/v1');
      expect(read).not.toContain('/api/vacancies');
      expect(read).not.toContain('/api/sources');
      expect(problems('[pane]')).toEqual([]);
      expect(element.querySelector('[pane] .pane-head h3')).not.toBeNull();
    },
  );

  it('says in the pane of rated why the company card is missing, and Retry reads it', async () => {
    await open('rated', ['/api/companies/c1']);
    expect(problems('[pane]')).toEqual([en.problem.serverFailed]);
    expect(element.querySelector('[pane] app-company-card')).toBeNull();

    const read = await retry('[pane]');

    expect(read).toEqual(['/api/companies/c1']);
    expect(problems('[pane]')).toEqual([]);
    expect(element.querySelector('[pane] app-company-card')).not.toBeNull();
  });

  it.each(['filtered', 'rated', 'waiting'])(
    'draws the list and the pane of %s without the sources, and Retry reads them',
    async (view) => {
      await open(view, ['/api/sources']);
      expect(problems('[list]')).toEqual([en.problem.serverFailed]);
      expect(element.querySelectorAll('app-eval-list li')).toHaveLength(1);
      expect(element.querySelector('[pane] app-fact-grid')?.textContent).not.toBe('');

      const read = await retry('[list]');

      expect(read).toEqual(['/api/sources']);
      expect(problems('[list]')).toEqual([]);
    },
  );

  it.each(['filtered', 'rated'])(
    'says in %s that the criteria are missing, and Retry reads their versions',
    async (view) => {
      await open(view, ['/api/criteria/versions']);
      expect(problems('[list]')).toEqual([en.problem.serverFailed]);

      const read = await retry('[list]');

      expect(read).toEqual(['/api/criteria/versions']);
      expect(problems('[list]')).toEqual([]);
    },
  );
});

describe('evaluationDays', () => {
  it('puts the runs of both steps newest first under their day, and warns when batches came back short', () => {
    const now = new Date(2026, 10, 16, 20);
    const days = evaluationDays(
      en,
      F,
      [
        run({
          id: 'f1',
          stage: 'filter',
          startedAt: new Date(2026, 10, 16, 18, 32).toISOString(),
          finishedAt: new Date(2026, 10, 16, 18, 34).toISOString(),
          counters: { ...run().counters, taken: 12, submitted: 12 },
        }),
        run({
          id: 'r1',
          stage: 'rating',
          startedAt: new Date(2026, 10, 16, 18, 40).toISOString(),
          finishedAt: null,
          status: 'running',
          counters: { ...run().counters, taken: 9, submitted: 6 },
        }),
        run({
          id: 'r0',
          stage: 'rating',
          startedAt: new Date(2026, 10, 15, 6, 10).toISOString(),
          finishedAt: new Date(2026, 10, 15, 6, 44).toISOString(),
          counters: { ...run().counters, taken: 9, submitted: 6 },
        }),
      ],
      now,
    );

    expect(
      days.map((day) => [day.day, ...day.rows.map((r) => `${r.title} ${r.status} ${r.took}`)]),
    ).toEqual([
      ['Today', '18:40, Agent run running', '18:32, Agent ok 2 min'],
      ['Yesterday', '06:10, Agent warn 34 min'],
    ]);
    expect(days[0].rows.map((row) => row.summary)).toEqual(['6 of 9 evaluated', '12 evaluated']);
    expect(days[1].rows[0].summary).toBe('6 of 9 evaluated');
  });
});

describe('evaluationDays in Russian', () => {
  it('says the step, the status and how many came back', () => {
    const now = new Date(2026, 10, 16, 20);
    const days = evaluationDays(
      ru,
      new Formats('ru'),
      [
        run({
          id: 'r1',
          stage: 'rating',
          startedAt: new Date(2026, 10, 16, 18, 40).toISOString(),
          finishedAt: new Date(2026, 10, 16, 18, 42).toISOString(),
          counters: { ...run().counters, taken: 9, submitted: 6 },
        }),
      ],
      now,
    );

    expect(days).toEqual([
      {
        day: 'Сегодня',
        rows: [
          {
            id: 'r1',
            status: 'warn',
            statusText: 'Завершён с проблемой',
            title: '18:40, Агент',
            summary: 'оценено: 6 из 9',
            took: '2 мин',
          },
        ],
      },
    ]);
  });
});
