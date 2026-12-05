import { usd } from '../api/money';
import { duration } from '../collect/launches';
import { Run } from '../api/run';
import type { Catalog } from '../i18n/en';
import { Formats } from '../i18n/i18n';
import { KvPair } from '../shared/kv/kv';
import { PillTone } from '../shared/pill/pill';

/** What only a run of the built-in evaluation carries. */
export type BuiltInRun = NonNullable<Run['builtIn']>;

/** The models a tier prefers now, to name what a second choice stood in for. */
export interface Preferred {
  readonly small: string | null;
  readonly large: string | null;
}

const NO_PREFERRED: Preferred = { small: null, large: null };

/** The vacancies a run evaluated: taken by the filter and by the rating. */
export function evaluatedCount(builtIn: BuiltInRun): number {
  return builtIn.passed + builtIn.filtered + builtIn.rated + builtIn.ratingRejected;
}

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

/** The line under the title: "19 evaluated · $0.37 · Done: nothing left in the queues". */
export function builtInSummary(t: Catalog, run: Run, builtIn: BuiltInRun): string {
  return t.evaluate.runs.builtInSummary(
    evaluatedCount(builtIn),
    usd(builtIn.costUsd),
    endWords(t, run, builtIn),
  );
}

/** Provider, models and how they were chosen, the limits and why the run ended. */
export function builtInFacts(
  t: Catalog,
  run: Run,
  builtIn: BuiltInRun,
  preferred: Preferred = NO_PREFERRED,
): KvPair[] {
  const w = t.evaluate.runs;
  const cost = builtIn.limits.costUsd;
  return [
    { label: w.provider, value: t.settings.ai.providers[builtIn.provider] },
    { label: w.models, value: modelsWords(t, run, builtIn, preferred) },
    {
      label: w.limits,
      value: w.limitsValue(builtIn.limits.vacanciesPerStage, cost > 0 ? usd(cost) : null),
    },
    {
      label: w.ended,
      value: run.status === 'running' ? '—' : endWords(t, run, builtIn),
    },
    {
      label: w.duration,
      value: run.finishedAt
        ? duration(t.collect, run.startedAt, run.finishedAt)
        : t.collect.result.running,
    },
  ];
}

function modelsWords(t: Catalog, run: Run, builtIn: BuiltInRun, preferred: Preferred): string {
  const w = t.evaluate.runs;
  const how =
    builtIn.mode === 'manual'
      ? w.manual
      : w.automatic(builtIn.tier ? t.settings.ai.tiers[builtIn.tier] : '');
  const { small, large } = builtIn;
  if (small === null || large === null) {
    return `${how}: ${run.status === 'running' ? w.notChosen : w.noModel}`;
  }
  const smallLine = builtIn.smallFallback
    ? `${w.smallDoes(small)} (${w.instead(preferred.small)})`
    : w.smallDoes(small);
  const largeLine = builtIn.largeFallback
    ? `${w.largeDoes(large)} (${w.instead(preferred.large)})`
    : w.largeDoes(large);
  return `${how}. ${smallLine}; ${largeLine}`;
}

/** The vacancies by step. */
export function builtInSteps(t: Catalog, f: Formats, builtIn: BuiltInRun): KvPair[] {
  const w = t.evaluate.runs;
  return [
    {
      label: t.evaluate.steps.filter,
      value: w.filterLine(builtIn.passed + builtIn.filtered, builtIn.passed, builtIn.filtered),
    },
    { label: w.places, value: w.placesLine(builtIn.places) },
    {
      label: t.evaluate.steps.rating,
      value: w.ratingLine(
        builtIn.rated + builtIn.ratingRejected,
        builtIn.rated,
        builtIn.ratingRejected,
      ),
    },
    { label: w.briefs, value: w.briefsLine(builtIn.briefs, builtIn.briefsSkipped) },
    { label: w.translated, value: f.number(builtIn.translated) },
    { label: w.refused, value: f.number(builtIn.refused.length) },
  ];
}

/** Tokens as the table shows them: `61.8k`, `402k`, `950`. */
export function tokens(f: Formats, n: number): string {
  if (n < 1000) return f.number(n);
  const thousands = n / 1000;
  return `${f.number(Number(thousands.toFixed(thousands >= 100 ? 0 : 1)))}k`;
}
