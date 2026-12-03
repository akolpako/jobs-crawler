import { VacancyPlace } from './place';
import { Mark } from './criteria';

export interface VacancySource {
  readonly source: string;
  readonly externalId: string;
  readonly url: string;
  /** `null` when the source gives no date. ISO date. */
  readonly postedAt: string | null;
  readonly lastSeenAt: string;
}

export interface VacancyAttrs {
  readonly salaryFrom: number | null;
  readonly salaryTo: number | null;
  readonly language: string | null;
  readonly workplace: string | null;
  readonly employmentType: string | null;
}

export interface VacancySummary {
  readonly id: string;
  /** `null` for a hidden employer. */
  readonly company: string | null;
  readonly role: string;
  readonly city: string | null;
  /** Empty while the spelling of the city is not recognised, or when it means remote work. */
  readonly places: readonly VacancyPlace[];
  /** The key of the spelling of the city when it means remote work; `null` otherwise. */
  readonly remoteSpelling: string | null;
  readonly status: string;
  readonly sources: readonly VacancySource[];
  readonly attrs: VacancyAttrs;
  readonly companyId: string | null;
  /** The earliest date of its sources; `null` when none gives one. ISO date. */
  readonly postedAt: string | null;
  /** The band of the score (`green`, `yellow`, `red`); `null` until rated. */
  readonly group: string | null;
  /** The score from 0 to 100; `null` until rated. */
  readonly score: number | null;
  /** The score and its parts by the criteria version it was rated by, `+2 Lead scope, -1 Commute = 1, 58/100`; `null` without a score. */
  readonly breakdown: string | null;
  /** Keys of the hard rules that filtered it out, in the agent's order; empty unless filtered. */
  readonly rules: readonly string[];
  /** The fail word that rejected the title; `null` otherwise. */
  readonly titleMatch: string | null;
  /** The user put the vacancy itself on the watch list. */
  readonly watched: boolean;
  /** When the vacancy was closed; `null` unless it is `closed`. */
  readonly closedAt: string | null;
}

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
] as const;

/** The hard filter key of a vacancy filtered out because its company is blocked. */
export const COMPANY_BLOCKED = 'company_blocked';

export interface StatusChange {
  readonly at: string;
  /** `null` for the entry that created the vacancy. */
  readonly from: string | null;
  readonly to: string;
  /** `user`, `agent` or `system`. */
  readonly by: string;
  /** Keys of the rules of a move to `filtered`; empty for other moves and for entries written before. */
  readonly rules: readonly string[];
}

/** A hard rule the filter named, with the words of the vacancy that show it. */
export interface RuleBreach {
  readonly criterion: string;
  /** From the text, the role, the city or the company; `null` for a blocked company and old verdicts without one. */
  readonly quote: string | null;
}

/** The words of a vacancy text that show minus `n`, quoted by the rating. */
export interface MinusQuote {
  readonly n: number;
  readonly quote: string;
}

/** The agent's English translation of a vacancy's text. */
export interface Translation {
  /** The language of the original, ISO 639-1; `en` when it is in English. */
  readonly sourceLanguage: string;
  /** Laid out as the text; `null` when the original is in English: nothing to show. */
  readonly text: string | null;
  readonly at: string;
}

/** The vacancy with everything stored about it (`GET /api/vacancies/{id}`). */
export interface VacancyDetail {
  readonly id: string;
  readonly company: string | null;
  readonly companyId: string | null;
  readonly role: string;
  readonly city: string | null;
  /** Empty while the spelling of the city is not recognised, or when it means remote work. */
  readonly places: readonly VacancyPlace[];
  /** The key of the spelling of the city when it means remote work; `null` otherwise. */
  readonly remoteSpelling: string | null;
  readonly status: string;
  readonly sources: readonly VacancySource[];
  readonly attrs: VacancyAttrs;
  readonly postedAt: string | null;
  /** Plain text, one line per block, list items start with `- `; `null` until downloaded. */
  readonly text: string | null;
  /** The agent's English translation of the text; `null` until it made one. */
  readonly translation: Translation | null;
  /** `null` until the hard filters judged it. */
  readonly filter: {
    readonly verdict: string;
    /** The rules it was filtered out by, in the agent's order; empty for a pass. */
    readonly rules: readonly RuleBreach[];
    /** Rules the agent named whose quote is not in the vacancy. */
    readonly unconfirmed: readonly RuleBreach[];
    /** The evaluation step that judged the hard filters: the filter step or, finding a failure late, the rating. */
    readonly step: 'filter' | 'rating';
  } | null;
  /** Plus and minus numbers of the criteria version it was rated by; `null` until rated. */
  readonly rating: {
    /** The band of the score; `watch` for a vacancy an older server put in the watch list without a rating. */
    readonly group: string;
    readonly plus: readonly number[];
    readonly minus: readonly number[];
    readonly summary: string;
    /** The sum of the weights; `null` without a score. */
    readonly raw: number | null;
    /** From 0 to 100; `null` without a score. */
    readonly score: number | null;
    /** The rating's quotes of its minuses that the server found in the text, to mark there. */
    readonly minusQuotes: readonly MinusQuote[];
  } | null;
  /** The agent's marks: keys of hard rules, and `other` with the agent's words. */
  readonly marks: readonly Mark[];
  /** Keys of the server's system flags. */
  readonly flags: readonly string[];
  readonly criteriaVersion: number | null;
  readonly evaluatedAt: string | null;
  /** A reject reason key; `null` unless the user rejected it. */
  readonly rejectReason: string | null;
  /** The label of the reason when the user rejected it; `null` unless rejected, and before labels were stored. */
  readonly rejectLabel: string | null;
  readonly titleMatch: string | null;
  readonly preparation: {
    readonly startedAt: string;
    readonly notePath: string | null;
    readonly files: readonly { readonly kind: string; readonly path: string }[];
    /** The last check of a `cv` file of the files; `null` when none is recorded. */
    readonly cvCheck: CvCheck | null;
  } | null;
  readonly launchId: string | null;
  /** The last evaluation batch that took it; `null` when none did or it was submitted. It may have run out. */
  readonly lease: {
    readonly batchId: string;
    readonly step: 'filter' | 'rating';
    readonly expiresAt: string;
  } | null;
  /** The earlier vacancy this one may repeat; `null` when none was found or the user said it is none. */
  readonly duplicateOf: DuplicateLink | null;
  /** The vacancy it is merged into; `null` unless `merged`. */
  readonly mergedInto: string | null;
  /** The user put the vacancy itself on the watch list. */
  readonly watched: boolean;
  readonly decisions: readonly { readonly at: string; readonly text: string }[];
  readonly history: readonly StatusChange[];
}

/**
 * How a vacancy relates to an earlier one of the same company, title and city: `doubtful` on another site with texts
 * too different to merge on their own (the user decides), `parallel` on the same site with both listed (two hires),
 * `reposted` on the same site after the earlier one went.
 */
export type DuplicateKind = 'doubtful' | 'parallel' | 'reposted';

export interface DuplicateLink {
  readonly vacancyId: string;
  /** Of the two texts, from 0 to 1. */
  readonly similarity: number;
  readonly kind: DuplicateKind;
}

/** What the user can do with a vacancy's status (`PATCH /api/vacancies/{id}/status`). */
export type StatusDecision =
  | { readonly status: 'shortlisted' }
  | { readonly status: 'rejected'; readonly reason: string }
  | { readonly status: 'applied' }
  | { readonly status: 'new' }
  | { readonly status: 'fetched' };

/**
 * The check of a CV file the agent recorded: what a parser reads of it and the words of the vacancy it lacks. No
 * score: no number, share or count of the words found.
 */
export interface CvCheck {
  /** `resume_matcher` parsed the file; `keywords` compared the words only. */
  readonly method: 'resume_matcher' | 'keywords';
  readonly file: string;
  readonly checkedAt: string;
  /** How much text a parser gets; `null` with `keywords`. */
  readonly extractability: 'full' | 'partial' | 'none' | null;
  /** What the parser lost, in the agent's words; empty with `keywords`. */
  readonly parseIssues: readonly string[];
  /** Words of the vacancy the CV as built does not use. */
  readonly gaps: readonly string[];
}
