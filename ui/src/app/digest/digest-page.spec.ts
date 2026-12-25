import {
  HttpTestingController,
  provideHttpClientTesting,
  TestRequest,
} from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { flushProblem } from '../api/problem-testing';
import { Stats } from '../api/stats';
import { launch, run, source } from '../collect/test-data';
import { attention, PIPELINE, withBuiltIn } from '../pipeline/test-data';
import { PipelineStore } from '../pipeline/pipeline-store';
import { BALANCED, OPTIONS } from '../settings/ai/plan-testing';
import { Confirmation } from '../shared/confirm/confirmation';
import { DigestPage, isoDay } from './digest-page';
import { formatsIn } from '../i18n/i18n-testing';

function stats(overrides: Partial<Stats> = {}): Stats {
  return {
    from: '2026-11-10',
    to: '2026-11-16',
    found: 86,
    merged: 0,
    fetched: 31,
    passedFilters: 21,
    filteredOut: 10,
    cardFiltered: 0,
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

    expect(http.match('/api/stats?from=2026-10-17&to=2026-11-15')).toHaveLength(1);
  });
});

describe('DigestPage before the first collection', () => {
  const NOTHING_FOUND = PIPELINE.funnel.map((step) => ({
    ...step,
    count: 0,
    branches: step.branches.map((branch) => ({ ...branch, count: 0 })),
  }));
  let http: HttpTestingController;
  let element: HTMLElement;

  async function open(answerStats: (request: TestRequest) => void): Promise<void> {
    TestBed.configureTestingModule({ providers: [provideHttpClientTesting(), provideRouter([])] });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(DigestPage);
    element = fixture.nativeElement;
    TestBed.tick();
    flushProblem(http.expectOne('/api/settings'), 409, 'Settings are not configured yet');
    await settled();
    answerStats(http.expectOne((request) => request.url === '/api/stats'));
    http.expectOne('/api/sources').flush([]);
    http
      .expectOne('/api/runs?stage=collect&page=0')
      .flush({ items: [], page: 0, size: 50, total: 0 });
    http.expectOne('/api/pipeline').flush({
      ...PIPELINE,
      collect: { ...PIPELINE.collect, lastRunAt: null },
      attention: [],
      funnel: NOTHING_FOUND,
    });
    await fixture.whenStable();
  }

  afterEach(() => {
    http.match('/api/pipeline');
    http.verify();
  });

  it('says nothing needs you, no rejections and no source, and has no line under the title', async () => {
    await open((request) => request.flush(stats({ rejectReasons: [] })));

    expect(element.querySelector('.screen-head p')).toBeNull();
    expect(element.querySelector('app-attention')?.textContent?.trim()).toBe(
      'Nothing needs you now.',
    );
    expect(element.querySelector('.box .note')?.textContent?.trim()).toBe(
      'No rejections in the last 30 days.',
    );
    expect(element.querySelector('app-data-table')?.textContent).toContain('No source is enabled.');
    expect(element.querySelector('app-funnel')?.textContent?.trim()).toBe('Nothing found yet.');
  });

  it('says when the reasons of the month cannot be read, offers to read them again and still shows the rest', async () => {
    await open((request) => request.flush(null, { status: 503, statusText: 'Down' }));

    expect(element.querySelector('[role=alert] .text')?.textContent).toBe(
      'The server failed; its log says why.',
    );
    expect(element.querySelector('[role=alert] button')?.textContent?.trim()).toBe('Retry');
    expect(element.textContent).not.toContain('No rejections');
    expect(element.querySelector('app-pipeline')).not.toBeNull();
    expect(element.querySelector('app-attention')).not.toBeNull();
    expect(element.querySelector('app-funnel')).not.toBeNull();
  });

  it('reads the reasons of the month again on Retry', async () => {
    await open((request) => request.flush(null, { status: 503, statusText: 'Down' }));

    element.querySelector<HTMLButtonElement>('[role=alert] button')!.click();
    TestBed.tick();
    http.expectOne((request) => request.url === '/api/stats').flush(stats({ rejectReasons: [] }));
    await settled();

    expect(element.querySelector('[role=alert]')).toBeNull();
    expect(element.textContent).toContain('No rejections in the last 30 days.');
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
      items: [
        launch({
          runs: [
            run({ counters: { ...run().counters, found: 251, new: 9 } }),
            run({
              id: 'r2',
              source: 'swissdevjobs',
              marks: ['blocked'],
              refusal: { request: 2, secondsFromStart: 4, headers: [], searchPage: 2, status: 429 },
              counters: { ...run().counters, found: 20, new: 0 },
            }),
          ],
        }),
      ],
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

  it('says only when the last collection started in the line under the title', () => {
    expect(element.querySelector('.screen-head p')?.textContent).toBe(
      `Last collected ${formatsIn('en').moment(PIPELINE.collect.lastRunAt!, new Date())}`,
    );
  });

  it('shows what needs attention with a button named after the fix', () => {
    const row = element.querySelector('app-attention li');

    expect(row?.textContent).toContain('9 vacancies wait for evaluation.');
    expect(row?.querySelector('a.btn')?.textContent?.trim()).toBe('Evaluate');
  });

  it('draws the funnel of all time from the pipeline and lists the reasons of the month', () => {
    expect(element.querySelector('app-funnel svg')?.getAttribute('aria-label')).toBe(
      'Funnel, all time: Found 452, Fully loaded 166, Rated 15, Shortlisted 1, Applied 0',
    );
    const reasons = [...element.querySelectorAll('app-bar-list .lab')].map(
      (label) => label.textContent,
    );
    expect(reasons).toEqual(['Consulting', 'Salary below the minimum']);
  });

  it('shows a healthy source as its numbers alone and says only where one differs', () => {
    const rows = [...element.querySelectorAll('app-data-table tbody tr')].map((tr) =>
      [...tr.querySelectorAll('td')].map((td) => td.textContent?.replace(/\s+/g, ' ').trim()),
    );

    expect(rows).toEqual([
      ['Succeededjobs.ch', '251', '9', '212 / 400 requests today'],
      [
        expect.stringMatching(/^Blockedswissdevjobsblocked on page 2 · retry 1 Jan 2099/),
        '20',
        '',
        expect.stringContaining('requests today'),
      ],
    ]);
  });

  const usage = () => element.querySelector('app-data-table tbody tr td:last-child')?.textContent;

  async function readPipeline(collect: { running: boolean; lastRunAt: string }): Promise<void> {
    TestBed.inject(PipelineStore).reload();
    TestBed.tick();
    http
      .expectOne('/api/pipeline')
      .flush({ ...PIPELINE, collect: { ...PIPELINE.collect, ...collect } });
    await new Promise((resolve) => setTimeout(resolve));
    TestBed.tick();
  }

  function answerSources(status = 200): void {
    const sources = [source('jobsch', { requestsToday: 236 })];
    http.expectOne('/api/sources').flush(status === 200 ? sources : null, {
      status,
      statusText: status === 200 ? 'OK' : 'Down',
    });
    http
      .expectOne('/api/runs?stage=collect&page=0')
      .flush({ items: [launch()], page: 0, size: 20, total: 1 });
  }

  it.each([
    ['was seen running', [true, false], '2026-11-16T05:00:00Z'],
    ['began and ended between two reads', [false], '2026-11-16T06:00:00Z'],
  ])('reads the requests again once a collection that %s has ended', async (_, states, at) => {
    for (const running of states) {
      await readPipeline({ running, lastRunAt: at });
    }
    answerSources();
    await fixture.whenStable();

    expect(usage()).toContain('236 / 400');
  });

  it('keeps the numbers of the sources when reading them again fails', async () => {
    await readPipeline({ running: true, lastRunAt: PIPELINE.collect.lastRunAt! });
    await readPipeline({ running: false, lastRunAt: PIPELINE.collect.lastRunAt! });
    answerSources(503);
    await fixture.whenStable();

    expect(usage()).toContain('212 / 400');
    expect(element.querySelector('[role=alert]')).not.toBeNull();
  });

  it('stays drawn while Retry reads the failed starts again', async () => {
    const starts = '/api/runs?stage=collect&page=0';
    await readPipeline({ running: true, lastRunAt: PIPELINE.collect.lastRunAt! });
    await readPipeline({ running: false, lastRunAt: PIPELINE.collect.lastRunAt! });
    http.expectOne('/api/sources').flush([source('jobsch', { requestsToday: 236 })]);
    flushProblem(http.expectOne(starts), 503, 'Down');
    await fixture.whenStable();

    element.querySelector<HTMLButtonElement>('[role=alert] button')!.click();
    TestBed.tick();

    expect(element.querySelector('app-pipeline')).not.toBeNull();
    expect(usage()).toContain('236 / 400');
    http.expectOne(starts).flush({ items: [launch()], page: 0, size: 20, total: 1 });
  });

  it('sends one start for the fix button of a row and the Play of its stage', async () => {
    const stopped = withBuiltIn({ state: 'idle', canStart: true, blockedBy: null }, [
      attention({ kind: 'evaluation_failed', reason: 'rate_limited' }),
    ]);
    TestBed.inject(PipelineStore).reload();
    TestBed.tick();
    http.expectOne('/api/pipeline').flush(stopped);
    await fixture.whenStable();
    fixture.detectChanges();
    const fix = () => element.querySelector<HTMLButtonElement>('app-attention button')!;
    const play = () =>
      element.querySelector<HTMLButtonElement>('[data-stage=evaluate] button.run')!;
    const confirmation = TestBed.inject(Confirmation);

    fix().click();
    fix().click();
    play().click();
    http.expectOne('/api/model/plan').flush(BALANCED);
    http.expectOne('/api/model/options').flush(OPTIONS);
    await vi.waitFor(() => expect(confirmation.question()).not.toBeNull());
    fixture.detectChanges();

    expect([fix(), play()].map((button) => button.getAttribute('aria-busy'))).toEqual([
      'true',
      'true',
    ]);
    confirmation.answer(false);
  });
});
