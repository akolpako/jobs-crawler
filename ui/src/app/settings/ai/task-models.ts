import {
  AiTask,
  Effort,
  ModelOption,
  ModelOptions,
  ProviderKind,
  ProviderOption,
  SentData,
  TaskOption,
} from '../../api/model';
import { Choice, PlanDraft, providerOf } from './plan-draft';

/** The model a choice gives a task now. */
export interface ChosenModel {
  readonly provider: ProviderKind;
  readonly providerName: string;
  readonly id: string;
  /** The short name, or the id of a model the provider does not list. */
  readonly name: string;
  /** `null` when the provider does not list the model. */
  readonly option: ModelOption | null;
  readonly effort: Effort | null;
  /** The model of the preset this one stands in for; `null` for none. */
  readonly insteadOf: string | null;
  /** The provider has said which models it offers, and this one is not among them. */
  readonly gone: boolean;
}

/** What a task costs: `unknown` when the price of the model is, `null` when the server has no figure for the task. */
export type TaskCost = number | 'unknown' | null;

export interface TotalCost {
  readonly usd: number;
  /** The tasks left out of `usd`, as the price of their model is unknown. */
  readonly unknown: number;
}

/** What the data sent to a provider is called on the page, the least private first. */
export type SentKind = 'cards' | 'criteria' | 'texts' | 'companies' | 'cv';

const SENT: readonly { readonly kind: SentKind; readonly data: readonly SentData[] }[] = [
  { kind: 'cards', data: ['cards'] },
  { kind: 'texts', data: ['vacancy_texts', 'rejected_vacancies'] },
  { kind: 'criteria', data: ['criteria', 'hard_rules', 'notes'] },
  { kind: 'companies', data: ['companies', 'briefs'] },
  { kind: 'cv', data: ['cv_text', 'cv_findings'] },
];

/** The provider stands in the row beside the name, so `Claude Sonnet 5.5` is `Sonnet 5.5`. */
export function shortName(name: string): string {
  return name.replace(/^Claude /, '');
}

export function providerIn(
  options: ModelOptions,
  kind: ProviderKind | null,
): ProviderOption | undefined {
  return options.providers.find((provider) => provider.provider === kind);
}

/** Whether tasks can take models of the provider: a key is stored and was not refused. */
export function isReady(provider: ProviderOption): boolean {
  return provider.state === 'accepted' || provider.state === 'unchecked';
}

/** The short name a provider gives a model, listed now or before; `null` when it does not know the id. */
export function knownName(provider: ProviderOption, id: string): string | null {
  const name = provider.models.find((model) => model.id === id)?.name ?? provider.modelNames[id];
  return name ? shortName(name) : null;
}

/** The model of a choice; `null` for none, off, and a preset that has no model for the task. */
export function chosenModel(
  options: ModelOptions,
  task: AiTask,
  choice: Choice,
): ChosenModel | null {
  const provider = providerIn(options, providerOf(choice));
  if (!provider) return null;
  if (choice.kind === 'fixed') {
    const option = provider.models.find((model) => model.id === choice.model) ?? null;
    return {
      provider: provider.provider,
      providerName: provider.name,
      id: choice.model,
      name: shortName(option?.name ?? provider.modelNames[choice.model] ?? choice.model),
      option,
      effort: choice.effort,
      insteadOf: null,
      gone: !option && provider.modelsAsOf !== null,
    };
  }
  if (choice.kind !== 'preset') return null;
  const given = options.presets
    .find((preset) => preset.tier === choice.tier)
    ?.tasks.find((preset) => preset.task === task);
  if (!given) return null;
  const option = provider.models.find((model) => model.id === given.model) ?? null;
  return {
    provider: provider.provider,
    providerName: provider.name,
    id: given.model,
    name: shortName(option?.name ?? given.model),
    option,
    effort: option?.defaultEffort ?? null,
    insteadOf:
      given.insteadOf === null
        ? null
        : shortName(provider.modelNames[given.insteadOf] ?? given.insteadOf),
    gone: false,
  };
}

/** The choice of a model by hand: it keeps the effort of the one before where it has it, else takes its own. */
export function fixedChoice(
  provider: ProviderKind,
  model: ModelOption,
  before: Effort | null,
): Choice {
  const effort = before && model.efforts.includes(before) ? before : model.defaultEffort;
  return { kind: 'fixed', provider, model: model.id, effort };
}

export function lacksWebSearch(
  task: TaskOption,
  provider: ProviderOption,
  model?: ModelOption,
): boolean {
  return task.needsWebSearch && (!provider.webSearch || model?.webSearch === false);
}

export function taskCost(task: TaskOption, model: ModelOption | null): TaskCost {
  if (!model || task.costPer === null || task.costPer === 'source_run') return null;
  if (model.pricing === 'unknown') return 'unknown';
  return model.costs.find((cost) => cost.task === task.task)?.usd ?? null;
}

export function isLeftToAgent(draft: PlanDraft, task: TaskOption): boolean {
  if (task.stage === 'evaluate') return draft.evaluate === 'agent';
  return task.stage === 'prepare' && draft.prepare === 'agent';
}

/** The first run on a typical number of vacancies; `null` when no task of it has a known price. */
export function totalCost(options: ModelOptions, draft: PlanDraft): TotalCost | null {
  const costs = options.tasks
    .filter((task) => task.costPer === 'typical_run' && !isLeftToAgent(draft, task))
    .map((task) => {
      const model = chosenModel(options, task.task, draft.choices[task.task]);
      return model?.gone ? 'unknown' : taskCost(task, model?.option ?? null);
    });
  const known = costs.filter((cost) => typeof cost === 'number');
  if (known.length === 0) return null;
  return {
    usd: known.reduce((sum, cost) => sum + cost, 0),
    unknown: costs.filter((cost) => cost === 'unknown').length,
  };
}

/**
 * What the tasks of the draft send to the provider; nothing for a stage left to the agent. With a `stage`, only the
 * tasks of that stage.
 */
export function sentTo(
  options: ModelOptions,
  draft: PlanDraft,
  provider: ProviderKind,
  stage?: TaskOption['stage'],
): readonly SentKind[] {
  const sent = new Set(
    options.tasks
      .filter((task) => stage === undefined || task.stage === stage)
      .filter((task) => providerOf(draft.choices[task.task]) === provider)
      .filter((task) => !isLeftToAgent(draft, task))
      .flatMap((task) => task.sends),
  );
  return SENT.filter(({ data }) => data.some((kind) => sent.has(kind))).map(({ kind }) => kind);
}

/** `< $0.01` below a cent, else two decimals. */
export function money(usd: number): string {
  return usd < 0.01 ? '< $0.01' : `$${usd.toFixed(2)}`;
}
