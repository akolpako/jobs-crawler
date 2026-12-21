import {
  ChoosableModel,
  ModelChoices,
  ModelKey,
  ModelSettings,
  ModelUsage,
  TierChoice,
} from '../../api/model';

/** Test data of Settings → AI: the models of an invented table, its tiers and the answers of the three reads. */
export const HAIKU = 'claude-haiku-5-5';
export const SONNET = 'claude-sonnet-5-5';
export const SONNET_OLD = 'claude-sonnet-5';
export const OPUS = 'claude-opus-5-5';
export const NEW_SONNET = 'claude-sonnet-5-7';

function model(id: string, name: string, cost: ChoosableModel['cost']): ChoosableModel {
  return {
    id,
    name,
    line: null,
    lifecycle: null,
    available: null,
    priced: cost !== null,
    known: cost !== null,
    webSearch: null,
    cost,
  };
}

export const MODELS: readonly ChoosableModel[] = [
  model(HAIKU, 'Claude Haiku 5.5', {
    filter: 0.02,
    translation: 0.04,
    rating: 0.01,
    briefs: 0.64,
    laterBriefs: 0.32,
  }),
  model(SONNET, 'Claude Sonnet 5.5', {
    filter: 0.4,
    translation: 0.76,
    rating: 0.24,
    briefs: 1.4,
    laterBriefs: 0.7,
  }),
  model(SONNET_OLD, 'Claude Sonnet 5', {
    filter: 0.5,
    translation: 0.9,
    rating: 0.3,
    briefs: 1.6,
    laterBriefs: 0.8,
  }),
  model(OPUS, 'Claude Opus 5.5', {
    filter: 0.8,
    translation: 1.52,
    rating: 0.48,
    briefs: 2.2,
    laterBriefs: 1.1,
  }),
];

export function tier(
  name: TierChoice['tier'],
  small: string | null,
  large: string | null,
  preferred: { small?: string; large?: string } = {},
): TierChoice {
  return {
    tier: name,
    small,
    large,
    smallFallback: !!small && !!preferred.small && preferred.small !== small,
    largeFallback: !!large && !!preferred.large && preferred.large !== large,
    smallPreferred: small ? (preferred.small ?? small) : null,
    largePreferred: large ? (preferred.large ?? large) : null,
  };
}

export const TIERS: readonly TierChoice[] = [
  tier('economy', HAIKU, HAIKU),
  tier('balanced', HAIKU, SONNET),
  tier('quality', SONNET, OPUS),
];

/** Before a check: the first models of the tiers, availability unknown. */
export const EXPECTED: ModelChoices = {
  provider: 'anthropic',
  auto: true,
  checkedAt: null,
  pricesAsOf: '2026-12-05',
  profile: { vacancies: 100, rated: 40, briefs: 20, laterBriefs: 10, translated: 40 },
  tiers: TIERS,
  models: MODELS,
};

/** After a check that gave the key the listed models. */
export function checked(
  available: readonly string[],
  tiers = TIERS,
  extra: ChoosableModel[] = [],
): ModelChoices {
  return {
    ...EXPECTED,
    checkedAt: '2026-12-05T13:20:00Z',
    tiers,
    models: [...MODELS, ...extra].map((one) => ({ ...one, available: available.includes(one.id) })),
  };
}

export const UNKNOWN_SONNET: ChoosableModel = {
  ...model(NEW_SONNET, 'Claude Sonnet 5.7', null),
  available: true,
};

export const USAGE: ModelUsage = { days: 30, runs: 7, costUsd: 4.12, unpricedRuns: 0 };

export const SETTINGS: ModelSettings = {
  provider: 'anthropic',
  mode: 'auto',
  tier: 'balanced',
  smallModel: null,
  largeModel: null,
  briefs: true,
  translate: true,
  cvAdvice: true,
  limits: { vacanciesPerStage: 100, costUsd: 2 },
  version: 4,
};

export const NO_KEY: ModelKey = {
  provider: 'anthropic',
  set: false,
  hint: null,
  savedAt: null,
  checkedAt: null,
  checkOutcome: null,
};

export const KEY: ModelKey = {
  ...NO_KEY,
  set: true,
  hint: 'Xq7d',
  savedAt: '2026-12-05T13:00:00Z',
};

export const ACCEPTED_KEY: ModelKey = {
  ...KEY,
  checkedAt: '2026-12-05T13:20:00Z',
  checkOutcome: 'accepted',
};
