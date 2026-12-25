import { AiTask, ModelOptions, ProviderKind, TaskProblem } from '../api/model';
import { usd } from '../api/money';
import { duration } from '../collect/launches';
import { Run } from '../api/run';
import type { Catalog } from '../i18n/en';
import { Formats } from '../i18n/i18n';
import { KvPair } from '../shared/kv/kv';
import { PillTone } from '../shared/pill/pill';
import { providerIn, shortName } from '../settings/ai/task-models';

/** What only a run of the built-in evaluation carries. */
export type BuiltInRun = NonNullable<Run['builtIn']>;
type RunTask = BuiltInRun['tasks'][number];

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

/** Who ran it, why it ended when that is not the plain end, and how long it took. */
export function builtInFacts(t: Catalog, run: Run, builtIn: BuiltInRun): KvPair[] {
  const w = t.evaluate.runs;
  const reason = builtIn.stopReason ?? '';
  const ended =
    run.status !== 'running' && !PLAIN_ENDS.has(reason) && !FAILURES.has(reason)
      ? [{ label: w.ended, value: endWords(t, run, builtIn) }]
      : [];
  const providers = providerNames(t, builtIn);
  const by = providers.length > 0 ? providers : [t.settings.ai.providers[builtIn.provider]];
  return [
    { label: w.by, value: w.byBuiltIn(by.join(', ')) },
    ...ended,
    ...(run.finishedAt
      ? [{ label: w.duration, value: duration(t.collect, run.startedAt, run.finishedAt) }]
      : []),
  ];
}

/** The providers whose models the tasks of a run had, each named once. */
export function providerNames(t: Catalog, builtIn: BuiltInRun): string[] {
  const kinds = builtIn.tasks.map((task) => task.provider).filter((kind) => kind !== null);
  return [...new Set(kinds)].map((kind) => t.settings.ai.providers[kind]);
}

/**
 * The model of each task of the run and why a task had none. A run that chose no model, one of an older version
 * among them, says so in one line. `options` gives the models their names; an id stands in for an unknown one.
 */
export function builtInModels(
  t: Catalog,
  run: Run,
  builtIn: BuiltInRun,
  options: ModelOptions | null,
): KvPair[] {
  const w = t.evaluate.runs;
  const none = run.status === 'running' ? w.notChosen : w.noModels;
  if (builtIn.tasks.length === 0) return [{ label: w.models, value: none, faint: true }];
  const several = providerNames(t, builtIn).length > 1;
  return builtIn.tasks.map((task) => ({
    label: t.settings.aiPlan.tasks[task.task],
    value: taskWords(t, task, options, several) || none,
  }));
}

/** `Sonnet 5.5, effort high`, then what it stands in for and what went wrong, each a sentence. */
function taskWords(
  t: Catalog,
  task: RunTask,
  options: ModelOptions | null,
  several: boolean,
): string {
  const w = t.evaluate.runs;
  const { provider, model, effort, insteadOf, problem } = task;
  const name = (id: string) => modelName(options, provider, id);
  const by = several && provider ? ` (${t.settings.ai.providers[provider]})` : '';
  const given =
    model === null ? '' : [name(model) + by, effort && w.effort(effort)].filter(Boolean).join(', ');
  const notes = [
    insteadOf === null ? null : t.settings.aiPlan.instead(name(insteadOf)),
    problem === null ? null : problemWords(t, task.task, problem),
  ].filter((note) => note !== null);
  return notes.length === 0 ? given : [given && `${given}.`, ...notes].filter(Boolean).join(' ');
}

/** A run goes on without briefs and translations; without any other task it stops. */
function problemWords(t: Catalog, task: AiTask, problem: TaskProblem): string {
  const w = t.evaluate.runs;
  const words = w.problems[problem];
  return task === 'company_briefs' || task === 'translation'
    ? w.taskOff(words)
    : w.taskStopped(words);
}

function modelName(
  options: ModelOptions | null,
  provider: ProviderKind | null,
  id: string,
): string {
  const found =
    options && providerIn(options, provider)?.models.find((model) => model.id === id)?.name;
  return found ? shortName(found) : id;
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
