import { Attention, Pipeline } from '../api/pipeline';
import { StageFact, StageView } from '../shell/stage/stage-view';

const NAMES = {
  collect: 'Collect',
  evaluate: 'Evaluate',
  review: 'Review',
  prepare: 'Prepare',
  applied: 'Applied',
} as const;

type Key = keyof typeof NAMES;

/** Stage keys in pipeline order. */
export const STAGE_KEYS = Object.keys(NAMES) as Key[];

function base(key: Key): StageView {
  return {
    key,
    name: NAMES[key],
    link: '/' + key,
    running: false,
    problem: null,
    waitingForUser: 0,
    waitingForAgent: null,
    facts: [],
    drop: null,
    source: null,
    startable: key === 'collect',
  };
}

/** The stages before the pipeline is read: names and links only, so the strip still navigates. */
export const EMPTY_STAGES: readonly StageView[] = STAGE_KEYS.map(base);

/**
 * The stages of `GET /api/pipeline` for the strip and the Digest.
 *
 * @param lastRun formats the start of the last collect run
 */
export function stageViews(pipeline: Pipeline, lastRun: (at: string) => string): StageView[] {
  const { collect, evaluate, review, prepare, applied, attention } = pipeline;
  const source = collect.sources.find((s) => s.badge !== null)?.badge ?? null;
  const groups = Object.entries(review.byGroup)
    .map(([group, n]) => `${group} ${n}`)
    .join(', ');
  return [
    {
      ...base('collect'),
      running: collect.running,
      problem: collect.problem ? collectProblem(attention) : null,
      facts: [
        { count: collect.waitingForText, text: 'waiting for text' },
        ...(collect.lastRunAt ? [{ text: `last run ${lastRun(collect.lastRunAt)}` }] : []),
      ],
      drop: [
        `${collect.titleRejected} dropped by title`,
        ...(collect.companyBlocked > 0 ? [`${collect.companyBlocked} by a blocked company`] : []),
        ...(collect.merged > 0 ? [`${collect.merged} merged with an earlier posting`] : []),
      ].join(', '),
      source: collect.running && source ? { letter: source.letter, color: source.color } : null,
    },
    {
      ...base('evaluate'),
      running: evaluate.running,
      problem: evaluate.problem ? evaluateProblem(attention) : null,
      waitingForAgent: evaluate.waitingForAgent,
      facts: [
        { count: evaluate.waitingForAgent ?? 0, text: 'waiting for the agent' },
        ...(evaluate.leased > 0 ? [{ count: evaluate.leased, text: 'with the agent now' }] : []),
      ],
      drop: `${evaluate.filtered} filtered out`,
    },
    {
      ...base('review'),
      waitingForUser: review.waitingForUser,
      facts: [
        {
          count: review.waitingForUser - review.duplicates,
          text: groups ? `new: ${groups}` : 'new',
        },
        ...(review.duplicates > 0
          ? [{ count: review.duplicates, text: 'possible duplicates' }]
          : []),
        ...(review.watched > 0 ? [{ count: review.watched, text: 'on the watch list' }] : []),
      ],
      drop: `${review.rejected} rejected by you`,
    },
    {
      ...base('prepare'),
      waitingForUser: prepare.waitingForUser,
      waitingForAgent: prepare.waitingForAgent,
      facts: [
        { count: prepare.notStarted, text: 'not started' },
        { count: prepare.inWork, text: 'in work' },
        { count: prepare.ready, text: 'ready to apply' },
      ],
      drop: `${prepare.closed} closed by the employer`,
    },
    {
      ...base('applied'),
      facts: [
        { count: applied.total, text: 'sent' } satisfies StageFact,
        { count: applied.thisMonth, text: 'this month' },
      ],
    },
  ];
}

function collectProblem(attention: readonly Attention[]): string {
  const parts = attention.flatMap((item) => {
    switch (item.kind) {
      case 'source_blocked':
        return [`${item.name ?? item.source} blocked`];
      case 'source_empty':
        return [`${item.name ?? item.source} found nothing`];
      case 'budget_spent':
        return [`${item.name ?? item.source} out of budget`];
      case 'run_failed':
        return item.stage === 'collect' ? [`${item.source ?? 'a source'} failed`] : [];
      default:
        return [];
    }
  });
  return parts.length > 0 ? parts.join(', ') : 'The last run had a problem';
}

function evaluateProblem(attention: readonly Attention[]): string {
  const failed = attention.find((item) => item.kind === 'run_failed' && item.stage !== 'collect');
  return failed?.error ? `Evaluation failed: ${failed.error}` : 'The last evaluation run failed';
}
