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
import { Pill, PillTone } from '../shared/pill/pill';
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

const PILL: Record<StatusKind, PillTone> = {
  ok: 'ok',
  warn: 'warn',
  fail: 'red',
  idle: 'neutral',
  run: 'violet',
};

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
      title: `${at}, ${step(t, run)}`,
      summary: w.returned(run.counters.submitted, run.counters.taken),
      took,
    };
  }
  return {
    id: run.id,
    status,
    statusText: w.status[status],
    title: `${at},`,
    badge: {
      text: w.builtIn,
      hint: w.builtInHint,
      after: t.settings.ai.providers[builtIn.provider],
    },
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

/** The pane of one run: what it took and returned, its marks and errors. */
export function runFacts(t: Catalog, f: Formats, run: Run): KvPair[] {
  const w = t.evaluate.runs;
  return [
    { label: w.step, value: step(t, run) },
    {
      label: w.duration,
      value: run.finishedAt
        ? duration(t.collect, run.startedAt, run.finishedAt)
        : t.collect.result.running,
    },
    { label: w.taken, value: f.number(run.counters.taken) },
    { label: w.returnedLabel, value: f.number(run.counters.submitted) },
    {
      label: w.notReturned,
      value: f.number(Math.max(0, run.counters.taken - run.counters.submitted)),
    },
  ];
}

/** The evaluation runs as a list by day; one starts when the agent takes its first batch of a step. */
@Component({
  selector: 'app-evaluation-runs-view',
  imports: [Sheet, RunList, EmptyState, Kv, Pill, KeyHints, Toolbar, BuiltInPane],
  template: `
    <app-sheet variant="split" [stackPane]="true" [paneLabel]="t().evaluate.runs.pane">
      <div list>
        <div class="screen-head">
          <div>
            <h2>{{ t().evaluate.nav.runs }}</h2>
            <p>{{ t().evaluate.runs.lead }}</p>
          </div>
        </div>
        @if (error(); as message) {
          <p class="notice-error message" role="alert">{{ message }}</p>
        }
        <app-toolbar
          [segments]="segments()"
          [segmentsLabel]="t().evaluate.runs.kindsLabel"
          [(selected)]="kind"
        />
        @if (filter.hasValue() && rating.hasValue() && builtIns.hasValue()) {
          @if (days().length > 0) {
            <div class="list">
              <app-run-list [days]="days()" [current]="current()" (picked)="pick.emit($event)" />
            </div>
          } @else {
            <div class="list-empty">
              <app-empty-state
                [title]="t().evaluate.runs.emptyTitle"
                [text]="t().evaluate.runs.emptyText"
              />
            </div>
          }
        } @else if (filter.isLoading() || rating.isLoading() || builtIns.isLoading()) {
          <p class="note" role="status">{{ t().common.loading }}</p>
        }
      </div>
      <div pane>
        @if (run()?.builtIn; as builtIn) {
          <app-built-in-pane
            [run]="run()!"
            [builtIn]="builtIn"
            [title]="title()"
            [pricesAsOf]="pricesAsOf()"
            [stopping]="pipeline.starting()"
            (stop)="pipeline.stopEvaluation(run()!.id)"
          />
        } @else if (run(); as run) {
          <div class="screen-head">
            <div>
              <h2>{{ title() }}</h2>
              <p>{{ t().evaluate.runs.stepByAgent(step(t(), run)) }}</p>
            </div>
            <app-pill [text]="statusText(run)" [tone]="tone(run)" />
          </div>
          <section>
            <app-kv [pairs]="facts()" />
          </section>
          @if (marks().length > 0) {
            <section>
              <h4>{{ t().evaluate.runs.marks }}</h4>
              <app-kv [pairs]="marks()" />
            </section>
          }
          @if (run.errors.length > 0) {
            <section>
              <h4>{{ t().evaluate.runs.errors }}</h4>
              @for (error of run.errors; track $index) {
                <p class="notice-error message">{{ error }}</p>
              }
            </section>
          }
        } @else {
          <p class="pane-empty">{{ t().evaluate.runs.pick }}</p>
        }
      </div>
      <app-key-hints keys [hints]="keys()" />
    </app-sheet>
  `,
  styleUrl: './evaluate.css',
  styles: `
    .list {
      margin-top: 16px;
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
  private readonly choices = this.api.modelChoices(() => 0);
  protected readonly kind = signal<string>('all' satisfies RunKind);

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
      { id: 'all', label: w.all, count: agent + builtIn },
      { id: 'agent', label: w.agent, count: agent },
      { id: 'builtIn', label: w.builtIn, count: builtIn },
    ];
  });
  protected readonly days = computed(() =>
    evaluationDays(this.t(), this.i18n.formats(), this.runs(), new Date()),
  );
  protected readonly pricesAsOf = computed(() => {
    const day = this.choices.hasValue() ? this.choices.value().pricesAsOf : null;
    return day ? this.i18n.formats().date(day) : null;
  });

  /** What of the built-in evaluation changes the list: a run started, took more, stopped or ended. */
  private readonly builtInChange = computed(() => {
    const builtIn = this.pipeline.value()?.evaluate.builtIn;
    return builtIn
      ? [builtIn.state, builtIn.runId, builtIn.taken, builtIn.lastEnded?.runId].join('|')
      : null;
  });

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
    return run ? runFacts(this.t(), this.i18n.formats(), run) : [];
  });
  protected readonly marks = computed<KvPair[]>(() =>
    markPairs(this.t().shared.runMarks, this.run()?.marks ?? []),
  );
  protected readonly step = step;

  protected readonly error = computed(() => {
    const error = this.filter.error() ?? this.rating.error() ?? this.builtIns.error();
    return error ? problemMessage(error, this.t().problem) : null;
  });

  protected statusText(run: Run): string {
    return this.t().evaluate.runs.status[evaluationStatus(run)];
  }

  protected tone(run: Run): PillTone {
    return PILL[evaluationStatus(run)];
  }

  protected onKey(event: KeyboardEvent): void {
    const action = listAction(event, this.ids(), this.current(), false);
    if (action?.kind !== 'select') return;
    event.preventDefault();
    this.pick.emit(action.id);
  }
}
