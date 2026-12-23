import type { Catalog } from '../i18n/en';
import { keyLabel } from '../shared/key-label';
import { Narrows, Schemas } from './schemas';

export type RunCounters = Schemas['RunCountersBody'];
export type Run = Schemas['RunResponse'];
export type CollectRequest = Schemas['CollectRequest'];
export type CollectResponse = Schemas['CollectResponse'];

/** One start of the collector with the runs of its sources (`GET /api/runs?stage=collect`). */
export type Launch = Schemas['LaunchResponse'];

type RunsPage = Schemas['PageResponseObject'];

/** A page of `GET /api/runs` with `stage=collect`: the starts of the collector. */
export type LaunchPage = Narrows<
  Omit<RunsPage, 'items'> & { readonly items: readonly Launch[] },
  RunsPage
>;

/** A page of `GET /api/runs` with `stage=filter` or `rating`: the records of the stage. */
export type RunPage = Narrows<
  Omit<RunsPage, 'items'> & { readonly items: readonly Run[] },
  RunsPage
>;

/** The requests of a collect run, a page of them, and its next attempt (`GET /api/runs/{id}/requests`). */
export type RunRequests = Schemas['RunRequestsResponse'];
export type RunRequest = Schemas['RunRequestBody'];
export type RunNextAttempt = Schemas['RunNextAttemptBody'];

/** A run that sent no request: held off by the interval, out of budget, without adapter or never started. */
export function isSkipped(run: Run): boolean {
  return run.marks.includes('skipped');
}

/** A run the user stopped; what it had found stays. */
export function isStoppedByUser(run: Run): boolean {
  return run.marks.includes('stopped');
}

/** Why a collect run sent nothing: its source was paused; a run skipped for another reason has none. */
export type RunPause = Schemas['RunPauseBody'];

export type RunMark = Schemas['RunMark'];
export type CardCheck = NonNullable<Run['cardCheck']>;
export type CardCheckOutcome = NonNullable<CardCheck['outcome']>;

/** The mark of a run in words of the catalog; the key in words for a mark the catalog does not know. */
export function runMarkWord(words: Catalog['shared']['runMarks'], mark: string): string {
  return (words.words as Readonly<Record<string, string>>)[mark] ?? keyLabel(mark);
}

/** What the mark of a run means, for a hint in the journal; empty for a mark the catalog does not know. */
export function runMarkHint(words: Catalog['shared']['runMarks'], mark: string): string {
  return (words.hints as Readonly<Record<string, string>>)[mark] ?? '';
}

/** A vacancy the built-in evaluation passes over after a run gave up on it (`GET /api/evaluation/skipped`). */
export type SkippedVacancy = Schemas['SkippedVacancyResponse'];
