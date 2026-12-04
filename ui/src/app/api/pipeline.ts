import { Schemas } from './schemas';

export type CollectStage = Schemas['CollectStageBody'];
export type EvaluateStage = Schemas['EvaluateStageBody'];
export type ReviewStage = Schemas['ReviewStageBody'];
export type PrepareStage = Schemas['PrepareStageBody'];
export type AppliedStage = Schemas['AppliedStageBody'];

/** What every stage of `GET /api/pipeline` tells the strip. */
export type PipelineStageBase = Pick<
  CollectStage & EvaluateStage & ReviewStage & PrepareStage & AppliedStage,
  'key' | 'running' | 'problem' | 'waitingForUser' | 'waitingForAgent'
>;

/** Something to look at; `kind` says which fields are set, the others are `null`. */
export type Attention = Schemas['AttentionBody'];

/** The five stages in pipeline order and what needs attention. */
export type Pipeline = Schemas['PipelineResponse'];
