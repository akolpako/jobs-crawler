import { isStoppedByUser, Launch, Run } from '../api/run';
import { SourceConfig } from '../api/source';
import type { Catalog } from '../i18n/en';
import { Formats } from '../i18n/i18n';
import { StatusKind } from '../shared/status-icon/status-icon';
import { timeWords } from './cooldown-words';
import { runResult, runStatus } from './launches';

/** A source with its last run, as Digest and the side of Collect show it. */
export interface SourceToday {
  readonly id: string;
  readonly name: string;
  readonly status: StatusKind;
  /** The word of the icon where the status's own would not say it, such as `Blocked`. */
  readonly label: string | undefined;
  /** How the last run stopped and when the source may run again; `null` for a healthy source. */
  readonly note: string | null;
  /** A zero is an empty cell. */
  readonly found: number | string;
  readonly fresh: number | string;
  readonly used: number;
  readonly limit: number;
}

/** The catalog and formats the rows are written in. */
export interface SourceWords {
  readonly t: Catalog;
  readonly f: Formats;
}

/** The enabled sources with an adapter, each with its last run among the starts given, newest first. */
export function sourcesToday(
  words: SourceWords,
  sources: readonly SourceConfig[],
  launches: readonly Launch[],
  now: Date,
): SourceToday[] {
  const runs = launches.flatMap((launch) => launch.runs);
  return sources
    .filter((source) => source.enabled && source.adapter)
    .map((source) =>
      sourceToday(
        words,
        source,
        runs.find((run) => run.source === source.id),
        now,
      ),
    );
}

/** A healthy source says nothing but its numbers; one that stopped says how and when it may run again. */
export function sourceToday(
  { t, f }: SourceWords,
  source: SourceConfig,
  last: Run | undefined,
  now: Date,
): SourceToday {
  const usage = {
    id: source.id,
    name: source.badge?.name ?? source.id,
    used: source.requestsToday,
    limit: source.limits.requestsPerDay,
  };
  if (!last) {
    return { ...usage, status: 'idle', label: undefined, note: null, found: '', fresh: '' };
  }
  const status = runStatus(last);
  const quiet = status === 'ok' || status === 'run';
  const blocked = last.marks.includes('blocked');
  const stopped =
    status === 'idle' && isStoppedByUser(last) ? t.collect.result.stoppedByUser : undefined;
  return {
    ...usage,
    status,
    label: blocked ? t.digest.marks.blocked : stopped,
    note: quiet ? null : (stopped ?? stoppedNote(t, last, nextRun(t, f, source, now))),
    found: last.counters.found || '',
    fresh: last.counters.new || '',
  };
}

/**
 * How the last run stopped and when the source may run again. A blocked search names its page; a block the server
 * gives no page for says only when to retry, and that it is blocked once nothing holds the source.
 */
function stoppedNote(t: Catalog, last: Run, next: string | null): string {
  if (!last.marks.includes('blocked')) {
    return t.digest.sourceNote(runResult(t.collect, last), next);
  }
  const page = last.refusal?.searchPage ?? null;
  if (page !== null) return t.digest.sourceNote(t.digest.blockedOnPage(page), next);
  return next === null ? t.digest.blocked : t.digest.retry(next);
}

/** When a held source may run again; `null` when it may run now. */
function nextRun(t: Catalog, f: Formats, source: SourceConfig, now: Date): string | null {
  const at = source.nextRunAt;
  if (at === null || Date.parse(at) <= now.getTime()) return null;
  const date = new Date(at);
  const words = timeWords(f, date, now);
  return date.toDateString() === now.toDateString() ? t.digest.after(words) : words;
}
