import { Attention, Pipeline } from '../api/pipeline';
import type { Catalog } from '../i18n/en';
import { AttentionItem } from './attention/attention';
import { shortName } from '../settings/ai/task-models';

/** Needs attention shows the most urgent rows only; the rest wait on the strip and the rail. */
export const ATTENTION_ROWS = 4;

/** An attention row and its place in the order of urgency, lower first. */
interface Ranked {
  readonly rank: number;
  readonly item: AttentionItem;
}

/** Reasons the user fixes in Settings → AI, with the button named after the fix. */
const FIXED_IN_SETTINGS: Readonly<Record<string, keyof Catalog['digest']['fixes']>> = {
  key_rejected: 'replaceKey',
  billing: 'checkBilling',
  model_unavailable: 'chooseModel',
};

/** Reasons that pass by themselves: starting the run again is the fix. */
const TRY_AGAIN: ReadonlySet<string> = new Set(['rate_limited', 'unavailable', 'interrupted']);

/** How the server starts the error of a run it ended on its own fault; the sentence says as much. */
const FAULT_PREFIX = /^Fault of the server: /;

/**
 * What needs the user now, from `GET /api/pipeline`: one sentence and one button named after the fix per row, at most
 * {@link ATTENTION_ROWS}, in this order: a stopped evaluation, a stopped source, a closed vacancy in preparation, the
 * vacancies the built-in evaluation skipped, then the queues. A kind the catalog does not know reads as the server
 * names it.
 */
export function attentionItems(t: Catalog, pipeline: Pipeline | undefined): AttentionItem[] {
  if (pipeline === undefined) return [];
  const rows = pipeline.attention.map((item) => attentionItem(t, item, leftToAgent(pipeline)));
  const skipped = skippedRow(t, pipeline);
  return [...rows, ...(skipped ? [skipped] : [])]
    .sort((a, b) => a.rank - b.rank)
    .slice(0, ATTENTION_ROWS)
    .map((row) => row.item);
}

/** Evaluate is left to the agent: nothing offers to start the built-in evaluation or speaks of what it skips. */
function leftToAgent(pipeline: Pipeline): boolean {
  return pipeline.evaluate.builtIn.blockedBy === 'by_agent';
}

function attentionItem(t: Catalog, item: Attention, byAgent: boolean): Ranked {
  const w = t.digest.kinds;
  const fix = t.digest.fixes;
  const kind: string = item.kind;
  switch (kind) {
    case 'evaluation_failed': {
      const failed = builtInFailed(t, item.reason ?? '', item.error, item.failedTask);
      return {
        rank: 0,
        item: byAgent && failed.act === 'evaluate' ? evaluateRuns(t, failed.text) : failed,
      };
    }
    case 'run_failed':
      return item.stage === 'collect'
        ? { rank: 1, item: toRuns(t, 'fail', w.collectFailed(sourceName(t, item), item.error)) }
        : { rank: 0, item: stepFailed(t, item) };
    case 'source_blocked':
      return {
        rank: 1,
        item: {
          status: 'warn',
          label: t.digest.marks.blocked,
          text: w.source_blocked(sourceName(t, item)),
          fix: fix.sourceSettings,
          link: '/settings/sources',
        },
      };
    case 'source_empty':
      return { rank: 1, item: toRuns(t, 'warn', w.source_empty(sourceName(t, item))) };
    case 'budget_spent':
      return {
        rank: 1,
        item: {
          status: 'warn',
          text: w.budget_spent(sourceName(t, item)),
          fix: fix.sourceSettings,
          link: '/settings/sources',
        },
      };
    case 'closed_in_preparation':
      return {
        rank: 2,
        item: {
          status: 'fail',
          text: w.closed_in_preparation(item.company, item.role),
          fix: fix.open,
          link: `/vacancy/${item.vacancyId ?? ''}`,
        },
      };
    case 'agent_queue':
      return {
        rank: 4,
        item: {
          status: 'idle',
          label: t.digest.marks.waiting,
          text: w.agent_queue(item.waiting ?? 0),
          fix: fix.evaluate,
          link: '/evaluate',
          queryParams: { view: 'waiting' },
        },
      };
    case 'duplicates_waiting':
      return {
        rank: 5,
        item: {
          status: 'idle',
          label: t.digest.marks.waiting,
          text: w.duplicates_waiting(item.waiting ?? 0),
          fix: fix.compare,
          link: '/review',
          queryParams: { list: 'duplicates' },
        },
      };
    case 'cv_missing':
      return {
        rank: 6,
        item: {
          status: 'idle',
          label: t.digest.marks.waiting,
          text: w.cv_missing,
          fix: fix.addCv,
          link: '/prepare',
          queryParams: { list: 'cv' },
        },
      };
    case 'places_waiting':
      return {
        rank: 7,
        item: {
          status: 'idle',
          label: t.digest.marks.waiting,
          text: `${placesWaiting(t, item)}.`,
          fix: fix.places,
          link: '/settings/places',
        },
      };
    case 'proposals_waiting':
      return {
        rank: 8,
        item: {
          status: 'idle',
          label: t.digest.marks.waiting,
          text: w.proposals_waiting(item.waiting ?? 0),
          fix: fix.proposals,
          link: '/settings/proposals',
        },
      };
    default:
      return {
        rank: 9,
        item: { status: 'warn', text: kind, fix: t.screens.digest, link: '/digest' },
      };
  }
}

/** The stages whose screens say what is wrong with them. */
export type ProblemStage = 'collect' | 'evaluate';

/** The rows of what is wrong at a stage, which its screen shows above its lists; all of them, unlike the Digest. */
export function stageProblems(
  t: Catalog,
  pipeline: Pipeline | null,
  stage: ProblemStage,
): AttentionItem[] {
  if (!pipeline) return [];
  return pipeline.attention
    .filter((item) => problemStage(item) === stage)
    .map((item) => attentionItem(t, item, leftToAgent(pipeline)).item);
}

function problemStage(item: Attention): ProblemStage | null {
  switch (item.kind) {
    case 'source_blocked':
    case 'source_empty':
    case 'budget_spent':
      return 'collect';
    case 'run_failed':
      return item.stage === 'collect' ? 'collect' : 'evaluate';
    case 'evaluation_failed':
      return 'evaluate';
    default:
      return null;
  }
}

/**
 * The vacancies built-in runs gave up on that still wait, as Evaluate says it: a later run passes over them and ends as
 * done. `null` while none is skipped or a run goes.
 */
export function skippedItem(t: Catalog, pipeline: Pipeline | null): AttentionItem | null {
  const builtIn = pipeline?.evaluate.builtIn;
  if (!pipeline || !builtIn || builtIn.state !== 'idle' || builtIn.skipped === 0) return null;
  if (leftToAgent(pipeline)) return null;
  return {
    status: 'info',
    label: t.evaluate.waiting.skippedMark,
    text: t.evaluate.waiting.skippedLine(builtIn.skipped),
    fix: t.evaluate.nav.waiting,
    link: '/evaluate',
    queryParams: { view: 'waiting' },
  };
}

/** The vacancies the built-in evaluation skips, while it rests and nothing stopped it. */
function skippedRow(t: Catalog, pipeline: Pipeline): Ranked | null {
  const { builtIn, problem } = pipeline.evaluate;
  if (builtIn.state !== 'idle' || builtIn.skipped === 0 || problem) return null;
  if (leftToAgent(pipeline)) return null;
  return {
    rank: 3,
    item: {
      status: 'info',
      label: t.digest.marks.skipped,
      text: t.digest.kinds.skipped(builtIn.skipped),
      fix: t.digest.fixes.evaluateAgain,
      link: '/evaluate',
      queryParams: { view: 'waiting' },
    },
  };
}

function toRuns(t: Catalog, status: AttentionItem['status'], text: string): AttentionItem {
  return { status, text, fix: t.digest.fixes.runs, link: '/collect/runs' };
}

/** "3 unrecognised places, 1 possible duplicate place": only the parts that wait. */
function placesWaiting(t: Catalog, item: Attention): string {
  const w = t.digest.kinds;
  const unrecognised = item.unrecognisedPlaces ?? 0;
  const duplicates = item.duplicatePlaces ?? 0;
  return [
    ...(unrecognised > 0 ? [w.unrecognisedPlaces(unrecognised)] : []),
    ...(duplicates > 0 ? [w.duplicatePlaces(duplicates)] : []),
  ].join(', ');
}

function sourceName(t: Catalog, item: Attention): string {
  return item.name ?? item.source ?? t.digest.kinds.aSource;
}

function stepFailed(t: Catalog, item: Attention): AttentionItem {
  const w = t.digest.kinds;
  const step = item.stage ? (w.steps[item.stage] ?? item.stage) : w.evaluation;
  return evaluateRuns(t, w.evaluationFailed(step, item.error));
}

function evaluateRuns(t: Catalog, text: string): AttentionItem {
  return {
    status: 'fail',
    text,
    fix: t.digest.fixes.runs,
    link: '/evaluate',
    queryParams: { view: 'runs' },
  };
}

type FailedTask = NonNullable<Attention['failedTask']>;

/**
 * A built-in run that stopped for `reason`: one sentence and the fix. A rejected request and a fault of the server
 * end with `error`, the one that ended the run. `failed` says which provider and task it was; `null` where the run
 * does not store it.
 */
export function builtInFailed(
  t: Catalog,
  reason: string,
  error: string | null,
  failed: FailedTask | null,
): AttentionItem {
  const settingsFix = FIXED_IN_SETTINGS[reason];
  const text = builtInText(t, reason, error, failed);
  if (settingsFix) {
    return { status: 'fail', text, fix: t.digest.fixes[settingsFix], link: '/settings/ai' };
  }
  if (TRY_AGAIN.has(reason)) {
    return { status: 'fail', text, fix: t.digest.fixes.tryAgain, act: 'evaluate' };
  }
  return evaluateRuns(t, text);
}

function builtInText(
  t: Catalog,
  reason: string,
  error: string | null,
  failed: FailedTask | null,
): string {
  const w = t.digest.kinds;
  const provider = failed?.provider ? t.settings.ai.providers[failed.provider] : null;
  if (reason === 'model_unavailable') {
    const task = failed ? t.settings.aiPlan.tasks[failed.task] : null;
    const model = failed?.model ? shortName(failed.model) : null;
    return w.builtInNoModel(task, model, provider);
  }
  if (reason === 'rejected_request') return w.builtInRejected(error, provider);
  if (reason === 'fault') return w.builtInFault(error?.replace(FAULT_PREFIX, '') ?? null);
  return w.builtInFailed[reason]?.(provider) ?? w.builtInFailedOther;
}
