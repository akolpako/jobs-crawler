import { Attention, Pipeline } from '../api/pipeline';

/** A need for attention; `kind` and the fields given are set, the others are `null`. */
export function attention(overrides: Partial<Attention>): Attention {
  return {
    kind: 'source_blocked',
    source: null,
    name: null,
    runId: null,
    stage: null,
    error: null,
    vacancyId: null,
    company: null,
    role: null,
    waiting: null,
    at: null,
    blockedInARow: null,
    coolingUntil: null,
    unrecognisedPlaces: null,
    duplicatePlaces: null,
    reason: null,
    ...overrides,
  };
}

/** A pipeline with something at every stage. */
export const PIPELINE: Pipeline = {
  collect: {
    key: 'collect',
    running: true,
    problem: true,
    waitingForUser: 0,
    waitingForAgent: null,
    sources: [{ source: 'jobsch', badge: { name: 'jobs.ch', letter: 'J', color: '#e30613' } }],
    waitingForText: 14,
    lastRunAt: '2026-11-16T05:00:00Z',
    titleRejected: 187,
    companyBlocked: 2,
    merged: 0,
  },
  evaluate: {
    key: 'evaluate',
    running: false,
    problem: false,
    waitingForUser: 0,
    waitingForAgent: 9,
    waitingForFilter: 6,
    waitingForRating: 3,
    leased: 0,
    lastSubmittedAt: null,
    filtered: 31,
    filteredByCriterion: { language: 20, level: 13 },
    rated: 42,
    ratedByGroup: { green: 6, yellow: 18, red: 15, watch: 3 },
    builtIn: {
      state: 'idle',
      runId: null,
      startedAt: null,
      taken: 0,
      costUsd: null,
      costLimitUsd: null,
      skipped: 0,
      canStart: false,
      blockedBy: 'key_missing',
      unpricedModel: null,
      lastEnded: null,
    },
  },
  review: {
    key: 'review',
    running: false,
    problem: false,
    waitingForUser: 6,
    waitingForAgent: null,
    byGroup: { A: 2, B: 3, C: 1 },
    watched: 5,
    rejected: 9,
    duplicates: 0,
    closed: 0,
  },
  prepare: {
    key: 'prepare',
    running: false,
    problem: false,
    waitingForUser: 4,
    waitingForAgent: null,
    closed: 1,
  },
  applied: {
    key: 'applied',
    running: false,
    problem: false,
    waitingForUser: 0,
    waitingForAgent: null,
    total: 4,
    thisMonth: 1,
  },
  attention: [
    attention({ kind: 'source_blocked', source: 'linkedin', name: 'LinkedIn' }),
    attention({ kind: 'run_failed', stage: 'collect', source: 'swissdevjobs' }),
    attention({ kind: 'source_empty', source: 'jobsch', name: 'jobs.ch' }),
    attention({ kind: 'agent_queue', waiting: 9 }),
  ],
  openVacancies: 251,
};

/** `PIPELINE` with the built-in evaluation of Evaluate changed and these needs for attention added. */
export function withBuiltIn(
  builtIn: Partial<Pipeline['evaluate']['builtIn']>,
  extra: readonly Attention[] = [],
): Pipeline {
  const running = builtIn.state !== undefined && builtIn.state !== 'idle';
  return {
    ...PIPELINE,
    evaluate: {
      ...PIPELINE.evaluate,
      running: running || PIPELINE.evaluate.running,
      problem: extra.some((item) => item.kind === 'evaluation_failed'),
      builtIn: { ...PIPELINE.evaluate.builtIn, ...builtIn },
    },
    attention: [...PIPELINE.attention, ...extra],
  };
}
