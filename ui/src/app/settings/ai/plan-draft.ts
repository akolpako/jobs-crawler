import {
  AiTask,
  Effort,
  ModelPlan,
  ModelTier,
  ProviderKind,
  StageWorker,
  TaskChoice,
} from '../../api/model';
import { mineOr } from '../rebase';

/** What the user chose for one task. A preset follows the list of the server, a fixed model stays as named. */
export type Choice =
  | { readonly kind: 'unset' }
  | { readonly kind: 'off' }
  | { readonly kind: 'preset'; readonly tier: ModelTier }
  | {
      readonly kind: 'fixed';
      readonly provider: ProviderKind;
      readonly model: string;
      readonly effort: Effort | null;
    };

export type Choices = Readonly<Record<AiTask, Choice>>;

/** Who does Evaluate and Prepare, and the choice for every task. */
export interface PlanDraft {
  readonly evaluate: StageWorker;
  readonly prepare: StageWorker;
  readonly choices: Choices;
}

/** The limits as typed: `cost` is `null` for none and `NaN` for a text that is no number. */
export interface LimitsDraft {
  readonly vacancies: number;
  readonly cost: number | null;
}

/** The tasks in the order of the page. */
export const TASKS: readonly AiTask[] = [
  'card_check',
  'hard_rules',
  'rejection_check',
  'company_briefs',
  'rating',
  'translation',
  'cv_review',
  'cv_fit',
];

const UNSET: Choice = { kind: 'unset' };

function eachTask(choice: (task: AiTask) => Choice): Choices {
  return Object.fromEntries(TASKS.map((task) => [task, choice(task)])) as Record<AiTask, Choice>;
}

function toChoice(stored: TaskChoice | undefined): Choice {
  if (stored?.choice === 'off') return { kind: 'off' };
  if (stored?.choice === 'preset' && stored.tier) return { kind: 'preset', tier: stored.tier };
  if (stored?.choice === 'fixed' && stored.provider && stored.model) {
    const { provider, model, effort } = stored;
    return { kind: 'fixed', provider, model, effort };
  }
  return UNSET;
}

export function toDraft(plan: ModelPlan): PlanDraft {
  const stored = new Map(plan.tasks.map((task) => [task.task, task]));
  return {
    evaluate: plan.evaluate,
    prepare: plan.prepare,
    choices: eachTask((task) => toChoice(stored.get(task))),
  };
}

export function toLimits(plan: ModelPlan): LimitsDraft {
  const { vacanciesPerStage, costUsd } = plan.limits;
  return { vacancies: vacanciesPerStage, cost: noLimit(costUsd) };
}

/** A money limit of 0 is stored for none. */
function noLimit(cost: number | null): number | null {
  return cost === 0 ? null : cost;
}

function toTaskChoice(task: AiTask, choice: Choice): TaskChoice {
  const nothing = { tier: null, provider: null, model: null, effort: null };
  if (choice.kind === 'preset') return { task, ...nothing, choice: 'preset', tier: choice.tier };
  if (choice.kind === 'fixed') {
    const { provider, model, effort } = choice;
    return { task, choice: 'fixed', tier: null, provider, model, effort };
  }
  return { task, ...nothing, choice: choice.kind };
}

export function toPlan(draft: PlanDraft, limits: LimitsDraft, version: number | null): ModelPlan {
  return {
    evaluate: draft.evaluate,
    prepare: draft.prepare,
    limits: { vacanciesPerStage: limits.vacancies, costUsd: limits.cost ?? 0 },
    tasks: TASKS.map((task) => toTaskChoice(task, draft.choices[task])),
    version,
  };
}

export function sameChoice(a: Choice, b: Choice): boolean {
  if (a.kind === 'preset' && b.kind === 'preset') return a.tier === b.tier;
  if (a.kind === 'fixed' && b.kind === 'fixed') {
    return a.provider === b.provider && a.model === b.model && a.effort === b.effort;
  }
  return a.kind === b.kind;
}

/** The changes Save would store: each stage switched, each task and each limit counts once. */
export function planChanges(
  stored: ModelPlan,
  draft: PlanDraft,
  limits: Partial<LimitsDraft>,
): number {
  const was = toDraft(stored);
  const wasLimits = toLimits(stored);
  return [
    draft.evaluate !== was.evaluate,
    draft.prepare !== was.prepare,
    ...TASKS.map((task) => !sameChoice(draft.choices[task], was.choices[task])),
    limits.vacancies !== wasLimits.vacancies,
    noLimit(limits.cost ?? null) !== wasLimits.cost,
  ].filter(Boolean).length;
}

/** The draft made on `was`, put on the plan another tab stored: what the user did not touch follows it. */
export function rebaseDraft(was: ModelPlan, mine: PlanDraft, now: ModelPlan): PlanDraft {
  const old = toDraft(was);
  const stored = toDraft(now);
  return {
    evaluate: mineOr(old.evaluate, mine.evaluate, stored.evaluate),
    prepare: mineOr(old.prepare, mine.prepare, stored.prepare),
    choices: eachTask((task) =>
      sameChoice(mine.choices[task], old.choices[task]) ? stored.choices[task] : mine.choices[task],
    ),
  };
}

export function rebaseLimits(was: ModelPlan, mine: LimitsDraft, now: ModelPlan): LimitsDraft {
  const old = toLimits(was);
  const stored = toLimits(now);
  return {
    vacancies: mineOr(old.vacancies, mine.vacancies, stored.vacancies),
    cost: mineOr(old.cost, noLimit(mine.cost), stored.cost),
  };
}

export function withChoice(draft: PlanDraft, task: AiTask, choice: Choice): PlanDraft {
  return { ...draft, choices: { ...draft.choices, [task]: choice } };
}

/** All tasks on one preset. */
export function filled(draft: PlanDraft, tier: ModelTier): PlanDraft {
  return { ...draft, choices: eachTask(() => ({ kind: 'preset', tier })) };
}

/** The preset every task is left to; `null` once one of them has its own choice. */
export function presetOf(draft: PlanDraft): ModelTier | null {
  const first = draft.choices[TASKS[0]];
  if (first.kind !== 'preset') return null;
  return TASKS.every((task) => sameChoice(draft.choices[task], first)) ? first.tier : null;
}

/** No task has a model: a page nobody has set up. */
export function isEmpty(draft: PlanDraft): boolean {
  return TASKS.every((task) => ['off', 'unset'].includes(draft.choices[task].kind));
}

/** The presets are models of Anthropic. */
export const PRESET_PROVIDER: ProviderKind = 'anthropic';

export function providerOf(choice: Choice): ProviderKind | null {
  if (choice.kind === 'preset') return PRESET_PROVIDER;
  return choice.kind === 'fixed' ? choice.provider : null;
}

/** The tasks of the draft that have a model of the provider, those of a stage left to the agent too. */
export function usersOf(provider: ProviderKind, draft: PlanDraft): readonly AiTask[] {
  return TASKS.filter((task) => providerOf(draft.choices[task]) === provider);
}

/** The draft without the provider: its tasks are off, or without a choice where they may not be. */
export function released(
  draft: PlanDraft,
  provider: ProviderKind,
  mayBeOff: (task: AiTask) => boolean,
): PlanDraft {
  return {
    ...draft,
    choices: eachTask((task) => {
      if (providerOf(draft.choices[task]) !== provider) return draft.choices[task];
      return mayBeOff(task) ? { kind: 'off' } : UNSET;
    }),
  };
}
