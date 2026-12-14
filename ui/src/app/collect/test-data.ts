import { Launch, Run } from '../api/run';
import { Schemas } from '../api/schemas';
import { SourceConfig } from '../api/source';

/** Local time of 16 Nov 2026 as an ISO instant, so times read the same in any zone. */
export function at(hour: number, minute = 0, day = 16): string {
  return new Date(2026, 10, day, hour, minute).toISOString();
}

export function run(overrides: Partial<Run> = {}): Run {
  return {
    id: 'r1',
    stage: 'collect',
    source: 'jobsch',
    dryRun: false,
    launchId: 'l1',
    trigger: 'schedule',
    status: 'ok',
    counters: {
      found: 251,
      new: 9,
      titleRejected: 6,
      saved: 3,
      fetched: 3,
      requests: 17,
      closed: 0,
      merged: 0,
      taken: 0,
      submitted: 0,
    },
    marks: [],
    errors: [],
    model: null,
    builtInRunId: null,
    builtIn: null,
    cvAdvice: null,
    refusal: null,
    requests: [],
    startedAt: at(6),
    finishedAt: at(6, 4),
    ...overrides,
  };
}

export function launch(overrides: Partial<Launch> = {}): Launch {
  return {
    launchId: 'l1',
    trigger: 'schedule',
    status: 'ok',
    dryRun: false,
    startedAt: at(6),
    finishedAt: at(6, 4),
    runs: [run()],
    ...overrides,
  };
}

export function source(id: string, overrides: Partial<SourceConfig> = {}): SourceConfig {
  return {
    id,
    enabled: true,
    keywords: [],
    locations: [],
    limits: {
      pagesPerQuery: 30,
      textsPerRun: 100,
      pauseMs: 1000,
      minIntervalMinutes: 60,
      requestsPerDay: 400,
    },
    adapter: true,
    countries: [],
    termsUrl: null,
    badge: null,
    requestsToday: 0,
    nextRunAt: null,
    nextRunReason: null,
    blockedInARow: null,
    blockedSearchPage: null,
    limitsResetAt: null,
    version: 0,
    ...overrides,
  };
}

/** A request of a run to its site with the outcome and the HTTP status it got. */
export function request(
  outcome: Schemas['RequestOutcome'],
  status: number | null,
): Schemas['RunRequestBody'] {
  return {
    n: 1,
    endpoint: 'search',
    target: 'https://jobs.example.com/search?page=1',
    attempt: 1,
    sentAt: at(6),
    ms: 120,
    status,
    outcome,
    fabric: null,
    pop: null,
    retryAfter: null,
    setCookieNames: [],
  };
}
