import { HardRule, RuleText } from './criteria';

/** What a proposal changes: the criteria (`hard_rule`, `plus`, `minus`) or the title filter. */
export type RuleTarget =
  'hard_rule' | 'plus' | 'minus' | 'title_pass' | 'title_fail' | 'title_override';

/** A rule as its list keeps it: a title word as a string, a hard rule, plus or minus as an object. */
export type RuleValue = string | HardRule | RuleText;

/** One change of one rule, structured so that an accepted one is applied as it is. */
export interface RuleChange {
  readonly target: RuleTarget;
  readonly op: 'add' | 'remove' | 'update';
  /** A hard rule's key, the number of a plus or minus, the title word; `null` for an add. */
  readonly key: string | null;
  /** The rule as it was when proposed; `null` for an add. */
  readonly before: RuleValue | null;
  /** The rule as it becomes; `null` for a remove. */
  readonly after: RuleValue | null;
}

export type ProposalStatus = 'pending' | 'accepted' | 'rejected' | 'outdated';

/** The agent's proposal to change a rule, and the user's answer (`GET /api/rule-proposals`). */
export interface RuleProposal {
  readonly id: string;
  readonly createdAt: string;
  /** What it rests on: `reject_reasons`, `other_marks` or `title_audit`. */
  readonly source: string;
  /** The agent's own words, with the figures. */
  readonly evidence: string;
  /** The figure the evidence rests on: rejections, marks or titles. */
  readonly evidenceCount: number;
  readonly change: RuleChange;
  /** The rejected proposal of the same change this one repeats; `null` when none. */
  readonly previous: string | null;
  readonly status: ProposalStatus;
  readonly decidedAt: string | null;
  /** `chat` or `ui`; `null` while pending. */
  readonly decidedVia: string | null;
  /** The user's words, as typed; `null` when none were given. */
  readonly reason: string | null;
  /** The version of the criteria or the settings the change went into; only when accepted and written. */
  readonly appliedTo: number | null;
  /** Accepted with the rules holding the change already: nothing was written. */
  readonly alreadyInPlace: boolean;
}

/** The user's answer: a rejection needs the reason. */
export interface ProposalAnswer {
  readonly decision: 'accepted' | 'rejected';
  readonly reason: string | null;
}
