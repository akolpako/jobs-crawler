import { Narrows, Schemas } from './schemas';

export type VacancySource = Schemas['VacancySourceBody'];
export type VacancyAttrs = Schemas['AttrsBody'];
export type VacancySummary = Schemas['VacancySummaryResponse'];
export type VacancyStatus = Schemas['VacancyStatus'];

/** One page of vacancies; `page` is zero-based, `total` counts items on all pages. */
export type VacancyPage = Schemas['PageResponseVacancySummaryResponse'];

/** Vacancy statuses in pipeline order. */
export const VACANCY_STATUSES = [
  'discovered',
  'title_rejected',
  'fetched',
  'passed',
  'filtered',
  'new',
  'shortlisted',
  'rejected',
  'preparing',
  'prepared',
  'applied',
  'closed',
  'merged',
] as const satisfies readonly VacancyStatus[];

/** The hard filter key of a vacancy filtered out because its company is blocked. */
export const COMPANY_BLOCKED = 'company_blocked';

export type StatusChange = Schemas['ChangeBody'];
/** A hard rule the filter named, with the words of the vacancy that show it. */
export type RuleBreach = Schemas['RuleBody'];
/** The words of a vacancy text that show minus `n`, quoted by the rating. */
export type MinusQuote = Schemas['MinusQuoteBody'];
/** What the rater found in the text for one plus or minus, by its number: up to three words. */
export type Finding = Schemas['FindingBody'];
/** The agent's English translation of a vacancy's text. */
export type Translation = Schemas['TranslationBody'];
/** The vacancy with everything stored about it (`GET /api/vacancies/{id}`). */
export type VacancyDetail = Schemas['VacancyDetailResponse'];

/**
 * How a vacancy relates to an earlier one of the same company, title and city: `doubtful` on another site with texts
 * too different to merge on their own (the user decides), `parallel` on the same site with both listed (two hires),
 * `reposted` on the same site after the earlier one went.
 */
export type DuplicateKind = Schemas['DuplicateLinkKind'];
export type DuplicateLink = Schemas['DuplicateLinkBody'];

/** What the user can do with a vacancy's status (`PATCH /api/vacancies/{id}/status`). */
export type StatusDecision = Narrows<
  | { readonly status: 'shortlisted' }
  | { readonly status: 'rejected'; readonly reason: string }
  | { readonly status: 'applied' }
  | { readonly status: 'new' }
  | { readonly status: 'fetched' },
  Schemas['VacancyStatusRequest']
>;

/**
 * The check of a CV file: what a parser reads of it and the words of the vacancy it lacks. No score: no number, share
 * or count of the words found. The API no longer sends it; the Prepare screen keeps the section until it is redone.
 */
export interface CvCheck {
  readonly checkedAt: string;
  readonly extractability: 'full' | 'partial' | 'none' | null;
  readonly file: string;
  readonly gaps: readonly string[];
  readonly method: 'resume_matcher' | 'keywords';
  readonly parseIssues: readonly string[];
}
