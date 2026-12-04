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
import { I18n } from '../i18n/i18n';
import { Sheet } from '../shared/sheet/sheet';
import { StatusKind } from '../shared/status-icon/status-icon';
import { currentOf, listAction, RUN_KEYS } from './list-keys';

const TIME = new Intl.DateTimeFormat('en-GB', {
  hour: '2-digit',
  minute: '2-digit',
  hourCycle: 'h23',
});
const STATUS_TEXT: Record<StatusKind, string> = {
  run: 'Running',
  idle: 'Did not run',
  fail: 'Failed',
  warn: 'Finished with a problem',
  ok: 'Succeeded',
};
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

function step(run: Run): string {
  return run.stage === 'rating' ? 'Rating' : 'Filter';
}

/** Records of both evaluation steps, newest first, grouped by the day they began. */
export function evaluationDays(runs: readonly Run[], now: Date): RunDay[] {
  const days: { day: string; rows: RunRow[] }[] = [];
  for (const run of [...runs].sort((a, b) => Date.parse(b.startedAt) - Date.parse(a.startedAt))) {
    const day = dayLabel(new Date(run.startedAt), now);
    const status = evaluationStatus(run);
    const row: RunRow = {
      id: run.id,
      status,
      statusText: STATUS_TEXT[status],
      title: `${TIME.format(new Date(run.startedAt))}, ${step(run)}`,
      summary: `${run.counters.submitted} of ${run.counters.taken} returned`,
      took: run.finishedAt ? duration(run.startedAt, run.finishedAt) : 'running',
    };
    const last = days.at(-1);
    if (last?.day === day) last.rows.push(row);
    else days.push({ day, rows: [row] });
  }
  return days;
}

/** The pane of one run: what it took and returned, its marks and errors. */
export function runFacts(run: Run): KvPair[] {
  return [
    { label: 'Step', value: step(run) },
    {
      label: 'Duration',
      value: run.finishedAt ? duration(run.startedAt, run.finishedAt) : 'running',
    },
    { label: 'Taken', value: run.counters.taken },
    { label: 'Returned', value: run.counters.submitted },
    { label: 'Not returned', value: Math.max(0, run.counters.taken - run.counters.submitted) },
  ];
}

/** The evaluation runs as a list by day; one starts when the agent takes its first batch of a step. */
@Component({
  selector: 'app-evaluation-runs-view',
  imports: [Sheet, RunList, EmptyState, Kv, Pill, KeyHints],
  template: `
    <app-sheet variant="split" [stackPane]="true" paneLabel="Selected run">
      <div list>
        <div class="screen-head">
          <div>
            <h2>Runs</h2>
            <p>
              A run starts when the agent takes its first batch of a step and ends when the queue is
              empty or its last batch expires.
            </p>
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
                title="No evaluation runs yet"
                text="Run /jobs evaluate in Claude Code."
              />
            </div>
          }
        } @else if (filter.isLoading() || rating.isLoading()) {
          <p class="note" role="status">Loading…</p>
        }
      </div>
      <div pane>
        @if (run(); as run) {
          <div class="screen-head">
            <div>
              <h2>{{ title() }}</h2>
              <p>{{ step(run) }} step, started by the agent.</p>
            </div>
            <app-pill [text]="statusText(run)" [tone]="tone(run)" />
          </div>
          <section>
            <app-kv [pairs]="facts()" />
          </section>
          @if (marks().length > 0) {
            <section>
              <h4>Marks</h4>
              <app-kv [pairs]="marks()" />
            </section>
          }
          @if (run.errors.length > 0) {
            <section>
              <h4>Errors</h4>
              @for (error of run.errors; track $index) {
                <p class="notice-error message">{{ error }}</p>
              }
            </section>
          }
        } @else {
          <p class="pane-empty">Pick a run to see it here.</p>
        }
      </div>
      <app-key-hints keys [hints]="keys" />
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
  private readonly t = inject(I18n).t;

  /** The run selected in the query; the newest when absent or unknown. */
  readonly selected = input<string | null>(null);
  /** The id of the run to select. */
  readonly pick = output<string>();

  protected readonly keys = RUN_KEYS;
  protected readonly filter = this.api.evaluationRuns('filter');
  protected readonly rating = this.api.evaluationRuns('rating');

  private readonly runs = computed(() => [
    ...(this.filter.hasValue() ? this.filter.value().items : []),
    ...(this.rating.hasValue() ? this.rating.value().items : []),
  ]);
  protected readonly days = computed(() => evaluationDays(this.runs(), new Date()));
  private readonly ids = computed(() => this.days().flatMap((day) => day.rows.map((r) => r.id)));
  protected readonly current = computed(() => currentOf(this.ids(), this.selected()));
  protected readonly run = computed(
    () => this.runs().find((run) => run.id === this.current()) ?? null,
  );

  protected readonly title = computed(() => {
    const run = this.run();
    if (!run) return '';
    const started = new Date(run.startedAt);
    return `${dayLabel(started, new Date())} ${TIME.format(started)}`;
  });
  protected readonly facts = computed(() => {
    const run = this.run();
    return run ? runFacts(run) : [];
  });
  protected readonly marks = computed<KvPair[]>(() =>
    markPairs(this.t().shared.runMarks, this.run()?.marks ?? []),
  );
  protected readonly step = step;

  protected readonly error = computed(() => {
    const error = this.filter.error() ?? this.rating.error();
    return error ? problemMessage(error) : null;
  });

  protected statusText(run: Run): string {
    return STATUS_TEXT[evaluationStatus(run)];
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
