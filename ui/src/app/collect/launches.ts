import { isSkipped, Launch, Run, runMarkHint, runMarkWord } from '../api/run';
import type { Catalog } from '../i18n/en';
import { Formats } from '../i18n/i18n';
import { KvPair } from '../shared/kv/kv';
import { RunDay, RunRow } from '../shared/run-list/run-list';
import { StatusKind } from '../shared/status-icon/status-icon';

type Words = Catalog['collect'];

/** One start of the collector in the Runs list. */
export type LaunchRow = RunRow;

export type LaunchDay = RunDay;

/** A run of one source in the table of a start. */
export interface SourceRow {
  readonly id: string;
  readonly source: string;
  readonly status: StatusKind;
  readonly result: string;
  readonly found: number;
  readonly fresh: number;
  readonly titleRejected: number;
  readonly fetched: number;
  readonly closed: number;
  readonly requests: number;
}

/** `jobsch` reads as the name its adapter gives, such as `jobs.ch`. */
export type SourceNames = (source: string | null) => string;

export function launchStatus(launch: Launch): StatusKind {
  if (launch.status === 'running') return 'run';
  const runs = launch.runs.filter((run) => !isSkipped(run));
  if (runs.length === 0) return 'idle';
  if (runs.every((run) => run.status === 'failed')) return 'fail';
  const trouble = runs.some((run) => run.status === 'failed' || stoppedEarly(run));
  return trouble ? 'warn' : 'ok';
}

/** The catalog and formats a list of starts is written in. */
export interface LaunchWords {
  readonly w: Words;
  readonly f: Formats;
}

export function launchRow({ w, f }: LaunchWords, launch: Launch, names: SourceNames): LaunchRow {
  const status = launchStatus(launch);
  const trigger = w.triggers[launch.trigger] ?? launch.trigger;
  return {
    id: launch.launchId,
    status,
    statusText: w.status[status],
    title: `${f.time(new Date(launch.startedAt))}, ${trigger}${launch.dryRun ? w.dryRunSuffix : ''}`,
    summary: summary(w, launch, status, names),
    took:
      launch.finishedAt === null
        ? w.result.running
        : duration(w, launch.startedAt, launch.finishedAt),
  };
}

function summary(w: Words, launch: Launch, status: StatusKind, names: SourceNames): string {
  if (status === 'idle') {
    const reason = launch.runs.find((run) => run.errors.length > 0)?.errors[0];
    return reason ? w.skippedFor(reason) : w.result.skipped;
  }
  const fresh = sum(launch.runs, (run) => run.counters.new);
  const closed = sum(launch.runs, (run) => run.counters.closed);
  const parts = [launch.dryRun ? w.nothingSaved(fresh) : w.fresh(fresh)];
  for (const run of launch.runs) {
    const name = names(run.source);
    if (run.marks.includes('blocked')) parts.push(w.sourceBlocked(name));
    else if (run.marks.includes('throttled')) parts.push(w.sourceThrottled(name));
    else if (run.status === 'failed' && !isSkipped(run)) parts.push(w.sourceFailed(name));
    if (run.marks.includes('budget')) parts.push(w.sourceBudget(name));
  }
  if (launch.runs.some((run) => run.marks.includes('limit'))) parts.push(w.textLimit);
  if (closed > 0) parts.push(w.takenDown(closed));
  return parts.join(', ');
}

/** Starts grouped by the day they began, in the order given. */
export function launchDays(
  words: LaunchWords,
  launches: readonly Launch[],
  names: SourceNames,
  now: Date,
): LaunchDay[] {
  const days: { day: string; rows: LaunchRow[] }[] = [];
  for (const launch of launches) {
    const day = dayLabel(words, new Date(launch.startedAt), now);
    const last = days.at(-1);
    if (last?.day === day) last.rows.push(launchRow(words, launch, names));
    else days.push({ day, rows: [launchRow(words, launch, names)] });
  }
  return days;
}

export function dayLabel({ w, f }: LaunchWords, date: Date, now: Date): string {
  const days = Math.round((startOfDay(now) - startOfDay(date)) / 86_400_000);
  if (days === 0) return w.today;
  if (days === 1) return w.yesterday;
  return f.longDay(date);
}

export function sourceRows(w: Words, launch: Launch, names: SourceNames): SourceRow[] {
  return launch.runs.map((run) => ({
    id: run.id,
    source: names(run.source),
    status: runStatus(run),
    result: runResult(w, run),
    found: run.counters.found,
    fresh: run.counters.new,
    titleRejected: run.counters.titleRejected,
    fetched: run.counters.fetched,
    closed: run.counters.closed,
    requests: run.counters.requests,
  }));
}

export function runStatus(run: Run): StatusKind {
  if (run.status === 'running') return 'run';
  if (isSkipped(run)) return 'idle';
  if (run.status === 'failed') return 'fail';
  return stoppedEarly(run) ? 'warn' : 'ok';
}

/** The site refused, showed its check every time or the budget ran out: the run did not get through. */
function stoppedEarly(run: Run): boolean {
  return (
    run.marks.includes('blocked') || run.marks.includes('throttled') || run.marks.includes('budget')
  );
}

export function runResult(w: Words, run: Run): string {
  if (run.status === 'running') return w.result.running;
  if (isSkipped(run)) return w.result.skipped;
  if (run.marks.includes('blocked') || run.marks.includes('throttled')) return w.result.stopped;
  if (run.status === 'failed') return w.result.failed;
  return run.dryRun ? w.result.dryRun : w.result.ok;
}

/** Marks of runs in words with what they mean; the key of each in its tooltip. */
export function markPairs(
  words: Catalog['shared']['runMarks'],
  marks: readonly string[],
): KvPair[] {
  return marks.map((mark) => ({
    label: runMarkWord(words, mark),
    value: runMarkHint(words, mark),
    hint: mark,
  }));
}

/** The marks of all runs of a start with what they mean. */
export function launchMarks(words: Catalog['shared']['runMarks'], launch: Launch): KvPair[] {
  return markPairs(words, [...new Set(launch.runs.flatMap((run) => run.marks))]);
}

/** Errors of all runs, each with the source it came from. */
export function launchErrors(launch: Launch, names: SourceNames): string[] {
  return launch.runs.flatMap((run) => run.errors.map((error) => `${names(run.source)}: ${error}`));
}

export function duration(w: Words, from: string, to: string): string {
  const seconds = Math.max(0, Math.round((Date.parse(to) - Date.parse(from)) / 1000));
  return seconds < 60 ? w.seconds(seconds) : w.minutes(Math.round(seconds / 60));
}

export function sum(runs: readonly Run[], count: (run: Run) => number): number {
  return runs.reduce((total, run) => total + count(run), 0);
}

function startOfDay(date: Date): number {
  return new Date(date.getFullYear(), date.getMonth(), date.getDate()).getTime();
}
