import {
  Component,
  computed,
  effect,
  inject,
  input,
  output,
  signal,
  untracked,
} from '@angular/core';
import { JobsApi } from '../api/jobs-api';
import { Run } from '../api/run';
import { problemMessage } from '../api/problem';
import { dayLabel, duration, markPairs } from '../collect/launches';
import { EmptyState } from '../shared/empty-state/empty-state';
import { KeyHints } from '../shared/key-hints/key-hints';
import { Kv, KvPair } from '../shared/kv/kv';
import { LoadProblem } from '../shared/load-problem/load-problem';
import { More } from '../shared/more/more';
import { AttentionItem, AttentionList } from '../digest/attention/attention';
import { StageProblems } from '../digest/stage-problems/stage-problems';
import { shownOnce } from '../shared/shown-once';
import { injectNextChange } from '../shared/next-change';
import { RunDay, RunList, RunRow } from '../shared/run-list/run-list';
import { Formats, I18n } from '../i18n/i18n';
import { Sheet } from '../shared/sheet/sheet';
import { StatusKind } from '../shared/status-icon/status-icon';
import { currentOf, listAction, runKeys } from './list-keys';
import type { Catalog } from '../i18n/en';
import { PipelineStore } from '../pipeline/pipeline-store';
import { Segment, Toolbar } from '../shared/toolbar/toolbar';
import { BuiltInPane } from './built-in-pane';
import { builtInMarks, builtInSummary } from './built-in-run';

/** Which runs the list shows. */
export type RunKind = 'all' | 'agent' | 'builtIn';

/** Running, failed, short (fewer returned than taken: a batch ran out) or ok; a built-in run is never short. */
export function evaluationStatus(run: Run): StatusKind {
  if (run.status === 'running') return 'run';
  if (run.status === 'failed') return 'fail';
  if (run.builtIn) return 'ok';
  return run.counters.submitted < run.counters.taken ? 'warn' : 'ok';
}

function step(t: Catalog, run: Run): string {
  return run.stage === 'rating' ? t.evaluate.steps.rating : t.evaluate.steps.filter;
}

/** The parts of what came back in the words of the step: `31 passed, 6 filtered`. */
function splitWords(t: Catalog, run: Run, rejected: number): string {
  const w = t.evaluate.runs;
  const through = run.counters.submitted - rejected;
  return run.stage === 'rating'
    ? w.ratedParts(through, rejected)
    : w.passedParts(through, rejected);
}

/**
 * What a step of the agent did: `37 taken: 31 passed, 6 filtered`. A run that did not count the filtered ones claims no
 * split: `6 of 9 evaluated`.
 */
function agentDid(t: Catalog, run: Run): string {
  const w = t.evaluate.runs;
  const { submitted, taken, rejected } = run.counters;
  if (rejected !== null) return w.takenLine(taken, splitWords(t, run, rejected));
  return submitted < taken ? w.evaluatedOf(submitted, taken) : w.evaluatedCount(submitted);
}

/** A record the server opens for a refused answer alone takes nothing, so nothing of it came back. */
function allCameBack(run: Run): boolean {
  const { submitted, taken } = run.counters;
  return taken > 0 && submitted >= taken;
}

/** The line of a row: the number taken is left out once the run is over and all of it came back. */
function agentSummary(t: Catalog, run: Run): string {
  const { rejected } = run.counters;
  const over = run.status !== 'running' && allCameBack(run);
  return over && rejected !== null ? splitWords(t, run, rejected) : agentDid(t, run);
}

function runRow(t: Catalog, f: Formats, run: Run): RunRow {
  const w = t.evaluate.runs;
  const status = evaluationStatus(run);
  const took = run.finishedAt
    ? duration(t.collect, run.startedAt, run.finishedAt)
    : t.collect.result.running;
  const at = f.time(new Date(run.startedAt));
  const builtIn = run.builtIn;
  if (!builtIn) {
    return {
      id: run.id,
      status,
      statusText: w.status[status],
      title: w.rowTitle(at, w.kinds.agent),
      summary: agentSummary(t, run),
      took,
    };
  }
  return {
    id: run.id,
    status,
    statusText: w.status[status],
    title: w.rowTitle(at, w.kinds.builtIn),
    summary: builtInSummary(t, run, builtIn),
    marks: builtInMarks(t, run),
    took,
  };
}

/** Records of the evaluation steps and built-in runs, newest first, grouped by the day they began. */
export function evaluationDays(t: Catalog, f: Formats, runs: readonly Run[], now: Date): RunDay[] {
  const words = { w: t.collect, f };
  const days: { day: string; rows: RunRow[] }[] = [];
  for (const run of [...runs].sort((a, b) => Date.parse(b.startedAt) - Date.parse(a.startedAt))) {
    const day = dayLabel(words, new Date(run.startedAt), now);
    const row = runRow(t, f, run);
    const last = days.at(-1);
    if (last?.day === day) last.rows.push(row);
    else days.push({ day, rows: [row] });
  }
  return days;
}

/** The pane of a step of the agent: who, the step, what it did and how long it took. */
export function runFacts(t: Catalog, run: Run): KvPair[] {
  const w = t.evaluate.runs;
  return [
    { label: w.by, value: w.kinds.agent },
    { label: w.step, value: step(t, run) },
    { label: w.vacancies, value: agentDid(t, run) },
    {
      label: w.duration,
      value: run.finishedAt
        ? duration(t.collect, run.startedAt, run.finishedAt)
        : t.collect.result.running,
    },
  ];
}

/** The evaluation runs as a list by day; one starts when the agent takes its first batch of a step. */
@Component({
  selector: 'app-evaluation-runs-view',
  imports: [
    Sheet,
    RunList,
    EmptyState,
    Kv,
    KeyHints,
    Toolbar,
    BuiltInPane,
    StageProblems,
    LoadProblem,
    AttentionList,
    More,
  ],
  template: `
    <app-sheet
      variant="split"
      [stackPane]="true"
      [emptyPaneHidden]="true"
      [paneLabel]="t().evaluate.runs.pane"
    >
      <div list>
        <div class="screen-head">
          <div>
            <h2>{{ t().evaluate.nav.runs }}</h2>
          </div>
        </div>
        @if (ready()) {
          <app-stage-problems stage="evaluate" onRuns />
          <app-toolbar
            [segments]="segments()"
            [segmentsLabel]="t().evaluate.runs.kindsLabel"
            [(selected)]="kind"
          />
          @if (error(); as message) {
            <app-load-problem class="message" [text]="message" (retried)="reload()" />
          } @else if (days().length > 0) {
            <div class="list">
              <app-run-list
                oneStop
                [days]="days()"
                [current]="current()"
                (picked)="pick.emit($event)"
              />
            </div>
          } @else {
            <div class="list-empty">
              <app-empty-state [title]="t().evaluate.runs.emptyTitle" [text]="emptyText()" />
            </div>
          }
        } @else {
          <p class="note" role="status">{{ t().common.loading }}</p>
        }
      </div>
      <div pane>
        @if (ready() && run()?.builtIn; as builtIn) {
          <app-built-in-pane
            [run]="run()!"
            [builtIn]="builtIn"
            [title]="title()"
            [pricesAsOf]="pricesAsOf()"
            [options]="options()"
            [byAgent]="byAgent()"
            [busy]="pipeline.busyActs()"
            (stop)="pipeline.stopEvaluation(run()!.id, readBuiltIns)"
            (acted)="pipeline.act($event, readBuiltIns)"
          />
        } @else if (ready() && run(); as run) {
          <div class="screen-head">
            <div>
              <h2>{{ title() }}</h2>
            </div>
          </div>
          @if (shortBy(run); as missing) {
            <section>
              <app-attention [items]="[missing]" />
            </section>
          }
          @if (run.status === 'failed' && run.errors.length > 0) {
            <section>
              @for (error of run.errors; track $index) {
                <p class="notice-error message">{{ error }}</p>
              }
            </section>
          }
          <section>
            <app-kv [pairs]="facts()" />
          </section>
          @if (marks().length > 0) {
            <section>
              <h4>{{ t().evaluate.runs.marks }}</h4>
              <app-kv [pairs]="marks()" />
            </section>
          }
          @if (run.status !== 'failed' && run.errors.length > 0) {
            <section>
              <!-- Tracked by the run, so the disclosure of another run starts closed. -->
              @for (shown of [run]; track shown.id) {
                <app-more [label]="refusalsLine(shown)">
                  @for (error of shown.errors; track $index) {
                    <p class="refusal">{{ error }}</p>
                  }
                </app-more>
              }
            </section>
          }
        }
      </div>
      <app-key-hints keys [hints]="keys()" />
    </app-sheet>
  `,
  styleUrl: './evaluate.css',
  styles: `
    .list {
      margin-top: 12px;
    }
    .refusal {
      margin: 0 0 8px;
      color: var(--muted);
      font-size: var(--t-meta);
      overflow-wrap: anywhere;
    }
  `,
  host: { '(document:keydown)': 'onKey($event)' },
})
export class EvaluationRunsView {
  private readonly api = inject(JobsApi);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;

  /** The run selected in the query; the newest when absent or unknown. */
  readonly selected = input<string | null>(null);
  /** The id of the run to select. */
  readonly pick = output<string>();

  protected readonly keys = computed(() => runKeys(this.t().evaluate.keys));
  protected readonly pipeline = inject(PipelineStore);
  protected readonly filter = this.api.evaluationRuns('filter');
  protected readonly rating = this.api.evaluationRuns('rating');
  protected readonly builtIns = this.api.evaluationRuns('evaluate');
  private readonly modelOptions = this.api.modelOptions();
  protected readonly kind = signal<string>('all' satisfies RunKind);
  /** With Evaluate left to the agent, the page does not offer the built-in evaluation. */
  protected readonly byAgent = computed(
    () => this.pipeline.value()?.evaluate.builtIn.blockedBy === 'by_agent',
  );
  protected readonly emptyText = computed(() => {
    const w = this.t().evaluate.runs;
    return this.byAgent() ? w.emptyTextAgent : w.emptyText;
  });

  /** The steps the agent took batches of; those a built-in run opened show in its pane. */
  private readonly agentRuns = computed(() =>
    [
      ...(this.filter.hasValue() ? this.filter.value().items : []),
      ...(this.rating.hasValue() ? this.rating.value().items : []),
    ].filter((run) => !run.builtInRunId),
  );
  private readonly builtInRuns = computed(() =>
    this.builtIns.hasValue() ? this.builtIns.value().items : [],
  );
  private readonly runs = computed(() => {
    const kind = this.kind();
    if (kind === 'agent') return this.agentRuns();
    if (kind === 'builtIn') return this.builtInRuns();
    return [...this.agentRuns(), ...this.builtInRuns()];
  });
  protected readonly segments = computed<Segment[]>(() => {
    const w = this.t().evaluate.runs.kinds;
    const agent = this.agentRuns().length;
    const builtIn = this.builtInRuns().length;
    return [
      { id: 'all', label: w.all, count: agent + builtIn || null },
      { id: 'agent', label: w.agent, count: agent || null },
      { id: 'builtIn', label: w.builtIn, count: builtIn || null },
    ];
  });
  protected readonly days = computed(() =>
    evaluationDays(this.t(), this.i18n.formats(), this.runs(), new Date()),
  );
  protected readonly options = computed(() =>
    this.modelOptions.hasValue() ? this.modelOptions.value() : null,
  );
  protected readonly pricesAsOf = computed(() => {
    const day = this.options()?.pricesAsOf;
    return day ? this.i18n.formats().date(day) : null;
  });

  /** What of the built-in evaluation changes the list: a run started, took more, stopped or ended. */
  private readonly builtInChange = computed(() => {
    const builtIn = this.pipeline.value()?.evaluate.builtIn;
    return builtIn
      ? [builtIn.state, builtIn.runId, builtIn.taken, builtIn.lastEnded?.runId].join('|')
      : null;
  });

  private readonly nextChange = injectNextChange();
  /** The pane of a built-in run shows the list: its buttons stay busy until the list is read again. */
  protected readonly readBuiltIns = (): Promise<void> => {
    const shown = this.nextChange(() =>
      this.builtIns.hasValue() ? this.builtIns.value() : this.builtIns.error(),
    );
    this.builtIns.reload();
    return shown;
  };

  /** The first state seen is the one the list was read in; only a later change reads it again. */
  constructor() {
    let seen: string | null = null;
    effect(() => {
      const change = this.builtInChange();
      if (change === null) return;
      const first = seen === null;
      seen = change;
      if (first) return;
      untracked(() => {
        if (this.builtIns.hasValue()) this.builtIns.reload();
      });
    });
  }
  private readonly ids = computed(() => this.days().flatMap((day) => day.rows.map((r) => r.id)));
  protected readonly current = computed(() => currentOf(this.ids(), this.selected()));
  protected readonly run = computed(
    () => this.runs().find((run) => run.id === this.current()) ?? null,
  );

  protected readonly title = computed(() => {
    const run = this.run();
    if (!run) return '';
    const started = new Date(run.startedAt);
    const f = this.i18n.formats();
    return `${dayLabel({ w: this.t().collect, f }, started, new Date())} ${f.time(started)}`;
  });
  protected readonly facts = computed(() => {
    const run = this.run();
    return run ? runFacts(this.t(), run) : [];
  });

  /** The runs, the stage and the names of the models come together, so nothing moves when they answer. */
  protected readonly ready = shownOnce(
    () =>
      !this.pipeline.loading() &&
      [this.filter, this.rating, this.builtIns].every(
        (list) => list.hasValue() || list.error() !== undefined,
      ) &&
      (this.modelOptions.hasValue() || this.modelOptions.error() !== undefined),
  );

  protected reload(): void {
    this.filter.reload();
    this.rating.reload();
    this.builtIns.reload();
  }

  /** A step that got back fewer verdicts than it gave out says so once, as a problem of its own. */
  protected shortBy(run: Run): AttentionItem | null {
    const missing = run.counters.taken - run.counters.submitted;
    if (run.status !== 'ok' || missing <= 0) return null;
    return {
      status: 'warn',
      label: this.t().evaluate.runs.status.warn,
      text: this.t().evaluate.runs.notReturnedLine(missing),
      fix: this.t().evaluate.nav.waiting,
      link: '/evaluate',
      queryParams: { view: 'waiting' },
    };
  }

  /**
   * The answers of the agent the server refused, on a run that did not fail. That the agent corrected them is known only
   * once the run is over and everything it took came back.
   */
  protected refusalsLine(run: Run): string {
    const w = this.t().evaluate.runs;
    const count = run.errors.length;
    const corrected = run.status === 'ok' && allCameBack(run);
    return corrected ? w.refusalsCorrected(count) : w.refusals(count);
  }

  protected readonly marks = computed<KvPair[]>(() =>
    markPairs(this.t().shared.runMarks, this.run()?.marks ?? []),
  );
  protected readonly step = step;

  protected readonly error = computed(() => {
    const error = this.filter.error() ?? this.rating.error() ?? this.builtIns.error();
    return error ? problemMessage(error, this.t().problem) : null;
  });

  protected onKey(event: KeyboardEvent): void {
    const action = listAction(event, this.ids(), this.current(), false);
    if (action?.kind !== 'select') return;
    event.preventDefault();
    this.pick.emit(action.id);
  }
}
