import { Narrows, Schemas } from './schemas';

export type RunCounters = Schemas['RunCountersBody'];
export type Run = Schemas['RunResponse'];
export type CollectRequest = Schemas['CollectRequest'];
export type CollectResponse = Schemas['CollectResponse'];

/** One start of the collector with the runs of its sources (`GET /api/runs?stage=collect`). */
export type Launch = Schemas['LaunchResponse'];

type RunsPage = Schemas['PageResponseObject'];

/** A page of `GET /api/runs` with `stage=collect`: the starts of the collector. */
export type LaunchPage = Narrows<Omit<RunsPage, 'items'> & { readonly items: readonly Launch[] }, RunsPage>;

/** A page of `GET /api/runs` with `stage=filter` or `rating`: the records of the stage. */
export type RunPage = Narrows<Omit<RunsPage, 'items'> & { readonly items: readonly Run[] }, RunsPage>;

/** A run that sent no request: held off by the interval, out of budget, without adapter or never started. */
export function isSkipped(run: Run): boolean {
  return run.marks.includes('skipped');
}

/** The marks of a run in words; the key itself stays in the tooltip. */
export const RUN_MARK_WORDS: Readonly<Record<string, string>> = {
  limit: 'Text budget ran out',
  page_cap: 'Page budget reached',
  blocked: 'Blocked by the site',
  skipped: 'Sent no request',
  budget: 'Daily budget spent',
  empty: 'Found nothing',
} satisfies Record<Schemas['RunMark'], string>;

/** What the marks of a run mean, for a hint in the journal. */
export const RUN_MARK_HINTS: Readonly<Record<string, string>> = {
  limit: 'The text budget of the run ran out; the next run fetches the rest.',
  page_cap: 'A query reached its page budget before the last page.',
  blocked: 'The source refused the requests.',
  skipped: 'The run sent no request and does not hold off the next one.',
  budget: 'The daily request budget of the source is spent; it waits until tomorrow.',
  empty:
    'The searches found nothing where the last ones found vacancies; the site may have changed.',
} satisfies Record<Schemas['RunMark'], string>;
