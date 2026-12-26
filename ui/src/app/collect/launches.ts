import { isSkipped, isStoppedByUser, Launch, Run, runMarkHint, runMarkWord } from '../api/run';
import { SourceConfig } from '../api/source';
import type { Catalog } from '../i18n/en';
import { Formats } from '../i18n/i18n';
import type { AttentionItem } from '../digest/attention/attention';
import { KvPair } from '../shared/kv/kv';
import { RunDay, RunRow } from '../shared/run-list/run-list';
import { StatusKind } from '../shared/status-icon/status-icon';
import { cardCheckProblem } from './card-check';
import { pauseWords } from './cooldown-words';

type Words = Catalog['collect'];

/** One start of the collector in the Runs list. */
export type LaunchRow = RunRow;

export type LaunchDay = RunDay;

/** A run of one source in the table of a start. */
export interface SourceRow {
  readonly id: string;
  readonly source: string;
  /** `null` for the total. */
  readonly status: StatusKind | null;
  readonly result: string;
  /** Says that the search brought nothing new; empty when it did or did not get through. */
  readonly known: string;
  readonly found: number | '';
  readonly fresh: number | '';
  readonly titleRejected: number | '';
  readonly merged: number | '';
  readonly fetched: number | '';
  readonly requests: number | '';
  /** Its requests can be read: the run is going or sent some. */
  readonly opens: boolean;
}

/** `jobsch` reads as the name its adapter gives, such as `jobs.ch`. */
export type SourceNames = (source: string | null) => string;

export function launchStatus(launch: Launch): StatusKind {
  if (launch.status === 'running') return 'run';
  const runs = launch.runs.filter((run) => !isSkipped(run));
  if (runs.length > 0 && runs.every((run) => run.status === 'failed')) return 'fail';
  if (runs.some((run) => run.status === 'failed' || stoppedEarly(run))) return 'warn';
  // A stop by the user is neither a success nor a problem: a source it kept from its first request is skipped too.
  return runs.length === 0 || launch.runs.some(isStoppedByUser) ? 'idle' : 'ok';
}

/** The catalog and formats a list of starts is written in. */
export interface LaunchWords {
  readonly w: Words;
  readonly f: Formats;
  /** The display names of the model providers. */
  readonly providers: Catalog['settings']['ai']['providers'];
}

export function launchRow(
  words: LaunchWords,
  launch: Launch,
  names: SourceNames,
  now: Date,
): LaunchRow {
  const { w, f } = words;
  const status = launchStatus(launch);
  const stopped = launch.status !== 'running' && launch.runs.some(isStoppedByUser);
  const paused = status === 'idle' && !stopped ? pausedSummary(words, launch, names, now) : null;
  const trigger = w.triggers[launch.trigger] ?? launch.trigger;
  return {
    id: launch.launchId,
    status,
    statusText: stopped && status === 'idle' ? w.result.stoppedByUser : w.status[status],
    title: `${f.time(new Date(launch.startedAt))}, ${trigger}${launch.dryRun ? w.dryRunSuffix : ''}`,
    summary: stopped
      ? stoppedSummary(w, launch, status, names)
      : (paused ?? summary(w, launch, status, names)),
    ...(paused === null && !stopped ? {} : { wraps: true }),
    took:
      launch.finishedAt === null
        ? w.result.running
        : duration(w, launch.startedAt, launch.finishedAt),
  };
}

/** That the user stopped the start, and what it brought in before, when that is anything. */
function stoppedSummary(w: Words, launch: Launch, status: StatusKind, names: SourceNames): string {
  const stopped = w.result.stoppedByUser;
  if (status !== 'idle') return `${stopped} · ${summary(w, launch, status, names)}`;
  const fresh = sum(launch.runs, (run) => run.counters.new);
  if (fresh === 0) return stopped;
  return `${stopped} · ${launch.dryRun ? w.wouldBeNew(fresh) : w.fresh(fresh)}`;
}

/** Why a start sent nothing, when that is the pause of a source; `null` for another reason. */
function pausedSummary(
  words: LaunchWords,
  launch: Launch,
  names: SourceNames,
  now: Date,
): string | null {
  for (const run of launch.runs) {
    if (run.pause) return pauseWords(words, names(run.source), run.pause, now);
  }
  return null;
}

/** What came of a start in a few words: its new vacancies, or why it sent nothing; the problems are in its pane. */
function summary(w: Words, launch: Launch, status: StatusKind, names: SourceNames): string {
  if (status === 'idle') {
    return launch.runs.find((run) => run.errors.length > 0)?.errors[0] ?? w.result.skipped;
  }
  const fresh = sum(launch.runs, (run) => run.counters.new);
  const found = sum(launch.runs, (run) => run.counters.found);
  if (status === 'ok' && nothingNew(found, fresh)) return w.allKnown(found);
  if (launch.dryRun) return w.wouldBeNew(fresh);
  if (fresh > 0 || status === 'ok' || status === 'run') return w.fresh(fresh);
  const trouble = launch.runs.find((run) => runStatus(run) === 'fail' || runStatus(run) === 'warn');
  return trouble ? troubleWords(w, trouble, names(trouble.source)) : w.fresh(fresh);
}

/** Cards were found and none was new: each had been seen before. */
function nothingNew(found: number, fresh: number): boolean {
  return found > 0 && fresh === 0;
}

function troubleWords(w: Words, run: Run, name: string): string {
  if (run.marks.includes('blocked')) return w.sourceBlocked(name);
  if (run.marks.includes('throttled')) return w.sourceThrottled(name);
  if (run.status === 'failed') return w.sourceFailed(name);
  return w.sourceBudget(name);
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
    if (last?.day === day) last.rows.push(launchRow(words, launch, names, now));
    else days.push({ day, rows: [launchRow(words, launch, names, now)] });
  }
  return days;
}

export function dayLabel({ w, f }: Pick<LaunchWords, 'w' | 'f'>, date: Date, now: Date): string {
  const days = Math.round((startOfDay(now) - startOfDay(date)) / 86_400_000);
  if (days === 0) return w.today;
  if (days === 1) return w.yesterday;
  return f.longDay(date);
}

/**
 * The runs of a start by source, and their total when there are more than one. The zero of a finished run is shown.
 * A run that goes or was skipped has nothing to count yet or at all: its zeros are empty cells, as are those of the
 * total while a run goes.
 */
export function sourceRows(w: Words, launch: Launch, names: SourceNames): SourceRow[] {
  const rows = launch.runs.map((run) => sourceRow(w, run, names));
  if (launch.runs.length < 2) return rows;
  const counted = launch.runs.every((run) => run.status !== 'running');
  const total = (count: (run: Run) => number) => cell(sum(launch.runs, count), counted);
  return [
    ...rows,
    {
      id: 'total',
      source: w.runs.total,
      status: null,
      result: '',
      known: '',
      found: total((run) => run.counters.found),
      fresh: total((run) => run.counters.new),
      titleRejected: total((run) => run.counters.titleRejected),
      merged: total((run) => run.counters.merged),
      fetched: total((run) => run.counters.fetched),
      requests: total((run) => run.counters.requests),
      opens: false,
    },
  ];
}

function sourceRow(w: Words, run: Run, names: SourceNames): SourceRow {
  const counted = run.status !== 'running' && !isSkipped(run);
  const { found, new: fresh } = run.counters;
  return {
    id: run.id,
    source: names(run.source),
    status: runStatus(run),
    result: runResult(w, run),
    known: runStatus(run) === 'ok' && nothingNew(found, fresh) ? w.allKnown(found) : '',
    found: cell(run.counters.found, counted),
    fresh: cell(run.counters.new, counted),
    titleRejected: cell(run.counters.titleRejected, counted),
    merged: cell(run.counters.merged, counted),
    fetched: cell(run.counters.fetched, counted),
    requests: cell(run.counters.requests, counted),
    opens: run.status === 'running' || run.counters.requests > 0,
  };
}

/** `counted`: a zero is a count, not the lack of one. */
function cell(n: number, counted: boolean): number | '' {
  return counted || n ? n : '';
}

export function runStatus(run: Run): StatusKind {
  if (run.status === 'running') return 'run';
  if (isSkipped(run)) return 'idle';
  if (run.status === 'failed') return 'fail';
  if (stoppedEarly(run)) return 'warn';
  return isStoppedByUser(run) ? 'idle' : 'ok';
}

/** The site refused, showed its check every time or the budget ran out: the run did not get through. */
function stoppedEarly(run: Run): boolean {
  return (
    run.marks.includes('blocked') || run.marks.includes('throttled') || run.marks.includes('budget')
  );
}

export function runResult(w: Words, run: Run): string {
  if (run.status === 'running') return w.result.running;
  // Before the skip: a source stopped before its first request is marked as skipped too.
  if (runStatus(run) === 'idle' && isStoppedByUser(run)) return w.result.stoppedByUser;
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

/**
 * What went wrong or is worth knowing about each run of a start, one sentence each with the button named after the
 * fix; a run that went as it should says nothing.
 */
export function launchProblems(
  words: LaunchWords,
  launch: Launch,
  names: SourceNames,
  now: Date,
  sources: readonly SourceConfig[],
): AttentionItem[] {
  return launch.runs.flatMap((run) => {
    const name = names(run.source);
    if (isSkipped(run)) return isStoppedByUser(run) ? [] : skipProblem(words, run, name, now);
    const source = sources.find((each) => each.id === run.source);
    return [...runProblems(words.w, run, name, source), ...cardCheckProblem(words, run, name)];
  });
}

/** Why a run sent nothing: the pause of its source, else what the server wrote down. */
function skipProblem(words: LaunchWords, run: Run, name: string, now: Date): AttentionItem[] {
  const { labels, problems } = words.w.runs;
  const reason = run.errors[0];
  if (run.pause) {
    return [{ status: 'idle', label: labels.idle, text: pauseWords(words, name, run.pause, now) }];
  }
  return reason
    ? [{ status: 'idle', label: labels.idle, text: problems.skipped(name, reason) }]
    : [];
}

function runProblems(
  w: Words,
  run: Run,
  name: string,
  source: SourceConfig | undefined,
): AttentionItem[] {
  const p = w.runs.problems;
  const fix = w.runs.fixes;
  const settings = { fix: fix.sourceSettings, link: '/settings/sources' };
  const code = refusedWith(run);
  if (run.marks.includes('blocked')) {
    return [
      { status: 'warn', label: w.runs.labels.blocked, text: p.blocked(name, code), ...settings },
    ];
  }
  if (run.marks.includes('throttled')) {
    return [{ status: 'warn', text: p.throttled(name, code), ...settings }];
  }
  if (run.status === 'failed') {
    // A card check writes its errors before the texts are read: what failed the run stands after them.
    const cause = run.cardCheck ? run.errors.at(-1) : run.errors[0];
    return [
      {
        status: 'fail',
        text: p.failed(name, cause ?? null),
        fix: fix.collectAgain,
        act: 'collect',
      },
    ];
  }
  const items: AttentionItem[] = [];
  if (run.marks.includes('budget'))
    items.push({ status: 'warn', text: p.budget(name), ...settings });
  if (run.marks.includes('empty')) items.push({ status: 'warn', text: p.empty(name), ...settings });
  // Texts left waiting are what a stop by the user means: nothing to tell them about.
  if (source && run.status !== 'running' && !isStoppedByUser(run)) {
    items.push(...waitingProblem(w, source, name));
  }
  return items;
}

/**
 * The texts that wait at the source now, only when they are more than one run loads: the user can then raise the limit
 * or narrow the search. A limit a run reached without that asks nothing of the user.
 */
function waitingProblem(w: Words, source: SourceConfig, name: string): AttentionItem[] {
  const { textsWaiting, limits } = source;
  if (textsWaiting <= limits.textsPerRun) return [];
  return [
    {
      status: 'info',
      label: w.runs.labels.info,
      text: w.runs.problems.textsWaiting(name, textsWaiting, limits.textsPerRun),
      fix: w.runs.fixes.sourceSettings,
      link: '/settings/sources',
      queryParams: { card: source.id },
    },
  ];
}

/** The HTTP status of the answer that refused the run, such as `999`; `null` when it is not known. */
function refusedWith(run: Run): string | null {
  const status = run.refusal?.status ?? null;
  return status === null ? null : String(status);
}

export function duration(w: Words, from: string, to: string): string {
  const seconds = Math.max(0, Math.round((Date.parse(to) - Date.parse(from)) / 1000));
  return seconds < 60 ? w.seconds(seconds) : w.minutes(Math.round(seconds / 60));
}

/** A wait in full, unlike the rounded `duration` of a run: `2 min 35 s`, `2 min`, `35 s`. */
export function waitLength(w: Words, seconds: number): string {
  if (seconds < 60) return w.seconds(seconds);
  const minutes = w.minutes(Math.floor(seconds / 60));
  return seconds % 60 === 0 ? minutes : `${minutes} ${w.seconds(seconds % 60)}`;
}

export function sum(runs: readonly Run[], count: (run: Run) => number): number {
  return runs.reduce((total, run) => total + count(run), 0);
}

function startOfDay(date: Date): number {
  return new Date(date.getFullYear(), date.getMonth(), date.getDate()).getTime();
}

/** When the newest ended run of the starts ended; 0 when none has. */
export function latestEnd(launches: readonly Launch[]): number {
  const ends = launches.flatMap((launch) => launch.runs).map((run) => run.finishedAt);
  return Math.max(0, ...ends.filter((end) => end !== null).map((end) => Date.parse(end)));
}
