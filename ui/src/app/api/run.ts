export interface RunCounters {
  readonly found: number;
  /** Cards not seen before. */
  readonly new: number;
  readonly titleRejected: number;
  readonly saved: number;
  readonly fetched: number;
  /** Requests sent to the source, retries included. */
  readonly requests: number;
  /** Collect runs: vacancies the employer took down. */
  readonly closed: number;
  /** Evaluation runs: vacancies handed out to the agent. */
  readonly taken: number;
  /** Evaluation runs: vacancies whose verdict was accepted. */
  readonly submitted: number;
}

export interface Run {
  readonly id: string;
  readonly stage: string;
  readonly source: string | null;
  readonly dryRun: boolean;
  /** The start of the collector a collect run belongs to; `null` for evaluation and old runs. */
  readonly launchId: string | null;
  /** `schedule`, `manual`, `startup` or `agent`; `null` for evaluation runs. */
  readonly trigger: string | null;
  /** `running`, `ok` or `failed`. A skipped run is `failed` or `ok` with the mark `skipped`. */
  readonly status: string;
  readonly counters: RunCounters;
  readonly marks: readonly string[];
  readonly errors: readonly string[];
  readonly startedAt: string;
  /** `null` while running. */
  readonly finishedAt: string | null;
}

export interface CollectRequest {
  /** `null` to collect every enabled source. */
  readonly source: string | null;
  readonly dryRun: boolean;
}

export interface CollectResponse {
  readonly runIds: readonly string[];
}

/** One start of the collector with the runs of its sources (`GET /api/runs?stage=collect`). */
export interface Launch {
  readonly launchId: string;
  /** `schedule`, `manual`, `startup` or `agent`. */
  readonly trigger: string;
  /** `running` while a run is, else `failed` when a run failed, else `ok`. */
  readonly status: string;
  readonly dryRun: boolean;
  readonly startedAt: string;
  /** `null` while a run is in progress. */
  readonly finishedAt: string | null;
  /** Ordered by source. */
  readonly runs: readonly Run[];
}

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
};

/** What the marks of a run mean, for a hint in the journal. */
export const RUN_MARK_HINTS: Readonly<Record<string, string>> = {
  limit: 'The text budget of the run ran out; the next run fetches the rest.',
  page_cap: 'A query reached its page budget before the last page.',
  blocked: 'The source refused the requests.',
  skipped: 'The run sent no request and does not hold off the next one.',
  budget: 'The daily request budget of the source is spent; it waits until tomorrow.',
  empty:
    'The searches found nothing where the last ones found vacancies; the site may have changed.',
};
