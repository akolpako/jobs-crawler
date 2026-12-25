import { ModelCall, ModelCalls } from '../api/model-calls';
import { Run } from '../api/run';
import { run } from '../collect/test-data';
import { BuiltInRun } from './built-in-run';

type RunTask = BuiltInRun['tasks'][number];

export const HAIKU = 'claude-haiku-5-5';
export const SONNET = 'claude-sonnet-5-5';

function runTask(task: RunTask['task'], model: string): RunTask {
  return {
    task,
    provider: 'anthropic',
    model,
    effort: model === SONNET ? 'high' : 'medium',
    fallback: false,
    insteadOf: null,
    problem: null,
  };
}

/** What a built-in run of the tier Balanced did: 12 through the filter, 7 through the rating, two models used. */
export function builtIn(overrides: Partial<BuiltInRun> = {}): BuiltInRun {
  return {
    failed: null,
    provider: 'anthropic',
    mode: 'auto',
    tier: 'balanced',
    small: HAIKU,
    large: SONNET,
    smallFallback: false,
    largeFallback: false,
    smallInsteadOf: null,
    largeInsteadOf: null,
    tasks: [
      runTask('hard_rules', HAIKU),
      runTask('rejection_check', HAIKU),
      runTask('rating', SONNET),
      runTask('company_briefs', SONNET),
      runTask('translation', HAIKU),
    ],
    limits: { vacanciesPerStage: 100, costUsd: 2 },
    passed: 7,
    filtered: 5,
    places: 2,
    rated: 6,
    ratingRejected: 1,
    briefs: 2,
    briefsSkipped: 0,
    translated: 6,
    translationsSkipped: 0,
    evaluated: 12,
    refused: [],
    usage: [
      {
        provider: 'anthropic',
        model: HAIKU,
        inputTokens: 61840,
        outputTokens: 4120,
        cacheWriteTokens: 9800,
        cacheReadTokens: 41200,
        webSearches: 0,
        costUsd: 0.0136,
      },
      {
        provider: 'anthropic',
        model: SONNET,
        inputTokens: 88400,
        outputTokens: 9310,
        cacheWriteTokens: 12400,
        cacheReadTokens: 152000,
        webSearches: 3,
        costUsd: 0.3606,
      },
    ],
    costUsd: 0.3742,
    stopRequested: false,
    stopReason: 'done',
    ...overrides,
  };
}

/** A finished built-in run (stage `evaluate`) that started at 09:12 and took 6 minutes. */
export function builtInRunOf(
  overrides: Partial<Run> = {},
  builtInOverrides: Partial<BuiltInRun> = {},
): Run {
  return run({
    id: 'e1',
    stage: 'evaluate',
    source: null,
    launchId: null,
    trigger: 'manual',
    startedAt: new Date(2026, 10, 16, 9, 12).toISOString(),
    finishedAt: new Date(2026, 10, 16, 9, 18).toISOString(),
    builtIn: builtIn(builtInOverrides),
    ...overrides,
  });
}

/** The journal of a run recorded before the server kept one. */
export const NO_JOURNAL: ModelCalls = { calls: [], retries: [] };

/** A first call of the filter about two vacancies that took both, its answer kept. */
export function modelCallOf(overrides: Partial<ModelCall> = {}): ModelCall {
  return {
    id: 'call-1',
    stage: 'filter',
    batchId: 'batch-1',
    attempt: 1,
    cause: 'first',
    at: '2026-11-16T08:13:00Z',
    durationMs: 4200,
    provider: 'anthropic',
    model: HAIKU,
    tokens: { input: 5200, output: 640, cacheWrite: 0, cacheRead: 0 },
    costUsd: 0.0084,
    stopReason: 'end_turn',
    failure: null,
    asked: ['vacancy-1', 'vacancy-2'],
    returned: 2,
    accepted: ['vacancy-1', 'vacancy-2'],
    errors: [],
    missing: [],
    foreign: [],
    places: { asked: 0, answered: 0, wrong: [] },
    correction: null,
    answerUntil: '2026-12-16T08:13:00Z',
    ...overrides,
  };
}
