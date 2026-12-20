import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { Settings } from '../api/settings';
import { CollectPage } from './collect-page';
import { RawPage } from './raw-page';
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
