import { AiTask, ModelOptions, ModelPlan, ModelTier, ProviderOption } from '../api/model';
import {
  Choice,
  Choices,
  filled,
  isEmpty,
  PlanDraft,
  PRESET_PROVIDER,
  presetOf,
  providerOf,
  toDraft,
} from '../settings/ai/plan-draft';
import { isReady, providerIn, totalCost } from '../settings/ai/task-models';
import { AnswersSnapshot } from './onboarding-answers';

/** What pages 8 and 9 say about the models. */
export type AiAnswers = Pick<AnswersSnapshot, 'mode' | 'tier' | 'cv' | 'cvAdvice'>;

const CV_TASKS: readonly AiTask[] = ['cv_review', 'cv_fit'];

function hasModel(choice: Choice): boolean {
  return providerOf(choice) !== null;
}

/** The provider Onboarding offers: the one of the presets. */
export function offeredProvider(options: ModelOptions): ProviderOption | undefined {
  return providerIn(options, PRESET_PROVIDER);
}

/** The switch of page 9 as it stands: the answer, else what is stored, else on. */
export function adviceOn(stored: ModelPlan, answers: AiAnswers): boolean {
  const draft = toDraft(stored);
  return answers.cvAdvice ?? (isEmpty(draft) || CV_TASKS.some((t) => hasModel(draft.choices[t])));
}

/** The preset page 8 marks; `null` once the stored tasks have their own choices. */
export function markedTier(stored: ModelPlan, tier: ModelTier | null): ModelTier | null {
  const draft = toDraft(stored);
  return tier ?? presetOf(draft) ?? (isEmpty(draft) ? 'balanced' : null);
}

/** The preset all tasks with a model are on; `null` when the choices differ. */
export function usedTier(draft: PlanDraft): ModelTier | null {
  const used = Object.values(draft.choices).filter(hasModel);
  const tiers = new Set(used.map((choice) => (choice.kind === 'preset' ? choice.tier : null)));
  return tiers.size === 1 ? [...tiers][0] : null;
}

/** What the first run costs with every task on the preset; `null` without a price. */
export function tierPrice(
  options: ModelOptions,
  stored: ModelPlan,
  tier: ModelTier,
): number | null {
  const onApi = { ...toDraft(stored), evaluate: 'api', prepare: 'api' } as const;
  return totalCost(options, filled(onApi, tier))?.usd ?? null;
}

function withChoices(draft: PlanDraft, tasks: readonly AiTask[], choice: Choice): PlanDraft {
  const changed = Object.fromEntries(tasks.map((task) => [task, choice])) as Partial<Choices>;
  return { ...draft, choices: { ...draft.choices, ...changed } };
}

/**
 * The plan Onboarding stores at its end, made on the stored one: what its pages did not change stays. Without a
 * usable key (`ready`) no preset is filled in, so the first key set in Settings → AI proposes one.
 */
export function onboardingPlan(
  options: ModelOptions,
  stored: ModelPlan,
  answers: AiAnswers,
  ready = keyReady(options),
): PlanDraft {
  const was = toDraft(stored);
  if (answers.mode === 'agent') return { ...was, evaluate: 'agent', prepare: 'agent' };
  const advice = answers.cv === 'file' ? answers.cvAdvice : null;
  const onApi: PlanDraft = { ...was, evaluate: 'api', prepare: 'api' };
  if (!ready) return advice === false ? withChoices(onApi, CV_TASKS, { kind: 'off' }) : onApi;

  const tier = answers.tier ?? presetOf(was) ?? 'balanced';
  const preset: Choice = { kind: 'preset', tier };
  let draft = onApi;
  if (answers.tier !== null || isEmpty(was)) {
    draft = filled(onApi, tier);
  } else {
    const required = options.tasks.filter((t) => !t.mayBeOff).map((t) => t.task);
    const unset = required.filter((t) => was.choices[t].kind === 'unset');
    draft = withChoices(onApi, unset, preset);
  }
  const wanted = adviceOn(stored, { ...answers, cvAdvice: advice });
  if (!wanted) return withChoices(draft, CV_TASKS, { kind: 'off' });
  const without = advice ? CV_TASKS.filter((t) => !hasModel(draft.choices[t])) : [];
  return withChoices(draft, without, preset);
}

export function keyReady(options: ModelOptions): boolean {
  const provider = offeredProvider(options);
  return !!provider && isReady(provider);
}

function readyProvider(
  options: ModelOptions,
  draft: PlanDraft,
  task: AiTask,
): ProviderOption | null {
  const provider = providerIn(options, providerOf(draft.choices[task]));
  return provider && isReady(provider) ? provider : null;
}

/** Whether an evaluation can start with the plan: each task it cannot do without has a usable model. */
export function canEvaluate(options: ModelOptions, draft: PlanDraft): boolean {
  return options.tasks
    .filter((t) => t.stage === 'evaluate' && !t.mayBeOff)
    .every((t) => readyProvider(options, draft, t.task) !== null);
}

/** Who gets the CV as soon as Onboarding ends and uploads it; `null` when nothing of it is sent. */
export function cvRecipient(
  options: ModelOptions,
  stored: ModelPlan,
  answers: AiAnswers,
): ProviderOption | null {
  if (answers.mode !== 'builtin' || answers.cv !== 'file') return null;
  return readyProvider(options, onboardingPlan(options, stored, answers), 'cv_review');
}

/** The provider the CV would go to with the advice on, whether or not a key is there yet. */
export function adviceProvider(
  options: ModelOptions,
  stored: ModelPlan,
  answers: AiAnswers,
): ProviderOption | undefined {
  const wanted = { ...answers, mode: 'builtin', cv: 'file', cvAdvice: true } as const;
  const draft = onboardingPlan(options, stored, wanted, true);
  return providerIn(options, providerOf(draft.choices.cv_review));
}
