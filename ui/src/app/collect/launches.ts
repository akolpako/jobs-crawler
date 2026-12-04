import { isSkipped, Launch, Run, runMarkHint, runMarkWord } from '../api/run';
import type { Catalog } from '../i18n/en';
import { KvPair } from '../shared/kv/kv';
import { RunDay, RunRow } from '../shared/run-list/run-list';
import { StatusKind } from '../shared/status-icon/status-icon';

/** Who started a collection, as the Runs list says it. */
const TRIGGERS: Readonly<Record<string, string>> = {
  schedule: 'schedule',
  manual: 'Collect now',
  startup: 'catch-up after a day without a run',
  agent: 'the agent',
};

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

const TIME = new Intl.DateTimeFormat('en-GB', {
  hour: '2-digit',
  minute: '2-digit',
  hourCycle: 'h23',
});
const DAY = new Intl.DateTimeFormat('en-GB', { weekday: 'long', day: 'numeric', month: 'long' });

/** `jobsch` reads as the name its adapter gives, such as `jobs.ch`. */
export type SourceNames = (source: string | null) => string;

export function launchStatus(launch: Launch): StatusKind {
  if (launch.status === 'running') return 'run';
  const runs = launch.runs.filter((run) => !isSkipped(run));
  if (runs.length === 0) return 'idle';
  if (runs.every((run) => run.status === 'failed')) return 'fail';
  const trouble = runs.some(
    (run) =>
      run.status === 'failed' || run.marks.includes('blocked') || run.marks.includes('budget'),
  );
  return trouble ? 'warn' : 'ok';
}

const STATUS_TEXT: Record<StatusKind, string> = {
  run: 'Running',
  idle: 'Skipped',
  fail: 'Failed',
  warn: 'Finished with a problem',
  ok: 'Succeeded',
};

export function launchRow(launch: Launch, names: SourceNames): LaunchRow {
  const status = launchStatus(launch);
  const trigger = TRIGGERS[launch.trigger] ?? launch.trigger;
  return {
    id: launch.launchId,
    status,
    statusText: STATUS_TEXT[status],
    title: `${TIME.format(new Date(launch.startedAt))}, ${trigger}${launch.dryRun ? ', dry run' : ''}`,
    summary: summary(launch, status, names),
    took: launch.finishedAt === null ? 'running' : duration(launch.startedAt, launch.finishedAt),
  };
}

function summary(launch: Launch, status: StatusKind, names: SourceNames): string {
  if (status === 'idle') {
    const reason = launch.runs.find((run) => run.errors.length > 0)?.errors[0];
    return reason ? `skipped: ${reason}` : 'skipped';
  }
  const fresh = sum(launch.runs, (run) => run.counters.new);
  const closed = sum(launch.runs, (run) => run.counters.closed);
  const parts = [launch.dryRun ? `nothing saved, ${fresh} would be new` : `${fresh} new`];
  for (const run of launch.runs) {
    const name = names(run.source);
    if (run.marks.includes('blocked')) parts.push(`${name} blocked`);
    else if (run.status === 'failed' && !isSkipped(run)) parts.push(`${name} failed`);
    if (run.marks.includes('budget')) parts.push(`${name} out of budget`);
  }
  if (launch.runs.some((run) => run.marks.includes('limit'))) parts.push('text limit reached');
  if (closed > 0) parts.push(`${closed} taken down`);
  return parts.join(', ');
}

/** Starts grouped by the day they began, in the order given. */
export function launchDays(
  launches: readonly Launch[],
  names: SourceNames,
  now: Date,
): LaunchDay[] {
  const days: { day: string; rows: LaunchRow[] }[] = [];
  for (const launch of launches) {
    const day = dayLabel(new Date(launch.startedAt), now);
    const last = days.at(-1);
    if (last?.day === day) last.rows.push(launchRow(launch, names));
    else days.push({ day, rows: [launchRow(launch, names)] });
  }
  return days;
}

export function dayLabel(date: Date, now: Date): string {
  const days = Math.round((startOfDay(now) - startOfDay(date)) / 86_400_000);
  if (days === 0) return 'Today';
  if (days === 1) return 'Yesterday';
  return DAY.format(date);
}

export function sourceRows(launch: Launch, names: SourceNames): SourceRow[] {
  return launch.runs.map((run) => ({
    id: run.id,
    source: names(run.source),
    status: runStatus(run),
    result: runResult(run),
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
  return run.marks.includes('blocked') || run.marks.includes('budget') ? 'warn' : 'ok';
}

export function runResult(run: Run): string {
  if (run.status === 'running') return 'running';
  if (isSkipped(run)) return 'skipped';
  if (run.marks.includes('blocked')) return 'stopped';
  if (run.status === 'failed') return 'failed';
  return run.dryRun ? 'dry run' : 'ok';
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

export function duration(from: string, to: string): string {
  const seconds = Math.max(0, Math.round((Date.parse(to) - Date.parse(from)) / 1000));
  return seconds < 60 ? `${seconds} s` : `${Math.round(seconds / 60)} min`;
}

export function sum(runs: readonly Run[], count: (run: Run) => number): number {
  return runs.reduce((total, run) => total + count(run), 0);
}

function startOfDay(date: Date): number {
  return new Date(date.getFullYear(), date.getMonth(), date.getDate()).getTime();
}
