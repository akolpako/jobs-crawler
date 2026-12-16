import { isSkipped, Run } from '../api/run';
import type { Catalog } from '../i18n/en';
import { Formats } from '../i18n/i18n';
import { pauseWords } from './cooldown-words';
import { SourceNames } from './launches';

/** What came of a start, shown under its form. */
export interface CollectMessage {
  readonly kind: 'ok' | 'warn' | 'error';
  readonly text: string;
  /** The sources that sent no request. */
  readonly skipped: readonly SkippedStart[];
}

/** A source that was not started, and how to start it all the same. */
export interface SkippedStart {
  readonly runId: string;
  /** The source by its name, why it did not start and, for a pause, from when it can. */
  readonly text: string;
  /** The start its pause refused, for "Start anyway"; `null` when a start would be refused again. */
  readonly again: {
    readonly source: string;
    readonly name: string;
    readonly dryRun: boolean;
  } | null;
}

/** Says how many of the new runs started and why the others were skipped. */
export function collectMessage(
  { t, f }: { readonly t: Catalog; readonly f: Formats },
  runs: readonly Run[],
  names: SourceNames,
  now: Date,
): CollectMessage {
  const w = t.collect.runs;
  const skipped = runs.filter(isSkipped).map((run): SkippedStart => {
    const name = names(run.source);
    const { id: runId, source, dryRun, pause } = run;
    return pause
      ? {
          runId,
          text: pauseWords({ w: t.collect, f }, name, pause, now),
          again: source === null ? null : { source, name, dryRun },
        }
      : { runId, text: `${name}: ${skipReason(t, run)}`, again: null };
  });
  const started = runs.length - skipped.length;
  if (started === 0) return { kind: 'warn', text: w.nothingStarted, skipped };
  const startedText = w.startedRuns(started);
  const text =
    skipped.length === 0 ? w.started(startedText) : w.startedSkipped(startedText, skipped.length);
  return { kind: 'ok', text, skipped };
}

function skipReason(t: Catalog, run: Run): string {
  if (run.marks.includes('budget')) return t.shared.runMarks.hints.budget;
  return run.errors[0] ?? t.collect.runs.nothingToRequest;
}
