import {
  AiTask,
  ModelOption,
  ModelOptions,
  ModelPlan,
  ModelUsage,
  ProviderOption,
  TaskChoice,
  TaskOption,
} from '../../api/model';
import { TASKS } from './plan-draft';

/** Test data of Settings → AI: invented prices, the models of one provider and the plan stored for them. */
function model(id: string, name: string, usd: number, more: Partial<ModelOption> = {}) {
  const costs = (
    ['hard_rules', 'company_briefs', 'rating', 'translation', 'cv_review', 'cv_fit'] as const
  ).map((task) => ({ task, usd: task === 'company_briefs' ? usd * 10 : usd }));
  const known = { id, name, efforts: ['low', 'medium', 'high'], defaultEffort: 'medium' } as const;
  return { ...known, webSearch: null, pricing: 'known', costs, ...more } satisfies ModelOption;
}

export const HAIKU = model('claude-haiku-5-5', 'Claude Haiku 5.5', 0.1);
export const SONNET = model('claude-sonnet-5-5', 'Claude Sonnet 5.5', 0.5);
export const OPUS = model('claude-opus-5-5', 'Claude Opus 5.5', 1);
/** Listed by the provider, unknown to the price table of the server. */
export const UNPRICED = model('claude-sonnet-5-7', 'Claude Sonnet 5.7', 0, {
  pricing: 'unknown',
  costs: [],
});

export const ANTHROPIC: ProviderOption = {
  provider: 'anthropic',
  name: 'Anthropic',
  state: 'accepted',
  hint: 'Xq7d',
  savedAt: '2026-09-29T08:00:00Z',
  checkedAt: '2026-09-29T08:00:00Z',
  checkOutcome: 'accepted',
  modelsAsOf: '2026-09-29T08:00:00Z',
  webSearch: true,
  models: [HAIKU, SONNET, OPUS],
  modelNames: { 'claude-sonnet-5': 'Claude Sonnet 5' },
};
export const NO_PROVIDER_KEY: ProviderOption = {
  ...ANTHROPIC,
  state: 'missing',
  hint: null,
  savedAt: null,
  checkedAt: null,
  checkOutcome: null,
  modelsAsOf: null,
};

function task(name: AiTask, more: Partial<TaskOption>): TaskOption {
  return {
    task: name,
    stage: 'evaluate',
    mayBeOff: true,
    needsWebSearch: false,
    sends: ['vacancy_texts'],
    costPer: 'typical_run',
    stopsAtUsd: null,
    ...more,
  };
}

const TASK_OPTIONS: readonly TaskOption[] = [
  task('card_check', {
    stage: 'collect',
    sends: ['cards', 'hard_rules'],
    costPer: 'source_run',
    stopsAtUsd: 0.05,
  }),
  task('hard_rules', { mayBeOff: false, sends: ['vacancy_texts', 'criteria'] }),
  task('rejection_check', { sends: ['rejected_vacancies', 'hard_rules'], costPer: null }),
  task('company_briefs', { needsWebSearch: true, sends: ['companies'] }),
  task('rating', { mayBeOff: false, sends: ['vacancy_texts', 'criteria', 'briefs'] }),
  task('translation', {}),
  task('cv_review', { stage: 'prepare', sends: ['cv_text'], costPer: 'call' }),
  task('cv_fit', { stage: 'prepare', sends: ['vacancy_texts', 'cv_text'], costPer: 'call' }),
];

function preset(tier: ModelOptions['presets'][number]['tier'], given: ModelOption) {
  return { tier, tasks: TASKS.map((name) => ({ task: name, model: given.id, insteadOf: null })) };
}

export const OPTIONS: ModelOptions = {
  agent: { lastCallAt: '2026-09-30T08:00:00Z' },
  estimate: { vacancies: 100, followsEffort: false },
  presets: [preset('economy', HAIKU), preset('balanced', SONNET), preset('quality', OPUS)],
  pricesAsOf: '2026-09-01',
  providers: [ANTHROPIC],
  tasks: TASK_OPTIONS,
};

export function taskOption(name: AiTask): TaskOption {
  return TASK_OPTIONS.find((each) => each.task === name)!;
}

export function withProvider(change: Partial<ProviderOption>): ModelOptions {
  return { ...OPTIONS, providers: [{ ...ANTHROPIC, ...change }] };
}

const NONE = { tier: null, provider: null, model: null, effort: null } as const;

export const presetChoice = (name: AiTask, tier: TaskChoice['tier']): TaskChoice => ({
  ...NONE,
  task: name,
  choice: 'preset',
  tier,
});
export const offChoice = (name: AiTask): TaskChoice => ({ ...NONE, task: name, choice: 'off' });
export const fixedTask = (
  name: AiTask,
  id: string,
  effort: TaskChoice['effort'] = 'medium',
  provider: TaskChoice['provider'] = 'anthropic',
): TaskChoice => ({
  task: name,
  choice: 'fixed',
  tier: null,
  provider,
  model: id,
  effort,
});

export const BALANCED: ModelPlan = {
  evaluate: 'api',
  prepare: 'api',
  limits: { vacanciesPerStage: 100, costUsd: 5 },
  tasks: TASKS.map((name) => presetChoice(name, 'balanced')),
  version: 3,
};
/** Nothing stored and no key: the tasks that may be off are, the others have no choice. */
export const EMPTY: ModelPlan = {
  ...BALANCED,
  limits: { vacanciesPerStage: 100, costUsd: 0 },
  tasks: TASK_OPTIONS.map((each) =>
    each.mayBeOff ? offChoice(each.task) : { ...NONE, task: each.task, choice: 'unset' },
  ),
  version: null,
};

/** The plan with these tasks chosen otherwise. */
export function withTasks(plan: ModelPlan, ...changed: readonly TaskChoice[]): ModelPlan {
  return {
    ...plan,
    tasks: plan.tasks.map((was) => changed.find((each) => each.task === was.task) ?? was),
  };
}

export const USAGE: ModelUsage = { days: 30, runs: 7, costUsd: 4.12, unpricedRuns: 0 };

/** The text of an element, its nodes joined by one space. */
export function textOf(node: Element | null): string {
  if (!node) return '';
  const walker = document.createTreeWalker(node, NodeFilter.SHOW_TEXT);
  const parts: string[] = [];
  for (let current = walker.nextNode(); current; current = walker.nextNode()) {
    parts.push(current.textContent ?? '');
  }
  return parts.join(' ').replace(/\s+/g, ' ').trim();
}
