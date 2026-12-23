import { I18n } from '../i18n/i18n';
import {
  HttpTestingController,
  provideHttpClientTesting,
  TestRequest,
} from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { Launch, LaunchPage } from '../api/run';
import { Pipeline } from '../api/pipeline';
import { PipelineStore } from '../pipeline/pipeline-store';
import { Confirmation } from '../shared/confirm/confirmation';
import { RunsPage, RUNNING_POLL_MS } from './runs-page';
import {
  at,
  cardCheck,
  launch,
  pausedRun,
  refusal,
  request,
  run,
  runRequests,
  source,
} from './test-data';
import { summary } from '../review/test-data';
import { flushProblem } from '../api/problem-testing';
import { tipOf } from '../shared/tip/tip-testing';
import { attention, PIPELINE } from '../pipeline/test-data';

const SOURCES = [
  source('jobsch', {
    keywords: ['java'],
    badge: { name: 'jobs.ch', letter: 'J', color: '#e30613' },
  }),
  source('linkedin', { enabled: false }),
];
const SWITCHED_OFF = SOURCES.map((each) => ({ ...each, enabled: false }));

function page(items: Launch[]): LaunchPage {
  return { items, page: 0, size: 50, total: items.length };
}

const LAUNCHES_URL = '/api/runs?stage=collect&page=0';

/** `whenStable` waits for open requests, so requests are answered before it is awaited. */
describe('RunsPage', () => {
  let fixture: ComponentFixture<RunsPage>;
  let http: HttpTestingController;
  let element: HTMLElement;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClientTesting(), provideRouter([])] });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(RunsPage);
    element = fixture.nativeElement;
    TestBed.tick();
    answerPipeline();
    http.expectOne('/api/sources').flush(SOURCES);
  });

  afterEach(() => {
    http.match('/api/pipeline');
    http.match((request) => request.url === '/api/vacancies');
    http.verify();
  });

  function pane(): HTMLElement {
    return element.querySelector('.pane') as HTMLElement;
  }

  async function pickRow(index: number): Promise<void> {
    (element.querySelectorAll('app-run-list .runrow')[index] as HTMLElement).click();
    await answerFresh();
    await fixture.whenStable();
  }

  /** The strip's store reads the pipeline too; `whenStable` waits for that request. */
  function answerPipeline(): void {
    http
      .match('/api/pipeline')
      .forEach((request) => request.flush(null, { status: 503, statusText: 'Down' }));
  }

  async function answerLaunches(launches: Launch[]): Promise<void> {
    TestBed.tick();
    http.expectOne(LAUNCHES_URL).flush(page(launches));
    await answerFresh();
    await fixture.whenStable();
  }

  /** The pane reads the new vacancies of the start it shows; none unless a test answers them itself. */
  async function answerFresh(): Promise<void> {
    await new Promise((resolve) => setTimeout(resolve));
    TestBed.tick();
    http
      .match((request) => request.url === '/api/vacancies')
      .filter((request) => !request.cancelled)
      .forEach((request) => request.flush({ items: [], page: 0, size: 20, total: 0 }));
  }

  async function questionOnCollect(): Promise<string | undefined> {
    (element.querySelector('button[type=submit]') as HTMLButtonElement).click();
    await vi.waitFor(() => http.expectOne('/api/sources').flush(SOURCES));
    const confirmation = TestBed.inject(Confirmation);
    await vi.waitFor(() => expect(confirmation.question()).not.toBeNull());
    return confirmation.question()?.title;
  }

  async function clickCollect(): Promise<TestRequest> {
    await questionOnCollect();
    TestBed.inject(Confirmation).answer(true);
    return vi.waitFor(() => http.expectOne({ method: 'POST', url: '/api/runs' }));
  }

  async function pickJobsChDry(): Promise<void> {
    const select = element.querySelector('select') as HTMLSelectElement;
    select.value = 'jobsch';
    select.dispatchEvent(new Event('input'));
    (element.querySelector('input[type=checkbox]') as HTMLInputElement).click();
    await fixture.whenStable();
  }

  async function answerReload(launches: Launch[] = []): Promise<void> {
    await vi.waitFor(() => {
      TestBed.tick();
      http.expectOne(LAUNCHES_URL).flush(page(launches));
    });
    answerPipeline();
    TestBed.tick();
    http.match('/api/sources').forEach((request) => request.flush(SOURCES));
    await answerFresh();
    await fixture.whenStable();
  }

  describe('a launch that runs', () => {
    const STOP = { method: 'POST', url: '/api/runs/launches/l1/stop' };
    const button = () => element.querySelector('button[type=submit]') as HTMLButtonElement;

    async function pipelineSays(collect: Partial<Pipeline['collect']>): Promise<void> {
      TestBed.inject(PipelineStore).reload();
      TestBed.tick();
      http.expectOne('/api/pipeline').flush({
        ...PIPELINE,
        collect: { ...PIPELINE.collect, ...collect },
      });
      await answerFresh();
      await fixture.whenStable();
    }

    beforeEach(async () => {
      await answerLaunches([launch()]);
      await pipelineSays({});
    });

    it('offers Stop in the place of Collect now and asks no question', async () => {
      expect(button().textContent.trim()).toBe('Stop');
      button().focus();

      button().click();
      http.expectOne(STOP).flush({});
      await answerReload();
      await pipelineSays({ stopping: true });

      expect(TestBed.inject(Confirmation).question()).toBeNull();
      expect(document.activeElement).toBe(button());
    });

    it('takes no press while it stops, and says what still happens', async () => {
      await pipelineSays({ stopping: true });

      button().click();

      http.expectNone(STOP);
      http.expectNone({ method: 'POST', url: '/api/runs' });
      expect(button().textContent.trim()).toBe('Stopping…');
      expect(button().getAttribute('aria-disabled')).toBe('true');
      expect(element.querySelector('#stop-note')?.textContent).toContain('everything found');
    });

    it('reads the launches again once the launch ends', async () => {
      TestBed.inject(PipelineStore).reload();
      TestBed.tick();
      http.expectOne('/api/pipeline').flush({
        ...PIPELINE,
        collect: { ...PIPELINE.collect, launchId: null, running: false },
      });

      await answerReload([launch()]);

      expect(button().textContent.trim()).toBe('Collect now');
    });
  });

  it('reads the sources again once a run ends, and links the texts that wait to their source', async () => {
    const going = run({ status: 'running', finishedAt: null });
    await answerLaunches([launch({ status: 'running', finishedAt: null, runs: [going] })]);
    TestBed.inject(PipelineStore).collected();

    await vi.waitFor(() => {
      TestBed.tick();
      http.expectOne(LAUNCHES_URL).flush(page([launch()]));
    });
    answerPipeline();
    await vi.waitFor(() => {
      TestBed.tick();
      http.expectOne('/api/sources').flush(SOURCES.map((each) => ({ ...each, textsWaiting: 153 })));
    });
    await answerFresh();
    await fixture.whenStable();

    expect(pane().textContent).toContain('153 jobs.ch vacancies wait for their text');
    expect(pane().querySelector('a.btn')?.getAttribute('href')).toBe(
      '/settings/sources?card=jobsch',
    );
  });

  it('lists the starts by day with what came of them', async () => {
    await answerLaunches([
      launch({ startedAt: new Date().toISOString(), finishedAt: new Date().toISOString() }),
    ]);

    expect(element.querySelector('app-run-list h3')?.textContent).toBe('Today');
    expect(element.querySelector('app-run-list .sub')?.textContent).toBe('9 new');
  });

  it('shows the first start in the pane: what stopped, its runs by source and their total', async () => {
    await answerLaunches([
      launch({
        runs: [
          run({ counters: { ...run().counters, titleRejected: 0, merged: 2 } }),
          run({
            id: 'r2',
            source: 'linkedin',
            marks: ['blocked'],
            refusal: refusal(999),
          }),
        ],
      }),
    ]);

    expect(pane().querySelector('app-attention li')?.textContent?.trim()).toMatch(
      /linkedin stopped: the site blocked the search \(code 999\)\.\s*Source settings$/,
    );
    const cells = [...pane().querySelectorAll('app-data-table tbody tr')].map((row) =>
      [...row.querySelectorAll('td')].map((cell) =>
        (cell.querySelector('b') ?? cell).textContent?.trim(),
      ),
    );
    expect(cells).toEqual([
      ['jobs.ch', '251', '9', '0', '2', '3', '17'],
      ['linkedin', '251', '9', '6', '0', '3', '17'],
      ['Total', '502', '18', '6', '2', '6', '34'],
    ]);
    expect(
      [...pane().querySelectorAll('app-data-table tbody .st')].map((icon) => tipOf(icon)),
    ).toEqual(['ok', 'stopped']);
  });

  it('shows the first new vacancies of the start with a link to all of them', async () => {
    TestBed.tick();
    http.expectOne(LAUNCHES_URL).flush(page([launch()]));
    await new Promise((resolve) => setTimeout(resolve));
    TestBed.tick();

    http
      .expectOne((request) => request.url === '/api/vacancies')
      .flush({ items: [summary(), summary({ id: 'v2' })], page: 0, size: 20, total: 9 });
    await fixture.whenStable();

    expect(pane().querySelector('section h3')?.textContent?.replace(/\s+/g, ' ').trim()).toBe(
      'New vacancies2 of 9',
    );
    expect(pane().querySelectorAll('app-who')).toHaveLength(2);
    expect(pane().querySelector('.note a')?.getAttribute('href')).toBe('/collect/raw?run=l1');
    expect(pane().querySelector('.note a')?.textContent?.trim()).toBe('All 9');
  });

  describe('the new vacancies between two polls', () => {
    const rows = () =>
      [...pane().querySelectorAll('app-who')].map((who) => who.textContent?.trim());

    async function freshRequest(): Promise<TestRequest> {
      return vi.waitFor(() => {
        TestBed.tick();
        const [request] = http
          .match((request) => request.url === '/api/vacancies')
          .filter((request) => !request.cancelled);
        expect(request).toBeDefined();
        return request;
      });
    }

    function answerWith(request: TestRequest, ...roles: string[]): Promise<unknown> {
      const items = roles.map((role) => summary({ id: role, role }));
      request.flush({ items, page: 0, size: 20, total: items.length });
      return fixture.whenStable();
    }

    async function poll(): Promise<TestRequest> {
      TestBed.inject(PipelineStore).collected();
      await vi.waitFor(() => {
        TestBed.tick();
        http.expectOne(LAUNCHES_URL).flush(page([launch(), launch({ launchId: 'l2' })]));
      });
      answerPipeline();
      return freshRequest();
    }

    beforeEach(async () => {
      TestBed.tick();
      http.expectOne(LAUNCHES_URL).flush(page([launch(), launch({ launchId: 'l2' })]));
      await answerWith(await freshRequest(), 'First role');
    });

    it('keeps the rows until the answer replaces them', async () => {
      const request = await poll();
      fixture.detectChanges();

      expect(rows()).toEqual([expect.stringContaining('First role')]);

      await answerWith(request, 'Second role', 'First role');

      expect(rows()).toEqual([
        expect.stringContaining('Second role'),
        expect.stringContaining('First role'),
      ]);
    });

    it('keeps the rows when the read fails, and Retry reads again', async () => {
      (await poll()).flush(null, { status: 503, statusText: 'Down' });
      await fixture.whenStable();

      expect(rows()).toHaveLength(1);

      element.querySelector<HTMLButtonElement>('app-load-problem button')!.click();
      const retried = await freshRequest();
      fixture.detectChanges();

      expect(rows()).toHaveLength(1);

      await answerWith(retried, 'Second role');

      expect(rows()).toEqual([expect.stringContaining('Second role')]);
      expect(element.querySelector('app-load-problem')).toBeNull();
    });

    it('keeps the load problem while the next poll reads again', async () => {
      (await poll()).flush(null, { status: 503, statusText: 'Down' });
      await fixture.whenStable();

      await poll();
      fixture.detectChanges();

      expect(element.querySelector('app-load-problem')).not.toBeNull();
      expect(rows()).toHaveLength(1);
    });

    it('shows no rows of the previous start after another is picked', async () => {
      (element.querySelectorAll('app-run-list .runrow')[1] as HTMLElement).click();
      const request = await freshRequest();
      fixture.detectChanges();

      expect(rows()).toEqual([]);

      request.flush(null, { status: 503, statusText: 'Down' });
      await fixture.whenStable();

      expect(rows()).toEqual([]);
    });
  });

  it('marks a dry run and reads no new vacancies for it', async () => {
    await answerLaunches([launch({ dryRun: true })]);

    expect(pane().querySelector('app-pill')?.textContent).toBe('Dry run');
    http.expectNone((request) => request.url === '/api/vacancies');
  });

  it('shows the start the user picks', async () => {
    await answerLaunches([launch(), launch({ launchId: 'l2', startedAt: at(7) })]);

    await pickRow(1);

    expect(pane().querySelector('h2')?.textContent).toContain('07:00');
  });

  it('shows the start the address names', async () => {
    fixture.componentRef.setInput('launch', 'l2');

    await answerLaunches([launch(), launch({ launchId: 'l2', startedAt: at(7) })]);

    expect(pane().querySelector('h2')?.textContent).toContain('07:00');
  });

  it('keeps the picked start and the page in the address', async () => {
    await answerLaunches([launch(), launch({ launchId: 'l2' })]);

    await pickRow(1);

    expect(TestBed.inject(Router).url).toBe('/?launch=l2');
  });

  it('reads the page the address names', async () => {
    fixture.componentRef.setInput('page', '3');
    TestBed.tick();
    http.match(LAUNCHES_URL);

    http.expectOne('/api/runs?stage=collect&page=2').flush(page([launch()]));
  });

  it('says in the language of the interface that the server failed', async () => {
    await TestBed.inject(I18n).use('ru');
    TestBed.tick();
    http.expectOne(LAUNCHES_URL).flush(null, { status: 503, statusText: 'Down' });
    await fixture.whenStable();

    expect(element.querySelector('app-load-problem .text')?.textContent).toBe(
      'Сбой на сервере; причина в его журнале.',
    );
  });

  it('says when there are no runs yet', async () => {
    await answerLaunches([]);

    expect(element.querySelector('app-empty-state h3')?.textContent).toBe('No runs yet');
  });

  it('explains a dry run in the bubble and the description of its box, not under the form', async () => {
    await answerLaunches([]);

    const box = element.querySelector<HTMLInputElement>('form input[type="checkbox"]')!;
    const hint = 'A dry run only searches and counts: it saves nothing.';
    expect(box.closest('label')?.getAttribute('aria-description')).toBe(hint);
    expect(box.closest('label')?.textContent?.trim()).toBe('Dry run');
    expect(element.querySelector(`#${box.getAttribute('aria-describedby')}`)?.textContent).toBe(
      hint,
    );
    expect(element.querySelector('p.hint')).toBeNull();
  });

  const options = () =>
    [...element.querySelectorAll('option')].map((option) => option.textContent?.trim());

  it('offers only the enabled sources in the source choice', async () => {
    await answerLaunches([]);

    expect(options()).toEqual(['All enabled sources', 'jobs.ch']);
  });

  it('names a disabled source in an earlier run', async () => {
    await answerLaunches([launch({ runs: [run({ source: 'linkedin' })] })]);

    expect(pane().querySelector('app-data-table tbody td b')?.textContent).toBe('linkedin');
  });

  it('sends nothing for a source switched off since it was picked, and drops it', async () => {
    await answerLaunches([]);
    await pickJobsChDry();

    (element.querySelector('button[type=submit]') as HTMLButtonElement).click();
    await vi.waitFor(() => http.expectOne('/api/sources').flush(SWITCHED_OFF));
    await vi.waitFor(() => {
      TestBed.tick();
      http.expectOne('/api/sources').flush(SWITCHED_OFF);
    });
    await fixture.whenStable();

    expect(TestBed.inject(Confirmation).question()).toBeNull();
    http.expectNone({ method: 'POST', url: '/api/runs' });
    expect(element.querySelector('[aria-live]')?.textContent).toContain(
      'jobs.ch is switched off, so nothing was sent.',
    );
    expect(options()).toEqual(['All enabled sources']);
    expect(element.querySelector('select')?.value).toBe('');
  });

  it('starts a dry run of one source and shows the new start', async () => {
    await answerLaunches([]);
    await pickJobsChDry();

    const request = await clickCollect();

    expect(request.request.body).toEqual({ source: 'jobsch', dryRun: true });
    request.flush({ runIds: ['r1'] });
    await vi
      .waitFor(() => http.expectOne('/api/runs/r1'))
      .then((get) => get.flush(run({ status: 'running' })));
    await answerReload([launch({ status: 'running', finishedAt: null })]);

    expect(element.querySelector('[aria-live]')?.textContent).toContain(
      'Collection started: 1 run.',
    );
    expect(element.querySelector('app-run-list .took')?.textContent).toBe('running');
  });

  it('shows the new start instead of the one picked before Collect now', async () => {
    await answerLaunches([launch(), launch({ launchId: 'l2', trigger: 'manual' })]);
    (element.querySelectorAll('app-run-list .runrow')[1] as HTMLElement).click();
    fixture.componentRef.setInput('launch', 'l2');
    await answerFresh();
    await fixture.whenStable();

    (await clickCollect()).flush({ runIds: [] });
    await vi.waitFor(() => expect(TestBed.inject(Router).url).toBe('/'));
    fixture.componentRef.setInput('launch', undefined);
    fixture.detectChanges();
    await answerReload([
      launch({ launchId: 'l3', dryRun: true }),
      launch(),
      launch({ launchId: 'l2', trigger: 'manual' }),
    ]);

    expect(pane().querySelector('app-pill')?.textContent).toBe('Dry run');
  });

  it('asks before it collects and sends nothing on Cancel', async () => {
    await answerLaunches([]);

    expect(await questionOnCollect()).toBe('Collect from jobs.ch, up to 230 requests?');
    TestBed.inject(Confirmation).answer(false);
    await fixture.whenStable();

    http.expectNone({ method: 'POST', url: '/api/runs' });
    await vi.waitFor(() => {
      fixture.detectChanges();
      expect(element.querySelector('button[type=submit]')?.hasAttribute('aria-busy')).toBe(false);
    });
  });

  it('asks a dry run of one source for its searches only', async () => {
    await answerLaunches([]);
    await pickJobsChDry();

    expect(await questionOnCollect()).toBe('Search jobs.ch without saving, up to 30 requests?');
    TestBed.inject(Confirmation).answer(false);
  });

  describe('a source skipped because of its pause', () => {
    const LINKEDIN = source('linkedin', {
      badge: { name: 'LinkedIn', letter: 'in', color: '#0a66c2' },
      keywords: ['java'],
      nextRunAt: new Date(Date.now() + 86_400_000).toISOString(),
      nextRunReason: 'interval',
    });
    const message = () => element.querySelector<HTMLElement>('.start-result');
    const anyway = () => message()?.querySelector<HTMLButtonElement>('button') ?? null;
    const confirmation = () => TestBed.inject(Confirmation);

    beforeEach(() => document.body.append(element));
    afterEach(() => element.remove());

    async function answerRuns(...runs: ReturnType<typeof run>[]): Promise<void> {
      await vi.waitFor(() =>
        runs.forEach((each) => http.expectOne(`/api/runs/${each.id}`).flush(each)),
      );
      await vi.waitFor(() => {
        fixture.detectChanges();
        http.match(LAUNCHES_URL).forEach((reload) => reload.flush(page([])));
        answerPipeline();
        fixture.detectChanges();
        expect(element.querySelector('button[type=submit]')?.hasAttribute('aria-busy')).toBe(false);
      });
      await fixture.whenStable();
    }

    async function skipped(): Promise<void> {
      await answerLaunches([]);
      (await clickCollect()).flush({ runIds: ['r1', 'r2'] });
      await answerRuns(run({ status: 'running' }), pausedRun({ id: 'r2', dryRun: true }));
    }

    async function pressAnyway(): Promise<void> {
      anyway()!.focus();
      anyway()!.click();
      await vi.waitFor(() => http.expectOne('/api/sources').flush([SOURCES[0], LINKEDIN]));
      await vi.waitFor(() => expect(confirmation().question()).not.toBeNull());
    }

    async function startAnyway(): Promise<TestRequest> {
      await pressAnyway();
      confirmation().answer(true);
      return vi.waitFor(() => http.expectOne({ method: 'POST', url: '/api/runs' }));
    }

    it('is named beside what started, with its button', async () => {
      await skipped();

      expect(message()?.querySelector('p')?.textContent).toBe(
        'Collection started: 1 run, skipped: 1.',
      );
      expect(message()?.querySelector('li')?.textContent).toContain(
        'The last run of linkedin was less than 6 hours ago.',
      );
      expect(anyway()?.textContent?.trim()).toBe('Start anyway');
    });

    it('starts alone and forced, dry as before, and the focus goes to the new message', async () => {
      await skipped();

      const post = await startAnyway();

      expect(post.request.body).toEqual({ source: 'linkedin', dryRun: true, force: true });
      post.flush({ runIds: ['r3'] });
      await answerRuns(run({ id: 'r3', source: 'linkedin', status: 'running' }));
      expect(message()?.textContent?.trim()).toBe('Collection started: 1 run.');
      expect(document.activeElement).toBe(message());
    });

    it('keeps its message and button on Cancel', async () => {
      await skipped();
      await pressAnyway();

      expect(confirmation().question()?.title).toBe(
        'Search LinkedIn without saving, up to 30 requests?',
      );
      confirmation().answer(false);
      await fixture.whenStable();

      http.expectNone({ method: 'POST', url: '/api/runs' });
      expect(document.activeElement).toBe(anyway());
    });

    it('can be pressed again after a collection that runs refused it', async () => {
      await skipped();

      flushProblem(await startAnyway(), 409, 'A collection is already running: runs r1', {
        runIds: ['r1'],
      });
      await answerRuns();

      expect(message()?.textContent).toContain('A collection is already running.');
      expect(document.activeElement).toBe(anyway());
    });
  });

  it('warns when every source was skipped for its budget', async () => {
    await answerLaunches([]);
    (await clickCollect()).flush({ runIds: ['r1'] });
    await vi
      .waitFor(() => http.expectOne('/api/runs/r1'))
      .then((get) => get.flush(run({ marks: ['budget', 'skipped'] })));
    await answerReload();

    const notice = element.querySelector('[aria-live] div');
    expect(notice?.className).toContain('notice-warn');
    expect(notice?.textContent).toContain(
      'jobs.ch: The daily request budget of the source is spent',
    );
    expect(notice?.textContent).toContain('Nothing was started.');
    expect(notice?.querySelector('button')).toBeNull();
  });

  describe('the fix of a failed run', () => {
    const FAILED = launch({ runs: [run({ status: 'failed', errors: ['jobs.ch answered 503'] })] });

    const fix = () => element.querySelector<HTMLButtonElement>('app-attention button')!;
    const collectNow = () => element.querySelector<HTMLButtonElement>('button[type=submit]')!;
    const busy = () => [fix(), collectNow()].map((button) => button.getAttribute('aria-disabled'));

    async function pressTwice(): Promise<TestRequest> {
      fix().click();
      fix().click();
      await vi.waitFor(() => http.expectOne('/api/sources').flush(SOURCES));
      const confirmation = TestBed.inject(Confirmation);
      await vi.waitFor(() => expect(confirmation.question()).not.toBeNull());
      confirmation.answer(true);
      return vi.waitFor(() => http.expectOne({ method: 'POST', url: '/api/runs' }));
    }

    it('starts once, with Collect now busy too, until the list is read again', async () => {
      await answerLaunches([FAILED]);

      const post = await pressTwice();
      collectNow().click();
      TestBed.tick();

      expect(busy()).toEqual(['true', 'true']);
      http.expectNone('/api/sources');
      post.flush({ runIds: ['r1'] });
      await answerReload([FAILED]);
      await vi.waitFor(() => {
        answerPipeline();
        fixture.detectChanges();
        expect(busy()).toEqual([null, null]);
      });
    });
  });

  it('says so when a collection is already running', async () => {
    await answerLaunches([]);

    flushProblem(await clickCollect(), 409, 'A collection is already running: runs r1', {
      runIds: ['r1'],
    });
    await answerReload();

    expect(element.querySelector('[aria-live]')?.textContent).toContain(
      'A collection is already running.',
    );
  });

  it('reads the runs again while one is in progress', async () => {
    await answerLaunches([launch({ status: 'running', finishedAt: null })]);

    const poll = await vi.waitFor(() => http.expectOne(LAUNCHES_URL), {
      timeout: RUNNING_POLL_MS + 1000,
    });

    poll.flush(page([launch()]));
  });

  it('keeps the running clocks in place over a poll, so that they turn on', async () => {
    const going = (found: number) =>
      launch({
        status: 'running',
        finishedAt: null,
        runs: [run({ status: 'running', counters: { ...run().counters, found } })],
      });
    const clocks = () => [
      element.querySelector('app-run-list .st.run .hand'),
      element.querySelector('app-data-table .st.run .hand'),
    ];
    await answerLaunches([going(1)]);
    const before = clocks();

    const poll = await vi.waitFor(() => http.expectOne(LAUNCHES_URL), {
      timeout: RUNNING_POLL_MS + 1000,
    });
    poll.flush(page([going(2)]));
    await answerFresh();
    await fixture.whenStable();

    expect(before).not.toContain(null);
    expect(clocks()[0]).toBe(before[0]);
    expect(clocks()[1]).toBe(before[1]);
  });

  it('shows the card check of the start, and no block for a start without one', async () => {
    await answerLaunches([
      launch({ runs: [run({ cardCheck: cardCheck() })] }),
      launch({ launchId: 'l2' }),
    ]);

    const block = pane().querySelector('.card-checks');

    expect(block?.querySelector('h3')?.textContent).toBe('Card check');
    expect(block?.textContent).toContain('claude-haiku-4-5');

    await pickRow(1);

    expect(pane().querySelector('.card-checks')).toBeNull();
  });

  describe('the requests of a source', () => {
    const REQUESTS_URL = '/api/runs/r1/requests?page=0';
    const name = () => element.querySelector<HTMLButtonElement>('[data-run="r1"]')!;
    const dialog = () => element.querySelector('app-run-requests-dialog');

    async function answerRequests(): Promise<void> {
      TestBed.tick();
      http.expectOne(REQUESTS_URL).flush(runRequests([request()], { status: 'ok' }));
      await fixture.whenStable();
    }

    async function openFromAddress(
      id: string,
      answer: (request: TestRequest) => void,
    ): Promise<void> {
      fixture.componentRef.setInput('requests', id);
      TestBed.tick();
      http.expectOne(LAUNCHES_URL).flush(page([launch()]));
      await answerFresh();
      answer(http.expectOne(`/api/runs/${id}/requests?page=0`));
      await fixture.whenStable();
    }

    beforeEach(() => document.body.append(element));
    afterEach(() => element.remove());

    it('opens from the name of the source, keeps it in the address and gives the focus back', async () => {
      await answerLaunches([launch()]);
      expect(name().getAttribute('aria-label')).toBe('jobs.ch, show its requests');

      name().click();
      await answerRequests();

      expect(dialog()?.querySelector('h2')?.textContent).toBe('Requests to jobs.ch');
      await vi.waitFor(() => expect(TestBed.inject(Router).url).toBe('/?launch=l1&requests=r1'));

      dialog()!.querySelector<HTMLButtonElement>('header button')!.click();
      await fixture.whenStable();

      expect(dialog()).toBeNull();
      expect(document.activeElement).toBe(name());
      await vi.waitFor(() => expect(TestBed.inject(Router).url).toBe('/?launch=l1'));
    });

    it('opens from the address, and the focus goes to the name of the source on Close', async () => {
      await openFromAddress('r1', (asked) =>
        asked.flush(runRequests([request()], { status: 'ok' })),
      );

      dialog()!.querySelector<HTMLButtonElement>('header button')!.click();
      await fixture.whenStable();

      expect(document.activeElement).toBe(name());
    });

    it('gives the focus to the current start when the list does not show the run', async () => {
      await openFromAddress('gone', (asked) => flushProblem(asked, 404, 'Unknown run: gone'));
      expect(dialog()?.textContent).toContain('There is no such run.');

      dialog()!.querySelector<HTMLButtonElement>('header button')!.click();
      await fixture.whenStable();

      expect(document.activeElement).toBe(element.querySelector('app-run-list .is-current'));
    });

    it.each([
      ['is going and sent none yet', { status: 'running' as const }, true],
      ['ended without one', { status: 'failed' as const }, false],
    ])('of a run that %s: the name opens them or not', async (_case, overrides, opens) => {
      const counters = { ...run().counters, requests: 0 };
      await answerLaunches([launch({ runs: [run({ ...overrides, counters })] })]);

      expect(name() !== null).toBe(opens);
      expect(pane().querySelector('app-data-table tbody b')?.textContent).toBe('jobs.ch');
    });
  });

  it('reads the runs again when the strip started a collection', async () => {
    await answerLaunches([]);

    TestBed.inject(PipelineStore).collected();

    await answerReload([launch()]);
    expect(element.querySelectorAll('app-run-list li')).toHaveLength(1);
  });
});

describe('RunsPage without the sources', () => {
  let fixture: ComponentFixture<RunsPage>;
  let http: HttpTestingController;
  let element: HTMLElement;

  async function answer(): Promise<void> {
    for (let round = 0; round < 3; round++) {
      await new Promise((resolve) => setTimeout(resolve));
      TestBed.tick();
      http
        .match('/api/pipeline')
        .forEach((request) => request.flush(null, { status: 503, statusText: 'Down' }));
      http
        .match((request) => request.url === '/api/vacancies')
        .filter((request) => !request.cancelled)
        .forEach((request) => request.flush({ items: [], page: 0, size: 20, total: 0 }));
    }
    await fixture.whenStable();
  }

  it('draws the runs, and Retry reads only the sources', async () => {
    TestBed.configureTestingModule({ providers: [provideHttpClientTesting(), provideRouter([])] });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(RunsPage);
    element = fixture.nativeElement;
    TestBed.tick();
    http.expectOne('/api/sources').flush(null, { status: 503, statusText: 'Down' });
    http.expectOne(LAUNCHES_URL).flush(page([launch()]));
    await answer();
    expect(element.querySelectorAll('app-run-list .runrow')).toHaveLength(1);
    expect(element.querySelector('app-load-problem .text')).not.toBeNull();

    element.querySelector<HTMLButtonElement>('app-load-problem button')!.click();
    TestBed.tick();
    http.expectOne('/api/sources').flush(SOURCES);
    http.expectNone(LAUNCHES_URL);
    await answer();

    expect(element.querySelector('app-load-problem')).toBeNull();
    expect(element.querySelectorAll('select option')).toHaveLength(2);
  });
});

describe('RunsPage with the pipeline answering last', () => {
  it('draws nothing of the list before it, then the problem with the list', async () => {
    TestBed.configureTestingModule({ providers: [provideHttpClientTesting(), provideRouter([])] });
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(RunsPage);
    const element = fixture.nativeElement as HTMLElement;
    TestBed.tick();
    const pipeline = http.expectOne('/api/pipeline');
    http.expectOne('/api/sources').flush(SOURCES);
    http.expectOne(LAUNCHES_URL).flush(page([]));
    await new Promise((resolve) => setTimeout(resolve));
    fixture.detectChanges();

    expect(element.querySelector('form.collect')).toBeNull();
    expect(element.querySelector('app-empty-state')).toBeNull();

    pipeline.flush({
      ...PIPELINE,
      attention: [attention({ kind: 'source_empty', name: 'jobs.ch' })],
    });
    await fixture.whenStable();

    expect(element.querySelector('app-stage-problems .text')?.textContent).toContain('jobs.ch');
    expect(element.querySelector('app-empty-state')).not.toBeNull();
    http.verify();
  });
});
