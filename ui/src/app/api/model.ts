import { Schemas } from './schemas';

/** The AI settings of this machine: the provider, the tier or two models, the switches and the limits of a run. */
export type ModelSettings = Schemas['ModelSettingsBody'];
export type ModelTier = Schemas['ModelTier'];

/** The key of the provider as the server shows it: whether it is set, its last 4 characters and its last check. */
export type ModelKey = Schemas['ModelKeyBody'];

/** What each tier gives now and the models of the table and of the last check, with the cost of each step. */
export type ModelChoices = Schemas['ModelChoicesBody'];
export type ChoosableModel = Schemas['ChoosableModelBody'];
export type TierChoice = Schemas['TierChoiceBody'];
export type StepCosts = Schemas['StepCostsBody'];

/** What the built-in runs of the last days cost; `unpricedRuns` used a model without a known price. */
export type ModelUsage = Schemas['ModelUsageBody'];
