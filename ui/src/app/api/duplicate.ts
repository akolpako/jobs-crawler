import { Schemas } from './schemas';

/**
 * The verdict of an entry of the journal of duplicates: the server's (`merged`, `merged_hidden`: a repost of a
 * rejected vacancy merged out of sight, `parallel`, `reposted`, `doubtful`, `none`) or the user's (`merged`,
 * `not_duplicate`, `split`).
 */
export type JournalVerdict = Schemas['JournalVerdict'];

/** What the server read about a pair and where the other vacancy stood. */
export type PairSignals = Schemas['SignalsBody'];

/** An entry of the journal of duplicates. */
export type DuplicateDecision = Schemas['DecisionBody'];

/** A vacancy of a pair or a group, in short. */
export type DuplicateVacancy = Schemas['DuplicateVacancyBody'];

/** A row of the duplicates (`GET /api/duplicates`): a pair by its latest decision. */
export type DuplicatePair = Schemas['DuplicatePairBody'];

/** One page of the duplicates; `page` is zero-based, `total` counts pairs on all pages. */
export type DuplicatePage = Schemas['PageResponseDuplicatePairBody'];

/** A vacancy of a group of similar ones and its tie to the group. */
export type RelatedMember = Schemas['RelatedBody'];

/** The group of a vacancy (`GET /api/vacancies/{id}/related`), itself included, earliest found first. */
export type Related = Schemas['RelatedResponse'];

/** A run of characters of one kind in a text: `common` (in the other text), `own`, or `skipped` (not compared). */
export type TextChunk = Schemas['ChunkBody'];

export type ComparedSide = Schemas['ComparedSideBody'];

/** Two texts as the check for duplicates compares them (`GET /api/vacancies/{id}/compare/{otherId}`). */
export type Comparison = Schemas['ComparisonResponse'];
