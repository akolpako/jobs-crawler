import { VacancyPlace } from './place';
import { RedFlagFact } from './company';
import { RuleText } from './criteria';
import { Run } from './run';
import { VacancyAttrs, VacancySource } from './vacancy';

/**
 * A reason to turn a vacancy down (`GET /api/reject-reasons`): a hard filter or a minus of the active criteria, or
 * `other`. `key` is the filter key, `minus_<n>` or `other`.
 */
export interface RejectReason {
  readonly key: string;
  readonly label: string;
  /** Vacancies rejected for it in the last 30 days; absent where only the key and label matter. */
  readonly recent?: number;
}

/**
 * A mark of the agent or a flag of the server with its label: a hard rule's label, the agent's own words of an `other`
 * mark, or the label of a system flag (`system`).
 */
export interface FlagText {
  readonly key: string;
  readonly label: string;
  readonly system: boolean;
  /** What the hard rule calls unclear; `null` for an `other` mark, a system flag and a rule the criteria lost. */
  readonly unclear?: string | null;
}

/** Why and when the user turned a vacancy down. */
export interface Rejection {
  /** The key of the reject reason. */
  readonly reason: string;
  /** The reason in words, as it read when the vacancy was rejected. */
  readonly label: string;
  /** An instant. */
  readonly at: string;
  /** The application was prepared before the rejection, so the vacancy cannot go back to Review. */
  readonly prepared: boolean;
}

/** A vacancy waiting for the user's decision, or one the user rejected lately. */
export interface ReviewRow {
  readonly id: string;
  readonly role: string;
  /** `null` for a hidden employer. */
  readonly company: string | null;
  readonly companyId: string | null;
  readonly city: string | null;
  /** Empty while the spelling of the city is not recognised, or when it means remote work. */
  readonly places: readonly VacancyPlace[];
  /** The key of the spelling of the city when it means remote work; `null` otherwise. */
  readonly remoteSpelling: string | null;
  readonly postedAt: string | null;
  readonly sources: readonly VacancySource[];
  readonly attrs: VacancyAttrs;
  /** The band of the score, in the watch list too. */
  readonly group: string | null;
  /** The sum of the weights; `null` for a rating stored without a score. */
  readonly raw: number | null;
  /** From 0 to 100; `null` for a rating stored without a score. */
  readonly score: number | null;
  /** The score and its parts, `+2 Role scope, -1 Commute = 1, 58/100`; `null` without a score. */
  readonly breakdown: string | null;
  readonly plus: readonly RuleText[];
  readonly minus: readonly RuleText[];
  readonly flags: readonly FlagText[];
  /** `null` without a rating. */
  readonly summary: string | null;
  readonly redFlags: readonly RedFlagFact[];
  /** The user put the vacancy itself on the watch list. */
  readonly watched: boolean;
  /** Its company is on the watch list. */
  readonly companyWatched: boolean;
  /** The earlier vacancy this one may repeat; `null` outside the possible duplicates. */
  readonly duplicate: DuplicateOriginal | null;
  /** `null` outside the list of rejected vacancies. */
  readonly rejection: Rejection | null;
}

/** The earlier vacancy of a pair in the possible duplicates. */
export interface DuplicateOriginal {
  readonly id: string;
  readonly role: string;
  readonly company: string | null;
  readonly city: string | null;
  /** Empty while the spelling of the city is not recognised, or when it means remote work. */
  readonly places: readonly VacancyPlace[];
  /** The key of the spelling of the city when it means remote work; `null` otherwise. */
  readonly remoteSpelling: string | null;
  readonly status: string;
  readonly postedAt: string | null;
  readonly sources: readonly VacancySource[];
  /** Of the two texts, from 0 to 1. */
  readonly similarity: number;
}

/**
 * A list of the Review screen: a band of the score, `watch` for the watch list, `duplicates` or `rejected` for the
 * vacancies rejected in the last 30 days.
 */
export interface ReviewList {
  readonly key: string;
  readonly name: string;
  /** The scores of the band in words. */
  readonly rule: string;
  readonly count: number;
  /** Best first. */
  readonly rows: readonly ReviewRow[];
}

/** The key of the watch list in the review. */
export const WATCH_LIST = 'watch';

/** The key of the possible duplicates: pairs the user merges or keeps apart, with buttons only. */
export const DUPLICATES_LIST = 'duplicates';

/** The key of the vacancies rejected in the last 30 days, latest first: nothing there waits for a decision. */
export const REJECTED_LIST = 'rejected';

export interface Review {
  /** `null` until criteria are saved. */
  readonly criteriaVersion: number | null;
  /** The bands, the watch list, the possible duplicates, then the vacancies rejected lately. */
  readonly lists: readonly ReviewList[];
  /** From above 0 to 1: the similarity from which postings on two sites merge on their own. */
  readonly dedupThreshold: number;
  readonly lastCollects: readonly Run[];
  readonly applications: { readonly thisMonth: number; readonly total: number };
}
