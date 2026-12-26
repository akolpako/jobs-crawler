import { Schemas } from './schemas';

export type ModelTier = Schemas['ModelTier'];

/** What the built-in runs of the last days cost; `unpricedRuns` used a model without a known price. */
export type ModelUsage = Schemas['ModelUsageBody'];

/** The AI task by task: who does Evaluate and Prepare, a choice for each task and the limits of a run. */
export type ModelPlan = Schemas['ModelPlanBody'];
export type TaskChoice = Schemas['TaskChoiceBody'];
export type AiTask = Schemas['AiTask'];
export type AiStage = Schemas['AiStage'];
export type StageWorker = Schemas['StageWorker'];
export type Effort = Schemas['Effort'];
/** Why a task could not get a model. */
export type TaskProblem = Schemas['TaskProblem'];
export type ProviderKind = Schemas['ProviderKind'];

/** What a plan can be made of: the tasks, the providers with their models and the presets. */
export type ModelOptions = Schemas['ModelOptionsBody'];
export type ProviderOption = Schemas['ProviderOptionBody'];
export type ModelOption = Schemas['ModelOptionBody'];
export type TaskOption = Schemas['TaskOptionBody'];
export type SentData = Schemas['SentData'];
