import { usd } from '../api/money';
import { duration } from '../collect/launches';
import { Run } from '../api/run';
import type { Catalog } from '../i18n/en';
import { Formats } from '../i18n/i18n';
import { KvPair } from '../shared/kv/kv';
import { PillTone } from '../shared/pill/pill';

/** What only a run of the built-in evaluation carries. */
export type BuiltInRun = NonNullable<Run['builtIn']>;

/** Why the run ended in words; `running` or `stopping…` while it goes. */
export function endWords(t: Catalog, run: Run, builtIn: BuiltInRun): string {
  if (run.status === 'running') {
    return builtIn.stopRequested ? t.evaluate.runs.stopping : t.evaluate.runs.running;
  }
  const reason = builtIn.stopReason;
  return (reason ? t.pipeline.builtIn.reasons[reason] : undefined) ?? t.pipeline.builtIn.failedRun;
}

/** `limit` and `stopped` as tags at the right of a row and after the reason. */
export function builtInMarks(
  t: Catalog,
  run: Run,
): { readonly text: string; readonly tone: PillTone }[] {
  return run.marks
    .filter((mark): mark is 'limit' | 'stopped' => mark === 'limit' || mark === 'stopped')
    .map((mark) => ({
      text: t.evaluate.runs.markTags[mark],
      tone: mark === 'limit' ? 'warn' : 'neutral',
    }));
}

/** Reasons that end a run as planned: its row and pane say nothing about the end. */
const PLAIN_ENDS: ReadonlySet<string> = new Set(['done']);
/** Reasons that end a run early without a fault: the pane says them as the end. */
const FAILURES: ReadonlySet<string> = new Set([
  'key_rejected',
  'billing',
  'rejected_request',
  'rate_limited',
  'unavailable',
  'model_unavailable',
  'interrupted',
  'fault',
]);

/** The line under the title: `12 evaluated · $0.37`, or a failed run's short reason, `Stopped: API key rejected`. */
export function builtInSummary(t: Catalog, run: Run, builtIn: BuiltInRun): string {
  const w = t.evaluate.runs;
  if (run.status === 'failed') {
    const reason = builtIn.stopReason ?? '';
    return w.stoppedShort[reason] ?? w.status.fail;
  }
  const parts = [
    builtIn.evaluated > 0 ? w.evaluatedCount(builtIn.evaluated) : null,
    builtIn.refused.length > 0 ? w.skippedCount(builtIn.refused.length) : null,
    builtIn.costUsd ? usd(builtIn.costUsd) : null,
  ].filter((part) => part !== null);
  return parts.length > 0 ? parts.join(' · ') : w.nothingEvaluated;
}

/** Who ran it with which models, why it ended when that is not the plain end, and how long it took. */
export function builtInFacts(t: Catalog, run: Run, builtIn: BuiltInRun): KvPair[] {
  const w = t.evaluate.runs;
  const reason = builtIn.stopReason ?? '';
  const ended =
    run.status !== 'running' && !PLAIN_ENDS.has(reason) && !FAILURES.has(reason)
      ? [{ label: w.ended, value: endWords(t, run, builtIn) }]
      : [];
  return [
    { label: w.by, value: w.byBuiltIn(t.settings.ai.providers[builtIn.provider]) },
    { label: w.models, value: modelsWords(t, run, builtIn) },
    ...ended,
    ...(run.finishedAt
      ? [{ label: w.duration, value: duration(t.collect, run.startedAt, run.finishedAt) }]
      : []),
  ];
}

/**
 * How the models were chosen and what each does; a second choice of the tier names the model it stood in for, as the
 * run recorded it. A run recorded before the server kept that name says nothing about it.
 */
function modelsWords(t: Catalog, run: Run, builtIn: BuiltInRun): string {
  const w = t.evaluate.runs;
  const how =
    builtIn.mode === 'manual'
      ? w.manual
      : w.automatic(builtIn.tier ? t.settings.ai.tiers[builtIn.tier] : '');
  const { small, large } = builtIn;
  if (small === null || large === null) {
    return `${how}: ${run.status === 'running' ? w.notChosen : w.noModel}`;
  }
  const smallLine = builtIn.smallInsteadOf
    ? `${w.smallDoes(small)} (${w.instead(builtIn.smallInsteadOf)})`
    : w.smallDoes(small);
  const largeLine = builtIn.largeInsteadOf
    ? `${w.largeDoes(large)} (${w.instead(builtIn.largeInsteadOf)})`
    : w.largeDoes(large);
  return `${how}. ${smallLine}; ${largeLine}`;
}

/** The steps that took something; a batch that was not judged went back to the queue. */
export function builtInSteps(t: Catalog, builtIn: BuiltInRun): KvPair[] {
  const w = t.evaluate.runs;
  const filtered = builtIn.passed + builtIn.filtered;
  const rated = builtIn.rated + builtIn.ratingRejected;
  const steps: KvPair[] = [];
  if (filtered > 0) {
    steps.push({
      label: t.evaluate.steps.filter,
      value: w.takenLine(filtered, w.passedParts(builtIn.passed, builtIn.filtered)),
    });
  }
  if (builtIn.places > 0) steps.push({ label: w.places, value: w.placesLine(builtIn.places) });
  if (rated > 0) {
    steps.push({
      label: t.evaluate.steps.rating,
      value: w.ratingLine(rated, builtIn.rated, builtIn.ratingRejected),
    });
  }
  if (builtIn.briefs + builtIn.briefsSkipped > 0) {
    steps.push({ label: w.briefs, value: w.briefsLine(builtIn.briefs, builtIn.briefsSkipped) });
  }
  if (builtIn.translated + builtIn.translationsSkipped > 0) {
    steps.push({
      label: w.translated,
      value: w.translatedLine(builtIn.translated, builtIn.translationsSkipped),
    });
  }
  return steps;
}

/** Tokens as the table shows them: `61.8k`, `402k`, `950`. */
export function tokens(f: Formats, n: number): string {
  if (n < 1000) return f.number(n);
  const thousands = n / 1000;
  return `${f.number(Number(thousands.toFixed(thousands >= 100 ? 0 : 1)))}k`;
}
