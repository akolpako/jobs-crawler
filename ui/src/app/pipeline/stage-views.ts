import { Attention, Pipeline } from '../api/pipeline';
import { Catalog, en } from '../i18n/en';
import { usd } from '../api/money';
import { StageFact, StageRun, StageView } from '../shell/stage/stage-view';

/** The texts of the stages in the language of the interface. */
export type StageWords = Catalog['pipeline'];

type Key = keyof StageWords['stages'];

/** Stage keys in pipeline order. */
export const STAGE_KEYS: readonly Key[] = ['collect', 'evaluate', 'review', 'prepare', 'applied'];

function base(key: Key, words: StageWords): StageView {
  return {
    key,
    name: words.stages[key],
    link: '/' + key,
    running: false,
    problem: null,
    waitingForUser: 0,
    waitingForAgent: null,
    facts: [],
    drop: null,
    source: null,
    run: key === 'collect' ? { act: 'collect', tip: words.collectNow } : null,
    state: null,
  };
}

/** The stages before the pipeline is read: names and links only, so the strip still navigates. */
export function emptyStages(words: StageWords = en.pipeline): StageView[] {
  return STAGE_KEYS.map((key) => base(key, words));
}

/**
 * The stages of `GET /api/pipeline` for the strip and the Digest.
 *
 * @param lastRun formats the start of the last collect run
 * @param w the texts of the language of the interface
 * @param costLimit the money limit of a built-in run from Settings → AI, for its progress; `null` while unknown
 */
export function stageViews(
  pipeline: Pipeline,
  lastRun: (at: string) => string,
  w: StageWords = en.pipeline,
  costLimit: number | null = null,
): StageView[] {
  const { collect, evaluate, review, prepare, applied, attention } = pipeline;
  const source = collect.sources.find((s) => s.badge !== null)?.badge ?? null;
  const groups = Object.entries(review.byGroup)
    .map(([group, n]) => w.group(w.groups[group] ?? group, n))
    .join(', ');
  return [
    {
      ...base('collect', w),
      running: collect.running,
      problem: collect.problem ? collectProblem(attention, w) : null,
      facts: [
        { count: collect.waitingForText, text: w.waitingForText(collect.waitingForText) },
        ...(collect.lastRunAt ? [{ text: w.lastRun(lastRun(collect.lastRunAt)) }] : []),
      ],
      drop: [
        w.droppedByTitle(collect.titleRejected),
        ...(collect.companyBlocked > 0 ? [w.byBlockedCompany(collect.companyBlocked)] : []),
        ...(collect.merged > 0 ? [w.merged(collect.merged)] : []),
      ].join(', '),
      source: collect.running && source ? { letter: source.letter, color: source.color } : null,
    },
    {
      ...base('evaluate', w),
      running: evaluate.running,
      problem: evaluate.problem ? evaluateProblem(attention, w) : null,
      run: builtInRun(evaluate.builtIn, w, costLimit),
      state: builtInState(evaluate.builtIn, w, costLimit),
      waitingForAgent: evaluate.waitingForAgent,
      facts: [
        {
          count: evaluate.waitingForAgent ?? 0,
          text: w.waitingForAgent(evaluate.waitingForAgent ?? 0),
        },
        ...(evaluate.leased > 0
          ? [{ count: evaluate.leased, text: w.withAgent(evaluate.leased) }]
          : []),
      ],
      drop: w.filteredOut(evaluate.filtered),
    },
    {
      ...base('review', w),
      waitingForUser: review.waitingForUser,
      facts: [
        {
          count: review.waitingForUser - review.duplicates,
          text: w.fresh(review.waitingForUser - review.duplicates, groups),
        },
        ...(review.duplicates > 0
          ? [{ count: review.duplicates, text: w.duplicates(review.duplicates) }]
          : []),
        ...(review.watched > 0 ? [{ count: review.watched, text: w.watched(review.watched) }] : []),
      ],
      drop: w.rejectedByYou(review.rejected),
    },
    {
      ...base('prepare', w),
      waitingForUser: prepare.waitingForUser,
      waitingForAgent: prepare.waitingForAgent,
      facts: [
        { count: prepare.notStarted, text: w.notStarted(prepare.notStarted) },
        { count: prepare.inWork, text: w.inWork(prepare.inWork) },
        { count: prepare.ready, text: w.ready(prepare.ready) },
      ],
      drop: w.closed(prepare.closed),
    },
    {
      ...base('applied', w),
      facts: [
        { count: applied.total, text: w.sent(applied.total) } satisfies StageFact,
        { count: applied.thisMonth, text: w.thisMonth(applied.thisMonth) },
      ],
    },
  ];
}

function collectProblem(attention: readonly Attention[], w: StageWords): string {
  const parts = attention.flatMap((item) => {
    switch (item.kind) {
      case 'source_blocked':
        return [w.sourceBlocked(item.name ?? item.source ?? w.aSource)];
      case 'source_empty':
        return [w.sourceEmpty(item.name ?? item.source ?? w.aSource)];
      case 'budget_spent':
        return [w.budgetSpent(item.name ?? item.source ?? w.aSource)];
      case 'run_failed':
        return item.stage === 'collect' ? [w.sourceFailed(item.source ?? w.aSource)] : [];
      default:
        return [];
    }
  });
  return parts.length > 0 ? parts.join(', ') : w.runProblem;
}

type BuiltIn = Pipeline['evaluate']['builtIn'];

/** "evaluated 24 · $0.31 of $2.00"; the limit is left out while unknown or 0 (no limit). */
function progress(builtIn: BuiltIn, w: StageWords, costLimit: number | null): string {
  const limit = costLimit !== null && costLimit > 0 ? usd(costLimit) : null;
  return w.builtIn.progress(builtIn.taken, usd(builtIn.costUsd), limit);
}

function builtInState(builtIn: BuiltIn, w: StageWords, costLimit: number | null): string | null {
  switch (builtIn.state) {
    case 'running':
      return progress(builtIn, w, costLimit);
    case 'stopping':
      return w.builtIn.stopping(progress(builtIn, w, costLimit));
    case 'idle':
      return builtIn.skipped > 0 ? w.builtIn.skipped(builtIn.skipped) : null;
  }
}

/** Play, Stop or a grey button by `builtIn` of Evaluate. */
function builtInRun(builtIn: BuiltIn, w: StageWords, costLimit: number | null): StageRun {
  const words = w.builtIn;
  if (builtIn.state === 'running') {
    return { act: 'stop', tip: words.stopTip(progress(builtIn, w, costLimit)) };
  }
  if (builtIn.state === 'stopping') {
    return { act: 'stopping', tip: words.stopping(progress(builtIn, w, costLimit)) };
  }
  switch (builtIn.blockedBy) {
    case 'key_missing':
      return { act: 'settings', tip: words.noKey };
    case 'nothing_waits':
      return { act: 'off', tip: words.empty };
    case 'price_unknown':
      return { act: 'off', tip: words.price };
    case null:
      return { act: 'evaluate', tip: words.start };
  }
}

function evaluateProblem(attention: readonly Attention[], w: StageWords): string {
  const builtIn = attention.find((item) => item.kind === 'evaluation_failed');
  if (builtIn) {
    return (builtIn.reason ? w.builtIn.reasons[builtIn.reason] : undefined) ?? w.builtIn.failedRun;
  }
  const failed = attention.find((item) => item.kind === 'run_failed' && item.stage !== 'collect');
  return failed?.error ? w.evaluationFailed(failed.error) : w.evaluationRunFailed;
}
