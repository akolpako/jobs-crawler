import { Narrows, Schemas } from './schemas';

/**
 * A rule of the criteria as the review shows it: its number, text and weight (what it adds to the raw score: 0 or
 * more for a plus, 0 or less for a minus).
 */
export type RuleText = Schemas['CriteriaRuleBody'];

/** A band of the score with its bounds; the same for every user. */
export type Band = Schemas['BandBody'];

/** The keys of the bands, best first. */
export const BANDS = ['green', 'yellow', 'red'] as const satisfies readonly Schemas['Band'][];

/**
 * A hard rule: when the vacancy is filtered out (`fail`), when it passes with the rule's mark (`unclear`), one or both,
 * and what passes (`pass`), which only explains.
 */
export type HardRule = Schemas['HardRuleBody'];

/** The key of the built-in mark the agent sets in its own words when no hard rule fits. */
export const OTHER_MARK = 'other';

/** A mark of the agent on a vacancy: a hard rule's key, or `other` with the agent's words. */
export type Mark = Schemas['MarkBody'];

type CriteriaRequest = Schemas['CriteriaRequest'];

/** The criteria the user saves (`PUT /api/criteria`): the UI sends every list and the notes. */
export type CriteriaBody = Narrows<
  {
    readonly hardRules: readonly Schemas['HardRuleRequest'][];
    readonly plus: readonly Schemas['CriteriaRuleRequest'][];
    readonly minus: readonly Schemas['CriteriaRuleRequest'][];
    readonly notes: string;
  },
  CriteriaRequest
>;

/** A save carries the version the criteria were made from, `0` before the first: a stale one is refused. */
export type CriteriaSave = Narrows<CriteriaBody & { readonly version: number }, CriteriaRequest>;

/** The criteria as saved (`GET /api/criteria`). */
export type CriteriaVersion = Schemas['CriteriaResponse'];

export type CriteriaSaved = Schemas['CriteriaSavedResponse'];
