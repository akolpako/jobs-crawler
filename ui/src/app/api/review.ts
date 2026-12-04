import { Schemas } from './schemas';

/**
 * A reason to turn a vacancy down (`GET /api/reject-reasons`): a hard filter or a minus of the active criteria, or
 * `other`. `key` is the filter key, `minus_<n>` or `other`.
 */
export type RejectReason = Schemas['RejectReasonBody'];

/**
 * A mark of the agent or a flag of the server with its label: a hard rule's label, the agent's own words of an `other`
 * mark, or the label of a system flag (`system`).
 */
export type FlagText = Schemas['ReviewFlagBody'];

/** Why and when the user turned a vacancy down. */
export type Rejection = Schemas['RejectionBody'];

/** A vacancy waiting for the user's decision, or one the user rejected lately. */
export type ReviewRow = Schemas['ReviewRowBody'];

/** The earlier vacancy of a pair in the possible duplicates. */
export type DuplicateOriginal = Schemas['DuplicateBody'];

/**
 * A list of the Review screen: a band of the score, `watch` for the watch list, `duplicates` or `rejected` for the
 * vacancies rejected in the last 30 days.
 */
export type ReviewList = Schemas['ReviewListBody'];

/** The key of the watch list in the review. */
export const WATCH_LIST = 'watch';

/** The key of the possible duplicates: pairs the user merges or keeps apart, with buttons only. */
export const DUPLICATES_LIST = 'duplicates';

/** The key of the vacancies rejected in the last 30 days, latest first: nothing there waits for a decision. */
export const REJECTED_LIST = 'rejected';

export type Review = Schemas['ReviewResponse'];
