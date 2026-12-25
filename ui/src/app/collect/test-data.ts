import {
  CardCheck,
  Launch,
  Run,
  RunNextAttempt,
  RunPause,
  RunRequest,
  RunRequests,
} from '../api/run';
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
    stopRequested: false,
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
      rejected: null,
    },
    marks: [],
    errors: [],
    model: null,
    builtInRunId: null,
    builtIn: null,
    cvAdvice: null,
    cardCheck: null,
    pause: null,
    refusal: null,
    startedAt: at(6),
    finishedAt: at(6, 4),
    ...overrides,
  };
}

/** A card check that judged every card it had. */
export function cardCheck(overrides: Partial<CardCheck> = {}): CardCheck {
  return {
    provider: 'anthropic',
    model: 'claude-haiku-4-5',
    effort: null,
    usage: [
      {
        provider: 'anthropic',
        model: 'claude-haiku-4-5',
        inputTokens: 9000,
        outputTokens: 900,
        cacheReadTokens: 2000,
        cacheWriteTokens: 1400,
        webSearches: 0,
        costUsd: 0.0151,
      },
    ],
    judged: 30,
    rejected: 12,
    deferred: 3,
    unanswered: 1,
    outcome: 'done',
    costUsd: 0.0151,
    ...overrides,
  };
}

export function launch(overrides: Partial<Launch> = {}): Launch {
  return {
    launchId: 'l1',
    trigger: 'schedule',
    status: 'ok',
    stopRequested: false,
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
    textsWaiting: 0,
    cardCheck: false,
    limitsResetAt: null,
    version: 0,
    ...overrides,
  };
}

/** The answer that refused a run, with the HTTP status it had. */
export function refusal(status: number | null): Schemas['RunRefusalBody'] {
  return { request: 2, secondsFromStart: 14, headers: [], searchPage: 1, status };
}

/** One attempt on the second page of a search, answered with cards. */
export function request(overrides: Partial<RunRequest> = {}): RunRequest {
  return {
    n: 1,
    endpoint: 'search',
    target: 'page=2',
    search: { keywords: 'Java', location: 'Zurich', page: 2 },
    attempt: 1,
    sentAt: at(14),
    ms: 640,
    status: 200,
    outcome: 'ok',
    retryAfter: null,
    found: 10,
    fabric: null,
    pop: null,
    setCookieNames: [],
    ...overrides,
  };
}

/** The third attempt on that page, after the site's check. */
export function nextAttempt(overrides: Partial<RunNextAttempt> = {}): RunNextAttempt {
  return {
    reason: 'throttled',
    at: at(14, 3),
    secondsLeft: 96,
    pauseSeconds: 120,
    endpoint: 'search',
    target: 'page=2',
    search: { keywords: 'Java', location: 'Zurich', page: 2 },
    attempt: 3,
    ...overrides,
  };
}

/** The requests of a run that goes, unless overridden. */
export function runRequests(
  items: readonly RunRequest[],
  overrides: Partial<RunRequests> = {},
): RunRequests {
  return {
    status: 'running',
    finishedAt: null,
    next: null,
    requests: { items, page: 0, size: 100, total: items.length },
    ...overrides,
  };
}

/** The pause of a source that ran less than six hours ago, unless overridden. */
export function pause(overrides: Partial<RunPause> = {}): RunPause {
  return {
    reason: 'interval',
    allowedFrom: at(18),
    minIntervalMinutes: 360,
    blockedInARow: null,
    ...overrides,
  };
}

/** A run its paused source kept from sending anything, with the server's own English reason. */
export function pausedRun(overrides: Partial<Run> = {}): Run {
  return run({
    source: 'linkedin',
    status: 'failed',
    marks: ['skipped'],
    errors: ['The previous run of LinkedIn started less than 6 hours ago'],
    pause: pause(),
    ...overrides,
  });
}
