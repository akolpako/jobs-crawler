import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { flushProblem } from '../api/problem-testing';
import { Stats } from '../api/stats';
import { launch, run, source } from '../collect/test-data';
import { attention, PIPELINE } from '../pipeline/test-data';
import { DigestPage, isoDay } from './digest-page';

function stats(overrides: Partial<Stats> = {}): Stats {
  return {
    from: '2026-11-10',
    to: '2026-11-16',
    found: 86,
    merged: 0,
    fetched: 31,
    passedFilters: 21,
    filteredOut: 10,
    shortlisted: 4,
    rejected: 9,
    applied: 1,
    appliedTotal: 11,
    funnel: {
      found: 86,
      passedTitle: 40,
      fetched: 31,
      passedFilters: 21,
      shortlisted: 4,
      applied: 1,
    },
    rejectReasons: [{ key: 'minus_2', label: 'Consulting', count: 4 }],
    ...overrides,
  };
}

async function settled(): Promise<void> {
  await Promise.resolve();
  TestBed.tick();
}

describe('isoDay', () => {
  it('gives the day in the zone of the pipeline', () => {
    expect(isoDay(new Date('2026-11-15T12:00:00Z'), 'Pacific/Auckland')).toBe('2026-11-16');
  });

  it('goes back whole days', () => {
    expect(isoDay(new Date('2026-11-15T12:00:00Z'), 'Europe/Zurich', 6)).toBe('2026-11-09');
  });
});

describe('DigestPage without settings', () => {
  const HALF_PAST_MIDNIGHT_16_NOV_ZURICH = new Date('2026-11-15T23:30:00Z');

  beforeEach(() => {
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(HALF_PAST_MIDNIGHT_16_NOV_ZURICH);
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it('reads the stats by the days of UTC, as the server', async () => {
    TestBed.configureTestingModule({ providers: [provideHttpClientTesting(), provideRouter([])] });
    const http = TestBed.inject(HttpTestingController);
    TestBed.createComponent(DigestPage);
    TestBed.tick();

    flushProblem(http.expectOne('/api/settings'), 409, 'Settings are not configured yet');
    await settled();

    expect(http.match('/api/stats?from=2026-11-09&to=2026-11-15')).toHaveLength(1);
  });
});

describe('DigestPage', () => {
  let fixture: ComponentFixture<DigestPage>;
  let http: HttpTestingController;
  let element: HTMLElement;

  beforeEach(async () => {
    TestBed.configureTestingModule({ providers: [provideHttpClientTesting(), provideRouter([])] });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(DigestPage);
    element = fixture.nativeElement;
    TestBed.tick();
    http.expectOne('/api/settings').flush({
      titleRules: { pass: [], fail: [], overrides: [] },
      companySuffixes: [],
      reevaluateDays: 30,
      schedule: { enabled: false, cron: '0 0 6 * * *', zone: 'Pacific/Auckland' },
      version: 1,
    });
    await settled();
    const now = new Date();
    http
      .expectOne(
        `/api/stats?from=${isoDay(now, 'Pacific/Auckland', 6)}&to=${isoDay(now, 'Pacific/Auckland')}`,
      )
      .flush(stats());
    http
      .expectOne(
        `/api/stats?from=${isoDay(now, 'Pacific/Auckland', 29)}&to=${isoDay(now, 'Pacific/Auckland')}`,
      )
      .flush(
        stats({
          rejectReasons: [
            { key: 'minus_2', label: 'Consulting', count: 6 },
            { key: 'minus_1', label: 'Salary below the minimum', count: 1 },
          ],
        }),
      );
    http.expectOne('/api/sources').flush([
      source('jobsch', {
        badge: { name: 'jobs.ch', letter: 'J', color: '#e30613' },
        requestsToday: 212,
      }),
      source('linkedin', { enabled: false }),
      source('swissdevjobs', {
        nextRunAt: '2099-01-01T08:00:00Z',
        nextRunReason: 'blocked',
        blockedInARow: 3,
      }),
    ]);
    http.expectOne('/api/runs?stage=collect&page=0').flush({
      items: [launch({ runs: [run({ counters: { ...run().counters, found: 251, new: 9 } })] })],
      page: 0,
      size: 50,
      total: 1,
    });
    http.expectOne('/api/pipeline').flush({
      ...PIPELINE,
      attention: [attention({ kind: 'agent_queue', waiting: 9 })],
    });
    await fixture.whenStable();
  });

  afterEach(() => {
    http.match('/api/pipeline');
    http.verify();
  });

  it('shows the pipeline large with the play button', () => {
    expect(element.querySelectorAll('app-pipeline li.stage.large')).toHaveLength(5);
    expect(element.querySelector('app-pipeline button')).not.toBeNull();
  });

  it('gives the Prepare tile one number to apply and no mark of the agent', () => {
    const prepare = element.querySelector('app-pipeline li[data-stage="prepare"]');

    expect(prepare?.querySelector('.tile')?.getAttribute('aria-description')).toBe(
      'Prepare: 4 to apply; 1 closed by the employer',
    );
    expect(prepare?.querySelector('.ai')).toBeNull();
  });

  it('says how many vacancies are open in the line under the title, with no block of the week', () => {
    expect(element.querySelector('.screen-head p')?.textContent).toMatch(
      /^\w+ \d+ \w+ · 251 open vacancies\. /,
    );
    expect(element.querySelector('app-metrics')).toBeNull();
  });

  it('shows what needs attention, the funnel and the reasons with their labels', () => {
    expect(element.querySelector('app-attention li')?.textContent).toContain(
      '9 vacancies wait for the agent.',
    );
    const funnel = element.querySelectorAll('app-bar-list')[0];
    expect(funnel.querySelector('.lab')?.textContent).toBe('Found');
    const reasons = [...element.querySelectorAll('app-bar-list')[1].querySelectorAll('.lab')].map(
      (label) => label.textContent,
    );
    expect(reasons).toEqual(['Consulting', 'Salary below the minimum']);
  });

  it('shows the enabled sources with their last run and requests today', () => {
    const cells = [...element.querySelectorAll('app-data-table tbody td')].map((td) =>
      (td.querySelector('b') ?? td).textContent?.replace(/\s+/g, ' ').trim(),
    );
    expect(cells.slice(0, 4)).toEqual(['jobs.ch', 'ok', '251', '9']);
    expect(cells[4]).toContain('212');
    expect(cells[5]).toBe('any time');
    expect(cells[11]).toContain(', blocked 3× in a row');
    expect(element.querySelectorAll('app-data-table tbody tr')).toHaveLength(2);
  });

  it('says that no collection is scheduled', () => {
    expect(element.querySelector('.screen-head p')?.textContent).toContain(
      'No collection is scheduled.',
    );
  });
});
