import { VacancyPlace } from './place';
import { DuplicateLink, VacancySource } from './vacancy';

/**
 * The verdict of an entry of the journal of duplicates: the server's (`merged`, `merged_hidden`: a repost of a
 * rejected vacancy merged out of sight, `parallel`, `reposted`, `doubtful`, `none`) or the user's (`merged`,
 * `not_duplicate`, `split`).
 */
export type JournalVerdict =
  | 'merged'
  | 'merged_hidden'
  | 'parallel'
  | 'reposted'
  | 'doubtful'
  | 'none'
  | 'not_duplicate'
  | 'split';

/** What the server read about a pair and where the other vacancy stood. */
export interface PairSignals {
  /** The shingles in common over those of the shorter text, from 0 to 1. */
  readonly containment: number;
  readonly jaccard: number;
  readonly lengthRatio: number;
  /** The compared words of the vacancy and of the other one. */
  readonly words: readonly number[];
  /** `same`, `compatible` (one holds the other) or `different`. */
  readonly title: string;
  readonly levelConflict: boolean;
  /** `same`, `contains`, `same_region`, `different`, `unknown` or `unresolved`. */
  readonly place: string;
  /** `same`, `differs` or `none`. */
  readonly reference: string;
  readonly sameSite: boolean;
  /** A posting of the other vacancy on the same site was seen by the search of the run. */
  readonly otherListed: boolean;
  /** `open`, `closed` or `rejected`. */
  readonly otherStatus: string;
}

/** An entry of the journal of duplicates. */
export interface DuplicateDecision {
  /** ISO instant. */
  readonly at: string;
  /** `system`, `user` or `agent` (passing on the user's word). */
  readonly by: string;
  /** The vacancy decided on: the one whose text came, or the one the user acted on. */
  readonly vacancyId: string;
  readonly otherId: string;
  readonly pairKey: string;
  readonly verdict: JournalVerdict;
  /** The row of the rules that gave the verdict; `user` for a call of the user. */
  readonly rule: string;
  /** `null` for a call of the user. */
  readonly runId: string | null;
  /** `null` for a call of the user. */
  readonly signals: PairSignals | null;
  /** The containment from which the text made a strong pair; `null` for a call of the user. */
  readonly threshold: number | null;
}

/** A vacancy of a pair or a group, in short. */
export interface DuplicateVacancy {
  readonly id: string;
  readonly role: string;
  /** `null` for a hidden employer. */
  readonly company: string | null;
  readonly companyId: string | null;
  readonly city: string | null;
  readonly places: readonly VacancyPlace[];
  readonly remoteSpelling: string | null;
  readonly status: string;
  readonly sources: readonly VacancySource[];
  readonly postedAt: string | null;
  /** ISO instant. */
  readonly discoveredAt: string;
}

/** A row of the duplicates (`GET /api/duplicates`): a pair by its latest decision. */
export interface DuplicatePair {
  readonly decision: DuplicateDecision;
  /** The latest entry of the server on the pair; `null` when only the user decided. */
  readonly checked: DuplicateDecision | null;
  /** `null` when the vacancy is no longer stored. */
  readonly vacancy: DuplicateVacancy | null;
  /** `null` when the vacancy is no longer stored. */
  readonly other: DuplicateVacancy | null;
}

/** A vacancy of a group of similar ones and its tie to the group. */
export interface RelatedMember {
  readonly vacancy: DuplicateVacancy;
  /** The primary it is merged into; `null` unless it is merged. */
  readonly mergedInto: string | null;
  readonly duplicateOf: DuplicateLink | null;
  /** The latest entry of the journal on its tie; `null` without a tie, or for a tie made before the journal. */
  readonly decision: DuplicateDecision | null;
}

/** The group of a vacancy (`GET /api/vacancies/{id}/related`), itself included, earliest found first. */
export interface Related {
  readonly id: string;
  readonly members: readonly RelatedMember[];
}

/** A run of characters of one kind in a text: `common` (in the other text), `own`, or `skipped` (not compared). */
export interface TextChunk {
  readonly start: number;
  readonly end: number;
  readonly kind: 'common' | 'own' | 'skipped';
}

export interface ComparedSide {
  readonly vacancy: DuplicateVacancy;
  /** `null` when the vacancy has no text. */
  readonly text: string | null;
  readonly chunks: readonly TextChunk[];
}

/** Two texts as the check for duplicates compares them (`GET /api/vacancies/{id}/compare/{otherId}`). */
export interface Comparison {
  readonly vacancy: ComparedSide;
  readonly other: ComparedSide;
  readonly containment: number;
  readonly lengthRatio: number;
  readonly jaccard: number;
  readonly words: readonly number[];
}
