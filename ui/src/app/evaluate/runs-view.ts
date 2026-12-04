import { Component, computed, inject, input, output } from '@angular/core';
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

const PILL: Record<StatusKind, PillTone> = {
  ok: 'ok',
  warn: 'warn',
  fail: 'red',
  idle: 'neutral',
  run: 'violet',
};

/** Running, failed, short (fewer returned than taken: a batch ran out) or ok. */
export function evaluationStatus(run: Run): StatusKind {
  if (run.status === 'running') return 'run';
  if (run.status === 'failed') return 'fail';
  return run.counters.submitted < run.counters.taken ? 'warn' : 'ok';
}

function step(t: Catalog, run: Run): string {
  return run.stage === 'rating' ? t.evaluate.steps.rating : t.evaluate.steps.filter;
}

/** Records of both evaluation steps, newest first, grouped by the day they began. */
export function evaluationDays(t: Catalog, f: Formats, runs: readonly Run[], now: Date): RunDay[] {
  const words = { w: t.collect, f };
  const w = t.evaluate.runs;
  const days: { day: string; rows: RunRow[] }[] = [];
  for (const run of [...runs].sort((a, b) => Date.parse(b.startedAt) - Date.parse(a.startedAt))) {
    const day = dayLabel(words, new Date(run.startedAt), now);
    const status = evaluationStatus(run);
    const row: RunRow = {
      id: run.id,
      status,
      statusText: w.status[status],
      title: `${f.time(new Date(run.startedAt))}, ${step(t, run)}`,
      summary: w.returned(run.counters.submitted, run.counters.taken),
      took: run.finishedAt
        ? duration(t.collect, run.startedAt, run.finishedAt)
        : t.collect.result.running,
    };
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
  imports: [Sheet, RunList, EmptyState, Kv, Pill, KeyHints],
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
        @if (filter.hasValue() && rating.hasValue()) {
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
        } @else if (filter.isLoading() || rating.isLoading()) {
          <p class="note" role="status">{{ t().common.loading }}</p>
        }
      </div>
      <div pane>
        @if (run(); as run) {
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
  protected readonly filter = this.api.evaluationRuns('filter');
  protected readonly rating = this.api.evaluationRuns('rating');

  private readonly runs = computed(() => [
    ...(this.filter.hasValue() ? this.filter.value().items : []),
    ...(this.rating.hasValue() ? this.rating.value().items : []),
  ]);
  protected readonly days = computed(() =>
    evaluationDays(this.t(), this.i18n.formats(), this.runs(), new Date()),
  );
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
    const error = this.filter.error() ?? this.rating.error();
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
