import { I18n } from '../i18n/i18n';
import {
  HttpTestingController,
  provideHttpClientTesting,
  TestRequest,
} from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { Launch, LaunchPage } from '../api/run';
import { PipelineStore } from '../pipeline/pipeline-store';
import { Confirmation } from '../shared/confirm/confirmation';
import { RunsPage, RUNNING_POLL_MS } from './runs-page';
import { launch, run, source } from './test-data';
import { flushProblem } from '../api/problem-testing';
import { tipOf } from '../shared/tip/tip-testing';

const SOURCES = [
  source('jobsch', {
    keywords: ['java'],
    badge: { name: 'jobs.ch', letter: 'J', color: '#e30613' },
  }),
  source('linkedin', { enabled: false }),
];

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
    http.verify();
  });

  /** The strip's store reads the pipeline too; `whenStable` waits for that request. */
  function answerPipeline(): void {
    http
      .match('/api/pipeline')
      .forEach((request) => request.flush(null, { status: 503, statusText: 'Down' }));
  }

  async function answerLaunches(launches: Launch[]): Promise<void> {
    TestBed.tick();
    http.expectOne(LAUNCHES_URL).flush(page(launches));
    await fixture.whenStable();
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
    await fixture.whenStable();
  }

  it('lists the starts by day with what came of them', async () => {
    await answerLaunches([
      launch({ startedAt: new Date().toISOString(), finishedAt: new Date().toISOString() }),
    ]);

    expect(element.querySelector('app-run-list h3')?.textContent).toBe('Today');
    expect(element.querySelector('app-run-list .sub')?.textContent).toBe('9 new');
  });

  it('shows the first start in the pane with its runs by source', async () => {
    await answerLaunches([
      launch({
        runs: [
          run(),
          run({ id: 'r2', source: 'linkedin', marks: ['blocked'], errors: ['answered 999'] }),
        ],
      }),
    ]);

    const pane = element.querySelector('.pane') as HTMLElement;
    expect(pane.querySelector('app-pill')?.textContent).toBe('Finished with a problem');
    const cells = [...pane.querySelectorAll('app-data-table tbody tr')].map((row) =>
      [...row.querySelectorAll('td')].map((cell) =>
        (cell.querySelector('b') ?? cell).textContent?.trim(),
      ),
    );
    expect(cells[0]).toEqual(['jobs.ch', '251', '9', '6', '3', '0', '17']);
    expect(
      [...pane.querySelectorAll('app-data-table tbody .st')].map((icon) => tipOf(icon)),
    ).toEqual(['ok', 'stopped']);
    expect(
      [...pane.querySelectorAll('app-data-table th')].map((th) => th.textContent?.trim()),
    ).not.toContain('Result');
    expect(pane.querySelector('app-kv dt [aria-description="blocked"]')?.textContent).toBe(
      'Blocked by the site',
    );
    expect(pane.querySelector('.notice-error')?.textContent).toBe('linkedin: answered 999');
    expect(pane.querySelector('a')?.getAttribute('href')).toBe('/collect/raw?run=l1');
  });

  it('shows the start the user picks', async () => {
    await answerLaunches([
      launch(),
      launch({
        launchId: 'l2',
        trigger: 'manual',
        runs: [run({ counters: { ...run().counters, new: 4 } })],
      }),
    ]);

    (element.querySelectorAll('app-run-list button')[1] as HTMLButtonElement).click();
    await fixture.whenStable();

    expect(element.querySelector('.pane p')?.textContent).toBe('Started by Collect now');
    expect(element.querySelector('.pane app-kv')?.textContent).toContain('4');
  });

  it('shows the start the address names', async () => {
    fixture.componentRef.setInput('launch', 'l2');

    await answerLaunches([launch(), launch({ launchId: 'l2', trigger: 'manual' })]);

    expect(element.querySelector('.pane p')?.textContent).toBe('Started by Collect now');
  });

  it('keeps the picked start and the page in the address', async () => {
    await answerLaunches([launch(), launch({ launchId: 'l2' })]);

    (element.querySelectorAll('app-run-list button')[1] as HTMLButtonElement).click();
    await fixture.whenStable();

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

    expect(element.querySelector('.message[role="alert"]')?.textContent).toBe(
      'Сбой на сервере; причина в его журнале.',
    );
  });

  it('says when there are no runs yet', async () => {
    await answerLaunches([]);

    expect(element.querySelector('app-empty-state h3')?.textContent).toBe('No runs yet');
  });

  it('explains a dry run in the tooltip and the description of its box, not under the form', async () => {
    await answerLaunches([]);

    const box = element.querySelector<HTMLInputElement>('form input[type="checkbox"]')!;
    const hint = 'A dry run only searches and counts: it saves nothing.';
    expect(box.closest('label')?.getAttribute('title')).toBe(hint);
    expect(box.closest('label')?.textContent?.trim()).toBe('Dry run');
    expect(element.querySelector(`#${box.getAttribute('aria-describedby')}`)?.textContent).toBe(
      hint,
    );
    expect(element.querySelector('p.hint')).toBeNull();
  });

  it('marks a disabled source in the source choice', async () => {
    await answerLaunches([]);

    const options = [...element.querySelectorAll('option')].map((option) =>
      option.textContent?.trim(),
    );
    expect(options).toEqual(['All enabled', 'jobsch', 'linkedin (disabled)']);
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
    (element.querySelectorAll('app-run-list button')[1] as HTMLButtonElement).click();
    fixture.componentRef.setInput('launch', 'l2');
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

    expect(element.querySelector('.pane p')?.textContent).toContain('dry run');
  });

  it('asks before it collects and sends nothing on Cancel', async () => {
    await answerLaunches([]);

    expect(await questionOnCollect()).toBe('Collect from jobs.ch, up to 230 requests?');
    TestBed.inject(Confirmation).answer(false);
    await fixture.whenStable();

    http.expectNone({ method: 'POST', url: '/api/runs' });
    await vi.waitFor(() => {
      fixture.detectChanges();
      expect(element.querySelector('button[type=submit]')?.hasAttribute('disabled')).toBe(false);
    });
  });

  it('asks a dry run of one source for its searches only', async () => {
    await answerLaunches([]);
    await pickJobsChDry();

    expect(await questionOnCollect()).toBe('Search jobs.ch without saving, up to 30 requests?');
    TestBed.inject(Confirmation).answer(false);
  });

  it('says which sources were skipped and why', async () => {
    await answerLaunches([]);
    (await clickCollect()).flush({ runIds: ['r1', 'r2'] });
    await vi
      .waitFor(() => http.expectOne('/api/runs/r1'))
      .then((get) => get.flush(run({ status: 'running' })));
    await vi
      .waitFor(() => http.expectOne('/api/runs/r2'))
      .then((get) =>
        get.flush(
          run({
            id: 'r2',
            source: 'linkedin',
            status: 'failed',
            marks: ['skipped'],
            errors: ['Held off'],
          }),
        ),
      );
    await answerReload();

    const message = element.querySelector('[aria-live]')?.textContent;
    expect(message).toContain('Collection started: 1 run, skipped: 1.');
    expect(message).toContain('linkedin: Held off');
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
      'jobsch: The daily request budget of the source is spent',
    );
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

  it('reads the runs again when the strip started a collection', async () => {
    await answerLaunches([]);

    TestBed.inject(PipelineStore).refresh();

    await answerReload([launch()]);
    expect(element.querySelectorAll('app-run-list li')).toHaveLength(1);
  });
});
