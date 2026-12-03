import { SourceBadge } from './source';

/** What every stage of `GET /api/pipeline` tells the strip. */
export interface PipelineStageBase {
  readonly key: string;
  readonly running: boolean;
  readonly problem: boolean;
  readonly waitingForUser: number;
  /** `null` at a stage the agent has no part in. */
  readonly waitingForAgent: number | null;
}

export interface CollectStage extends PipelineStageBase {
  /** The sources collecting now. */
  readonly sources: readonly { readonly source: string; readonly badge: SourceBadge | null }[];
  readonly waitingForText: number;
  /** `null` before the first run. */
  readonly lastRunAt: string | null;
  readonly titleRejected: number;
  readonly companyBlocked: number;
  /** Postings merged into an earlier vacancy. */
  readonly merged: number;
}

export interface EvaluateStage extends PipelineStageBase {
  readonly waitingForFilter: number;
  readonly waitingForRating: number;
  readonly leased: number;
  /** `null` when the agent submitted nothing yet. */
  readonly lastSubmittedAt: string | null;
  readonly filtered: number;
  /** Key of the hard filter to count, most first. */
  readonly filteredByCriterion: Readonly<Record<string, number>>;
  /** Rated vacancies, new or decided since, the watch list included. */
  readonly rated: number;
  /** Rated vacancies by band (green, yellow, red) and `watch` for the watch list, as Evaluate lists them. */
  readonly ratedByGroup: Readonly<Record<string, number>>;
}

export interface ReviewStage extends PipelineStageBase {
  /** New vacancies by band: green, yellow, red. */
  readonly byGroup: Readonly<Record<string, number>>;
  readonly watched: number;
  readonly rejected: number;
  readonly closed: number;
  /** Possible duplicates the user has not merged or kept apart yet; they count in `waitingForUser` too. */
  readonly duplicates: number;
}

export interface PrepareStage extends PipelineStageBase {
  readonly notStarted: number;
  readonly inWork: number;
  readonly ready: number;
  readonly closed: number;
}

export interface AppliedStage extends PipelineStageBase {
  readonly total: number;
  readonly thisMonth: number;
}

/** Something to look at; `kind` says which fields are set, the others are `null`. */
export interface Attention {
  /**
   * `source_blocked`, `source_empty`, `budget_spent`, `run_failed`, `closed_in_preparation`, `agent_queue`,
   * `places_waiting`, `duplicates_waiting`, `proposals_waiting`.
   */
  readonly kind: string;
  readonly source: string | null;
  readonly name: string | null;
  readonly runId: string | null;
  /** Of a failed run: `collect`, `filter` or `rating`. */
  readonly stage: string | null;
  readonly error: string | null;
  readonly vacancyId: string | null;
  readonly company: string | null;
  readonly role: string | null;
  /** Of `agent_queue`: vacancies; of `duplicates_waiting`: pairs; of `proposals_waiting`: proposals. */
  readonly waiting: number | null;
  readonly at: string | null;
  /** Of `source_blocked`: attempts in a row the site blocked, this one included. */
  readonly blockedInARow: number | null;
  /** Of `source_blocked`: when the cooldown after the blocks lets the source be asked again. ISO instant. */
  readonly coolingUntil: string | null;
  /** Of `places_waiting`: spellings the agent could not mark. */
  readonly unrecognisedPlaces: number | null;
  /** Of `places_waiting`: places that look like another one. */
  readonly duplicatePlaces: number | null;
}

/** The five stages in pipeline order and what needs attention. */
export interface Pipeline {
  readonly collect: CollectStage;
  readonly evaluate: EvaluateStage;
  readonly review: ReviewStage;
  readonly prepare: PrepareStage;
  readonly applied: AppliedStage;
  readonly attention: readonly Attention[];
  /** Vacancies still on their way to an application: `discovered` to `prepared`. */
  readonly openVacancies: number;
}
