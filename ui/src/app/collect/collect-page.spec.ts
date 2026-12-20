import {
  HttpTestingController,
  provideHttpClientTesting,
  TestRequest,
} from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { Settings } from '../api/settings';
import { CollectPage } from './collect-page';
import { RawPage } from './raw-page';
import { RunsPage } from './runs-page';
import { PipelineStore } from '../pipeline/pipeline-store';
import { RouterTestingHarness } from '@angular/router/testing';
import { Launch } from '../api/run';
import { launch, run, source } from './test-data';

const IN_AN_HOUR = new Date(Date.now() + 3_600_000).toISOString();

const SETTINGS: Settings = {
  titleRules: { pass: [], fail: [], overrides: [] },
  companySuffixes: [],
  reevaluateDays: 60,
  dedupThreshold: 0.9,
  dedupLevelWords: ['senior'],
  dedupReferenceLabels: ['Job ID'],
  schedule: { enabled: true, cron: '0 0 6 * * *', zone: 'Europe/Zurich' },
  scheduleRuns: true,
  language: 'en',
  version: 1,
};

describe('CollectPage', () => {
  let fixture: ComponentFixture<CollectPage>;
  let http: HttpTestingController;
  let element: HTMLElement;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClientTesting(), provideRouter([{ path: '**', children: [] }])],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(CollectPage);
    element = fixture.nativeElement;
    TestBed.tick();
  });

  afterEach(() => http.verify());

  async function load(settings: Settings, launches: Launch[] = []): Promise<void> {
    http.expectOne('/api/sources').flush([
      source('jobsch', {
        badge: { name: 'jobs.ch', letter: 'J', color: '#000' },
        requestsToday: 212,
      }),
      source('linkedin', {
        badge: { name: 'LinkedIn', letter: 'L', color: '#000' },
        requestsToday: 38,
        nextRunAt: IN_AN_HOUR,
        nextRunReason: 'blocked',
      }),
      source('swissdevjobs', { enabled: false }),
    ]);
    http.expectOne('/api/settings').flush(settings);
    http
      .expectOne((request) => request.url === '/api/runs')
      .flush({ items: launches, page: 0, size: 20, total: launches.length });
    await fixture.whenStable();
  }

  function hint(): HTMLElement {
    return element.querySelector('app-stage-hint') as HTMLElement;
  }

  it('shows nothing of the side until its reads answer', () => {
    expect(element.querySelector('app-side-card')).toBeNull();
    http.expectOne('/api/sources').flush([]);
    http.expectOne('/api/settings').flush(SETTINGS);
    http.expectOne((request) => request.url === '/api/runs');
  });

  it('folds the schedule to its next run, with the link to change it', async () => {
    await load(SETTINGS);

    expect(hint().querySelector('h2')?.textContent).toMatch(/Next run (today|tomorrow) 06:00/);
    expect(hint().textContent).toContain('Runs every day at 06:00.');
    expect(hint().querySelector('a')?.getAttribute('href')).toBe('/settings/schedule');
  });

  it('says an off schedule in the title of its hint, with only the link inside', async () => {
    await load({ ...SETTINGS, schedule: { ...SETTINGS.schedule, enabled: false } });

    expect(hint().querySelector('h2')?.textContent?.trim()).toBe('Schedule off');
    expect([...hint().querySelectorAll('p')].map((p) => p.textContent?.trim())).toEqual([
      'Change schedule',
    ]);
  });

  it.each([true, false])(
    'on a server without the schedule promises no run and says why, the schedule on: %s',
    async (enabled) => {
      await load({
        ...SETTINGS,
        schedule: { ...SETTINGS.schedule, enabled },
        scheduleRuns: false,
      });

      expect(hint().querySelector('h2')?.textContent?.trim()).toBe('Schedule off on the server');
      expect([...hint().querySelectorAll('p')].map((p) => p.textContent?.trim())).toEqual([
        'This server was started without the schedule (JOBS_SCHEDULE_ENABLED): ' +
          'no setting starts a collection.',
        'Change schedule',
      ]);
    },
  );

  it('shows the requests of each enabled source today, a blocked one with when it may run again', async () => {
    const blocked = run({
      id: 'r2',
      source: 'linkedin',
      marks: ['blocked'],
      refusal: { request: 5, secondsFromStart: 40, headers: [], searchPage: 2, status: 429 },
    });
    await load(SETTINGS, [launch({ runs: [run(), blocked] })]);

    const rows = [...element.querySelectorAll('.today li')];
    expect(
      rows.map((row) => [
        row.querySelector('.name')?.textContent,
        row.querySelector('.use')?.textContent?.trim(),
        row.querySelector('.src-note')?.textContent ?? null,
      ]),
    ).toEqual([
      ['jobs.ch', '212 / 400', null],
      [
        'LinkedIn',
        '38 / 400',
        expect.stringMatching(/^blocked on page 2 · retry (after \d\d:\d\d|.+, \d\d:\d\d)$/),
      ],
    ]);
    expect(rows[0].querySelector('.use')?.getAttribute('aria-description')).toBe(
      '212 of 400 requests today; the count starts again at midnight',
    );
  });

  it('says the requests of a source include held ones only while its run goes', async () => {
    const going = run({ id: 'r2', source: 'linkedin', status: 'running', finishedAt: null });
    await load(SETTINGS, [launch({ status: 'running', finishedAt: null, runs: [run(), going] })]);

    expect(
      [...element.querySelectorAll('.today .use')].map((use) =>
        use.getAttribute('aria-description'),
      ),
    ).toEqual([
      '212 of 400 requests today; the count starts again at midnight',
      '38 of 400 requests today, including a few held for the running collection; ' +
        'the count starts again at midnight',
    ]);
  });

  it('switches between runs and raw vacancies', async () => {
    await load(SETTINGS);
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate');

    (element.querySelectorAll('app-screen-nav button')[1] as HTMLButtonElement).click();

    expect(navigate).toHaveBeenCalledWith(['/collect', 'raw']);
  });
});

describe('CollectPage and its view after a failed read', () => {
  const DOWN = { status: 503, statusText: 'Down' };

  it('says it once in the view, and Retry reads the sources of both', async () => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClientTesting(),
        provideRouter([
          {
            path: 'collect',
            component: CollectPage,
            children: [{ path: 'raw', component: RawPage }],
          },
        ]),
      ],
    });
    const http = TestBed.inject(HttpTestingController);
    const harness = await RouterTestingHarness.create();
    void harness.navigateByUrl('/collect/raw');
    let down = true;
    const settle = async () => {
      let sources = 0;
      for (let round = 0; round < 8; round++) {
        TestBed.tick();
        await new Promise((resolve) => setTimeout(resolve));
        for (const request of http.match((r) => r.method === 'GET')) {
          const url = request.request.url;
          if (url === '/api/sources') sources++;
          if (url === '/api/sources' && down) request.flush(null, DOWN);
          else if (url === '/api/sources') request.flush([source('jobsch')]);
          else if (url === '/api/settings') request.flush(SETTINGS);
          else if (url === '/api/pipeline') request.flush(null, DOWN);
          else request.flush({ items: [], places: [], page: 0, size: 20, total: 0 });
        }
      }
      harness.detectChanges();
      return sources;
    };
    await settle();
    const element = harness.fixture.nativeElement as HTMLElement;
    expect(element.querySelectorAll('app-load-problem')).toHaveLength(1);
    expect(element.querySelector('.today')).toBeNull();

    down = false;
    element.querySelector<HTMLButtonElement>('app-load-problem button')!.click();

    expect(await settle()).toBe(2);
    expect(element.querySelector('app-load-problem')).toBeNull();
    expect(element.querySelectorAll('.today li')).toHaveLength(1);
  });
});

describe('CollectPage once a run of its view ends', () => {
  const GOING = run({ status: 'running', finishedAt: null });
  const ENDED = run({ counters: { ...run().counters, requests: 36 } });
  const DOWN = { status: 503, statusText: 'Down' };

  let element: HTMLElement;
  let harness: RouterTestingHarness;
  let ended: boolean;
  let sourcesDown: boolean;

  beforeEach(async () => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClientTesting(),
        provideRouter([
          {
            path: 'collect',
            component: CollectPage,
            children: [
              { path: 'runs', component: RunsPage },
              { path: 'raw', component: RawPage },
            ],
          },
        ]),
      ],
    });
    ended = false;
    sourcesDown = false;
    harness = await RouterTestingHarness.create();
    element = harness.fixture.nativeElement as HTMLElement;
    await open('/collect/runs');
  });

  function answer(request: TestRequest): void {
    const url = request.request.url;
    if (url === '/api/sources' && sourcesDown) request.flush(null, DOWN);
    else if (url === '/api/sources') {
      request.flush([source('jobsch', { requestsToday: ended ? 36 : 40 })]);
    } else if (url === '/api/settings') request.flush(SETTINGS);
    else if (url === '/api/pipeline') request.flush(null, DOWN);
    else if (url === '/api/runs') {
      const items = ended
        ? [launch({ runs: [ENDED] })]
        : [launch({ status: 'running', finishedAt: null, runs: [GOING] })];
      request.flush({ items, page: 0, size: 20, total: 1 });
    } else request.flush({ items: [], places: [], page: 0, size: 20, total: 0 });
  }

  async function settle(): Promise<void> {
    for (let round = 0; round < 8; round++) {
      TestBed.tick();
      await new Promise((resolve) => setTimeout(resolve));
      TestBed.inject(HttpTestingController)
        .match((request) => request.method === 'GET')
        .filter((request) => !request.cancelled)
        .forEach(answer);
    }
    harness.detectChanges();
  }

  async function open(url: string): Promise<void> {
    void harness.navigateByUrl(url);
    await settle();
  }

  /** The list is read again as after a start, well before the next poll. */
  async function endRun(): Promise<void> {
    ended = true;
    TestBed.inject(PipelineStore).collected();
    await settle();
  }

  const card = () => element.querySelector('.today .use')?.textContent?.trim();
  const table = () =>
    element.querySelector('app-data-table tbody tr td:last-child')?.textContent?.trim();

  it('shows in the card the requests the run table shows', async () => {
    expect(card()).toBe('40 / 400');

    await endRun();

    expect([card(), table()]).toEqual(['36 / 400', '36']);
  });

  it('reads the card again when the run ended while another view was open', async () => {
    await open('/collect/raw');
    ended = true;

    await open('/collect/runs');

    expect(card()).toBe('36 / 400');
  });

  it('keeps the card while a read of it fails and while Retry is on its way', async () => {
    sourcesDown = true;
    await endRun();
    expect(card()).toBe('40 / 400');

    sourcesDown = false;
    element.querySelector<HTMLButtonElement>('app-load-problem button')!.click();
    harness.detectChanges();
    expect(card()).toBe('40 / 400');

    await settle();
    expect(card()).toBe('36 / 400');
  });
});
