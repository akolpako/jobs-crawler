/**
 * A rule of the criteria as the review shows it: its number, text and weight (what it adds to the raw score: 0 or
 * more for a plus, 0 or less for a minus).
 */
export interface RuleText {
  readonly n: number;
  readonly text: string;
  readonly weight: number;
  /** A short name for the breakdown and the reject reason; without it the text up to the first colon. */
  readonly label?: string | null;
}

/** A band of the score with its bounds; the same for every user. */
export interface Band {
  readonly key: string;
  readonly label: string;
  readonly from: number;
  readonly to: number;
}

/** The keys of the bands, best first. */
export const BANDS = ['green', 'yellow', 'red'] as const;

/**
 * A hard rule: when the vacancy is filtered out (`fail`), when it passes with the rule's mark (`unclear`), one or both,
 * and what passes (`pass`), which only explains.
 */
export interface HardRule {
  /** Made of the label on the first save and never changed; absent on a rule not saved yet. */
  readonly key?: string | null;
  readonly label: string;
  readonly fail?: string | null;
  readonly unclear?: string | null;
  readonly pass?: string | null;
}

/** The key of the built-in mark the agent sets in its own words when no hard rule fits. */
export const OTHER_MARK = 'other';

/** A mark of the agent on a vacancy: a hard rule's key, or `other` with the agent's words. */
export interface Mark {
  readonly key: string;
  readonly text?: string | null;
}

/** The criteria as saved (`GET /api/criteria`). */
export interface CriteriaBody {
  readonly hardRules: readonly HardRule[];
  readonly plus: readonly RuleText[];
  readonly minus: readonly RuleText[];
  readonly notes: string;
}

export interface CriteriaVersion extends CriteriaBody {
  readonly version: number;
  readonly createdAt: string;
  /** The raw score that scores 0: the sum of the negative weights. */
  readonly lowest: number;
  /** The raw score that scores 100: the sum of the positive weights. */
  readonly highest: number;
  readonly bands: readonly Band[];
}

export interface CriteriaSaved {
  readonly version: CriteriaVersion;
  /** Vacancies sent back to the hard filters. */
  readonly reevaluated: number;
  /** Vacancies scored again without evaluation, because only the weights changed. */
  readonly rescored: number;
}
