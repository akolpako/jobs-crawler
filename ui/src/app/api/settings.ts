export interface TitleRules {
  readonly pass: readonly string[];
  readonly fail: readonly string[];
  readonly overrides: readonly string[];
}

export interface Settings {
  readonly titleRules: TitleRules;
  /** Legal suffixes dropped from company names before they are compared, such as `AG`. */
  readonly companySuffixes: readonly string[];
  /** After the criteria change, vacancies posted at most this many days ago are evaluated again. */
  readonly reevaluateDays: number;
  /** From above 0 to 1: the containment of one text in another from which two postings make a strong pair. */
  readonly dedupThreshold: number;
  /** Words of a title that say its level; two titles with different ones are two vacancies. Not edited in the UI. */
  readonly dedupLevelWords: readonly string[];
  /** What a text writes before the employer's number of the vacancy, such as `Job ID`. Not edited in the UI. */
  readonly dedupReferenceLabels: readonly string[];
  /** When collections start on their own. */
  readonly schedule: Schedule;
  /** The version read; a save sends it back and gets a 409 when someone saved in between. */
  readonly version: number;
}

export interface Schedule {
  readonly enabled: boolean;
  /** Spring cron, six fields with seconds first, such as `0 0 7 * * *`. */
  readonly cron: string;
  /** Time zone of `cron` and of the days of the pipeline, such as `Europe/Zurich`. */
  readonly zone: string;
}

/** How the vacancies of the titles a pass word let through ended. */
export interface TitleOutcomes {
  readonly green: number;
  readonly yellow: number;
  readonly red: number;
  /** Filtered out by a hard rule of the criteria. */
  readonly filtered: number;
  /** Neither rated in a band nor filtered by a hard rule: waiting, closed or of a blocked company. */
  readonly unrated: number;
}

export interface PassWordUse {
  readonly word: string;
  /** Stored titles that pass and have the word. */
  readonly passed: number;
  /** Of those, the titles no other pass word lets through. */
  readonly unique: number;
  readonly outcomes: TitleOutcomes;
}

export interface FailWordUse {
  readonly word: string;
  /** Stored titles with a pass word and no override that have the word. */
  readonly rejected: number;
  /** Of those, the titles without another fail word: they pass without this one. */
  readonly sole: number;
}

/** A stored title dropped only by its fail words. */
export interface NearPass {
  readonly id: string;
  readonly title: string;
  readonly passWords: readonly string[];
  readonly failWords: readonly string[];
}

/** What the saved title rules do to the stored titles (`GET /api/title-rules/audit`). */
export interface TitleAudit {
  readonly titles: number;
  readonly passing: number;
  readonly pass: readonly PassWordUse[];
  readonly fail: readonly FailWordUse[];
  readonly nearPasses: readonly NearPass[];
}

/** What rules not saved yet do to the stored titles, against the saved ones. */
export interface TitleRulesChange {
  /** Titles the saved rules drop and the changed ones let through: the next collection sends them back. */
  readonly returns: number;
  /** Titles the saved rules let through and the changed ones drop; their vacancies stay. */
  readonly rejects: number;
}
