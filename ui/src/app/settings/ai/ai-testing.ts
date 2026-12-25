import { ChoosableModel, ModelChoices, ModelKey, ModelSettings, TierChoice } from '../../api/model';

/** Test data of `/api/model/settings`, `/key` and `/choices`, which the other screens read; the page has `plan-testing`. */
const HAIKU = 'claude-haiku-5-5';
const SONNET = 'claude-sonnet-5-5';
const SONNET_OLD = 'claude-sonnet-5';
const OPUS = 'claude-opus-5-5';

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

const MODELS: readonly ChoosableModel[] = [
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

function tier(name: TierChoice['tier'], small: string, large: string): TierChoice {
  return {
    tier: name,
    small,
    large,
    smallFallback: false,
    largeFallback: false,
    smallPreferred: small,
    largePreferred: large,
  };
}

const TIERS: readonly TierChoice[] = [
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
