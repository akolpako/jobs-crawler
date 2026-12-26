import { Attention, Pipeline } from '../api/pipeline';
import { Catalog, en } from '../i18n/en';
import { usd } from '../api/money';
import { StageRun, StageView } from '../shell/stage/stage-view';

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
    details: [],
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
 * @param endedToday the time of an end that was today, `null` for an earlier one: Digest names only a run of today
 */
export function stageViews(
  pipeline: Pipeline,
  lastRun: (at: string) => string,
  w: StageWords = en.pipeline,
  endedToday: (at: string) => string | null = () => null,
): StageView[] {
  const { collect, evaluate, review, prepare, applied, attention } = pipeline;
  const source = collect.sources.find((s) => s.badge !== null)?.badge ?? null;
  const groups = Object.entries(review.byGroup)
    .filter(([, n]) => n > 0)
    .map(([group, n]) => w.group(w.groups[group] ?? group, n))
    .join(', ');
  const fresh = review.waitingForUser - review.duplicates;
  return [
    {
      ...base('collect', w),
      running: collect.running,
      problem: collect.problem ? collectProblem(attention, w) : null,
      run: collectRun(collect, w),
      details: present([
        [collect.waitingForText, w.notLoaded(collect.waitingForText)],
        [
          collect.lastRunAt ? 1 : 0,
          collect.lastRunAt ? w.lastCollected(lastRun(collect.lastRunAt)) : '',
        ],
        [
          collect.titleRejected + collect.companyBlocked + collect.merged,
          present([
            [collect.titleRejected, w.filteredByTitle(collect.titleRejected)],
            [collect.companyBlocked, w.byBlockedCompany(collect.companyBlocked)],
            [collect.merged, w.merged(collect.merged)],
          ]).join(', '),
        ],
      ]),
      source: collect.running && source ? { letter: source.letter, color: source.color } : null,
    },
    {
      ...base('evaluate', w),
      running: evaluate.running,
      problem: evaluate.problem ? evaluateProblem(attention, w) : null,
      run: builtInRun(evaluate.builtIn, w),
      state: builtInState(evaluate.builtIn, w, endedToday),
      ...(evaluate.builtIn.state === 'idle' && skips(evaluate.builtIn) && !evaluate.problem
        ? {
            stateTip: w.builtIn.skippedTip(evaluate.builtIn.skipped),
          }
        : {}),
      waitingForAgent: evaluate.waitingForAgent,
      details: present([
        [evaluate.waitingForAgent ?? 0, w.waitForEvaluation(evaluate.waitingForAgent ?? 0)],
        [evaluate.leased, w.withAgent(evaluate.leased)],
        [evaluate.filtered, w.filteredOut(evaluate.filtered)],
      ]),
    },
    {
      ...base('review', w),
      waitingForUser: review.waitingForUser,
      details: present([
        [fresh, w.fresh(fresh, groups)],
        [review.duplicates, w.duplicates(review.duplicates)],
        [review.watched, w.watched(review.watched)],
        [review.rejected, w.rejectedByYou(review.rejected)],
      ]),
    },
    {
      ...base('prepare', w),
      waitingForUser: prepare.waitingForUser,
      details: present([
        [prepare.waitingForUser, w.toApply(prepare.waitingForUser)],
        [prepare.closed, w.closed(prepare.closed)],
      ]),
    },
    {
      ...base('applied', w),
      details: present([
        [applied.total, w.applied(applied.total)],
        [applied.thisMonth, w.thisMonth(applied.thisMonth)],
      ]),
    },
  ];
}

/** The texts whose count is above zero: a zero is not said. */
function present(parts: readonly (readonly [number, string])[]): string[] {
  return parts.filter(([count]) => count > 0).map(([, text]) => text);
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

/** "evaluated 24 · $0.31 of $2.00"; the limit is the one the run started with, left out when it has none. */
function progress(builtIn: BuiltIn, w: StageWords): string {
  const limit =
    builtIn.costLimitUsd !== null && builtIn.costLimitUsd > 0 ? usd(builtIn.costLimitUsd) : null;
  return w.builtIn.progress(builtIn.taken, usd(builtIn.costUsd), limit);
}

function builtInState(
  builtIn: BuiltIn,
  w: StageWords,
  endedToday: (at: string) => string | null,
): string | null {
  switch (builtIn.state) {
    case 'running':
      return progress(builtIn, w);
    case 'stopping':
      return w.builtIn.stopping(progress(builtIn, w));
    case 'idle':
      return skips(builtIn)
        ? w.builtIn.skipped(builtIn.skipped)
        : lastEnded(builtIn, w, endedToday);
  }
}

/** Vacancies the built-in evaluation skips say nothing while Evaluate is left to the agent, which takes them. */
function skips(builtIn: BuiltIn): boolean {
  return builtIn.skipped > 0 && builtIn.blockedBy !== 'by_agent';
}

/** "built-in run done 09:18: 17 vacancies evaluated · $0.38" for a run that ended today; nothing for an older one. */
function lastEnded(
  builtIn: BuiltIn,
  w: StageWords,
  endedToday: (at: string) => string | null,
): string | null {
  const last = builtIn.lastEnded;
  const at = last ? endedToday(last.finishedAt) : null;
  if (!last || at === null) return null;
  const cost = usd(last.costUsd);
  return last.stopReason === 'done'
    ? w.builtIn.lastDone(at, last.evaluated, cost)
    : w.builtIn.lastEnded(
        at,
        w.builtIn.reasons[last.stopReason] ?? last.stopReason,
        last.evaluated,
        cost,
      );
}

/** Play, or Stop while a collection runs. */
function collectRun(collect: Pipeline['collect'], w: StageWords): StageRun {
  if (!collect.launchId) return { act: 'collect', tip: w.collectNow };
  return collect.stopping
    ? { act: 'stopping', tip: `${w.stoppingCollect} ${w.stopNote}` }
    : { act: 'stop-collect', tip: w.stopCollect };
}

/** Play, Stop or a grey button by `builtIn` of Evaluate. */
function builtInRun(builtIn: BuiltIn, w: StageWords): StageRun {
  const words = w.builtIn;
  if (builtIn.state === 'running') {
    return { act: 'stop', tip: words.stopTip(progress(builtIn, w)) };
  }
  if (builtIn.state === 'stopping') {
    return { act: 'stopping', tip: words.stopping(progress(builtIn, w)) };
  }
  switch (builtIn.blockedBy) {
    case 'by_agent':
      return { act: 'off', tip: words.byAgent };
    case 'key_missing':
      return { act: 'settings', tip: words.noKey };
    case 'task_without_model':
      return { act: 'settings', tip: words.noModel(builtIn.taskWithoutModel) };
    case 'nothing_waits':
      return { act: 'off', tip: words.empty };
    case 'price_unknown':
      return { act: 'off', tip: words.price(builtIn.unpricedModel) };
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
