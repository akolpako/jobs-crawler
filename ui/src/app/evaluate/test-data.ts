import { Run } from '../api/run';
import { run } from '../collect/test-data';
import { BuiltInRun } from './built-in-run';

export const HAIKU = 'claude-haiku-5-5';
export const SONNET = 'claude-sonnet-5-5';

/** What a built-in run of the tier Balanced did: 12 through the filter, 7 through the rating, two models used. */
export function builtIn(overrides: Partial<BuiltInRun> = {}): BuiltInRun {
  return {
    provider: 'anthropic',
    mode: 'auto',
    tier: 'balanced',
    small: HAIKU,
    large: SONNET,
    smallFallback: false,
    largeFallback: false,
    smallInsteadOf: null,
    largeInsteadOf: null,
    limits: { vacanciesPerStage: 100, costUsd: 2 },
    passed: 7,
    filtered: 5,
    places: 2,
    rated: 6,
    ratingRejected: 1,
    briefs: 2,
    briefsSkipped: 0,
    translated: 6,
    evaluated: 12,
    refused: [],
    usage: [
      {
        model: HAIKU,
        inputTokens: 61840,
        outputTokens: 4120,
        cacheWriteTokens: 9800,
        cacheReadTokens: 41200,
        webSearches: 0,
        costUsd: 0.0136,
      },
      {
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
