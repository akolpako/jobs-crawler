import { Component, computed, inject, input, linkedSignal, output } from '@angular/core';
import { RouterLink } from '@angular/router';
import { JobsApi } from '../api/jobs-api';
import { ModelOptions } from '../api/model';
import { ModelCalls } from '../api/model-calls';
import { usd } from '../api/money';
import { problemMessage } from '../api/problem';
import { Run } from '../api/run';
import { I18n } from '../i18n/i18n';
import { Kv } from '../shared/kv/kv';
import { Pill } from '../shared/pill/pill';
import { Tip } from '../shared/tip/tip';
import { WriteControl } from '../shared/writes';
import { More } from '../shared/more/more';
import { StatusIcon } from '../shared/status-icon/status-icon';
import { LoadProblem } from '../shared/load-problem/load-problem';
import { AttentionList } from '../digest/attention/attention';
import { builtInFailed } from '../digest/attention-view';
import { StageAct } from '../shell/stage/stage-view';
import { BuiltInRun, builtInFacts, builtInModels, builtInSteps, tokens } from './built-in-run';
import { otherPlacesCalls, retryPairs, vacancyAttempts } from './call-history';
import { ModelAnswer } from './model-answer';
import { WrongPlaces } from './wrong-places';

type Usage = BuiltInRun['usage'][number];

/** A column of the table of tokens and cost: its header and what a model's row shows in it. */
interface UsageColumn {
  readonly key: string;
  readonly header: string;
  readonly value: (usage: Usage) => string;
  /** The count behind the cell: a zero leaves it empty, and a column of zeros is left out. */
  readonly count?: (usage: Usage) => number;
}

/**
 * The pane of a built-in run: Stop while it goes, a failure as one sentence with the button of the fix, who ran it
 * and why it ended when that is not the plain end, the model of each task, the steps that took something, the total cost
 * with the tokens by model under More, the calls the run asked again by reason, the places not taken in calls that
 * stand under no skipped vacancy, and the vacancies it skipped (links) with what each call to the model said about
 * them. The part from the retries on waits for the journal of calls, so nothing moves once it is drawn.
 */
@Component({
  selector: 'app-built-in-pane',
  imports: [
    Kv,
    Pill,
    RouterLink,
    Tip,
    More,
    AttentionList,
    StatusIcon,
    WriteControl,
    LoadProblem,
    ModelAnswer,
    WrongPlaces,
  ],
  template: `
    <div class="screen-head">
      <div>
        <h2>{{ title() }}</h2>
      </div>
      @if (run().status === 'running') {
        <app-pill [text]="statusText()" tone="violet" />
      }
    </div>
    @if (run().status === 'running') {
      <div class="actions">
        <button
          class="btn"
          type="button"
          [disabled]="builtIn().stopRequested"
          [appWrite]="busy().includes('stop')"
          [appTip]="w().stopNote"
          (click)="stop.emit()"
        >
          {{ builtIn().stopRequested ? w().statusStopping : w().stop }}
        </button>
      </div>
    }
    @if (problem(); as item) {
      <section>
        <app-attention [items]="[item]" [busy]="busy()" (acted)="acted.emit($event)" />
        @if (builtIn().stopReason === 'fault') {
          <p class="fault-log">
            {{ w().faultLog }} <code>{{ logCommand }}</code>
          </p>
        }
      </section>
    }
    <section>
      <app-kv [pairs]="facts()" />
    </section>
    <section class="models">
      <h4>{{ w().models }}</h4>
      @if (models().length > 0) {
        <app-kv [pairs]="models()" />
      } @else {
        <p class="note">{{ noModels() }}</p>
      }
    </section>
    @if (steps().length > 0) {
      <section>
        <h4>{{ w().vacancies }}</h4>
        <app-kv [pairs]="steps()" />
      </section>
    }
    @if (builtIn().usage.length > 0) {
      <section>
        <h4 class="cost-head">
          {{ w().tokens
          }}<small class="dotted" [appTip]="pricesNote()" tipReach>{{ total() }}</small>
          @if (over(); as text) {
            <app-pill class="wrap" [text]="text" tone="warn" />
          }
        </h4>
        <app-more [label]="w().more">
          <div class="usage-wrap">
            <table class="usage">
              <caption class="sr-only">
                {{
                  w().tokens
                }}
              </caption>
              <thead>
                <tr>
                  @for (column of columns(); track column.key) {
                    <th scope="col" [class.num]="column.key !== 'model'">{{ column.header }}</th>
                  }
                </tr>
              </thead>
              <tbody>
                @for (row of usage(); track row.provider + row.model) {
                  <tr>
                    <th scope="row" class="model">{{ row.model }}</th>
                    @for (cell of row.cells; track cell.key) {
                      <td class="num" [attr.data-label]="cell.header">{{ cell.value }}</td>
                    }
                  </tr>
                }
              </tbody>
            </table>
          </div>
        </app-more>
      </section>
    }
    @if (journal.error(); as error) {
      <section>
        <app-load-problem [text]="journalProblem(error)" (retried)="journal.reload()" />
      </section>
    }
    @if (journalRead()) {
      @if (retries().length > 0) {
        <section>
          <h4>
            {{ h().retries }}
            <app-status-icon kind="info" [label]="h().retriesNote" reach />
          </h4>
          <app-kv [pairs]="retries()" />
        </section>
      }
      @if (otherPlaces().length > 0) {
        <section class="places-not-taken">
          <h4>{{ h().placesNotTaken }}</h4>
          <ul class="calls">
            @for (call of otherPlaces(); track call.callId) {
              <li>
                <span class="head">{{ call.head }}</span>
                <app-wrong-places [places]="call.places" />
              </li>
            }
          </ul>
        </section>
      }
      @if (refused().length > 0) {
        <section>
          <h4>
            {{ w().refused }}<small>{{ refused().length }}</small>
            <app-status-icon
              kind="info"
              [label]="byAgent() ? w().refusedNoteByAgent : w().refusedNote"
              reach
            />
          </h4>
          <ul class="refused">
            @for (item of refused(); track item.vacancyId + item.stage) {
              <li>
                <a class="link" [routerLink]="['/vacancy', item.vacancyId]">{{
                  item.role ?? item.vacancyId
                }}</a>{{ item.company ? ', ' + item.company : '' }} · {{ stepName(item.stage) }}
                <span class="reason">{{ item.reason }}</span>
                @if (item.attempts.length > 0) {
                  <ol class="attempts">
                    @for (attempt of item.attempts; track attempt.callId) {
                      <li>
                        <span class="head">{{ attempt.head }}</span>: {{ attempt.answer }}
                        @if (attempt.fate) {
                          <span class="fate">{{ attempt.fate }}</span>
                        }
                        @if (attempt.places.length > 0) {
                          <span class="places-label">{{ h().placesNotTaken }}:</span>
                          <app-wrong-places [places]="attempt.places" />
                        }
                        @if (attempt.kept) {
                          <app-model-answer [runId]="run().id" [callId]="attempt.callId" />
                        }
                      </li>
                    }
                  </ol>
                }
              </li>
            }
          </ul>
        </section>
      }
      @if (run().status !== 'failed' && run().errors.length > 0) {
        <section>
          <h4>{{ w().notes }}</h4>
          @for (error of run().errors; track $index) {
            <p class="notice-error message">{{ error }}</p>
          }
        </section>
      }
    }
  `,
  styleUrl: './evaluate.css',
  styles: `
    .screen-head + .actions,
    .screen-head + section {
      margin-top: 18px;
    }
    .fault-log {
      margin: 4px 0 0;
      padding: 0 4px 0 32px;
      color: var(--muted);
      font-size: var(--t-meta);
    }
    /* One click takes the whole command. */
    .fault-log code {
      white-space: nowrap;
      user-select: all;
    }
    /* Under 900px the row above has no side padding: the line stays under its sentence. */
    @media (max-width: 899px) {
      .fault-log {
        padding: 0 0 0 28px;
      }
    }
    /* The total stays in one piece; on a narrow pane the mark takes the next line whole, from the left edge. */
    .cost-head {
      display: flex;
      flex-wrap: wrap;
      align-items: baseline;
      gap: 4px 6px;
    }
    .cost-head small {
      margin-left: 0;
      white-space: nowrap;
    }
    h4 app-status-icon {
      margin-left: 6px;
      vertical-align: -3px;
    }
    .refused,
    .calls {
      margin: 0;
      padding: 0;
      list-style: none;
    }
    .calls {
      font-size: var(--t-meta);
    }
    .calls li + li {
      margin-top: 6px;
    }
    .refused li {
      padding: 8px 0;
      border-top: 1px solid var(--line);
    }
    .refused li:first-child {
      border-top: 0;
    }
    .refused .reason {
      display: block;
      color: var(--muted);
      font-size: var(--t-meta);
    }
    .attempts {
      margin: 6px 0 0;
      padding: 0 0 0 12px;
      border-left: 2px solid var(--line);
      list-style: none;
      font-size: var(--t-meta);
    }
    .attempts li + li {
      margin-top: 6px;
    }
    .attempts .head,
    .calls .head {
      font-weight: 500;
    }
    .attempts .places-label {
      display: block;
    }
    .attempts .fate {
      display: block;
      color: var(--muted);
      overflow-wrap: anywhere;
    }
    /* Every column is seen without scrolling: a narrow pane, as on a phone, gives each model a block of its own. */
    .usage-wrap {
      margin-top: 12px;
      border-block: 1px solid var(--line);
      container-type: inline-size;
    }
    .usage {
      width: 100%;
      border-collapse: collapse;
      font-size: var(--t-body);
    }
    .usage th,
    .usage td {
      padding: 8px 6px;
      text-align: left;
      vertical-align: top;
    }
    .usage thead th {
      color: var(--muted);
      font-size: var(--t-meta);
      font-weight: 500;
      border-bottom: 1px solid var(--line);
    }
    .usage tbody tr + tr > * {
      border-top: 1px solid var(--line);
    }
    .usage .num {
      text-align: right;
      font-variant-numeric: tabular-nums;
      white-space: nowrap;
    }
    .usage thead .num {
      white-space: normal;
    }
    /* A model id is a name, not code: it keeps the font of the text. */
    .model {
      font-weight: 400;
      overflow-wrap: anywhere;
    }
    @container (max-width: 479px) {
      .usage thead {
        position: absolute;
        width: 1px;
        height: 1px;
        overflow: hidden;
        clip-path: inset(50%);
      }
      .usage tbody tr {
        display: grid;
        grid-template-columns: repeat(auto-fill, minmax(96px, 1fr));
        gap: 4px 12px;
        padding: 8px 0;
      }
      .usage tbody tr + tr {
        border-top: 1px solid var(--line);
      }
      .usage tbody tr + tr > * {
        border-top: 0;
      }
      .usage tbody th {
        grid-column: 1 / -1;
        padding: 0;
      }
      .usage tbody td {
        display: flex;
        justify-content: space-between;
        gap: 8px;
        padding: 0;
      }
      .usage tbody td:empty {
        display: none;
      }
      .usage tbody td::before {
        content: attr(data-label);
        color: var(--muted);
        font-size: var(--t-meta);
      }
    }
  `,
})
export class BuiltInPane {
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly w = computed(() => this.t().evaluate.runs);
  protected readonly h = computed(() => this.w().history);
  protected readonly logCommand = 'docker compose logs app';
  private readonly api = inject(JobsApi);

  readonly run = input.required<Run>();
  readonly builtIn = input.required<BuiltInRun>();
  /** Such as `Today 09:12`. */
  readonly title = input.required<string>();
  /** The day of the price table, already in words; `null` before it is read. */
  readonly pricesAsOf = input<string | null>(null);
  /** What names the models of the tasks; `null` before it is read. */
  readonly options = input<ModelOptions | null>(null);
  /** The acts that are being sent: Stop and the button of the fix are busy. */
  readonly busy = input<readonly StageAct[]>([]);
  /** Evaluate is left to the agent, so a stopped run has no button that starts it again. */
  readonly byAgent = input(false);
  /** Stop was pressed. */
  readonly stop = output();
  /** The button of a stopped run that starts it again was pressed. */
  readonly acted = output<StageAct>();

  protected readonly facts = computed(() => builtInFacts(this.t(), this.run(), this.builtIn()));
  protected readonly models = computed(() =>
    builtInModels(this.t(), this.run(), this.builtIn(), this.options()),
  );
  protected readonly noModels = computed(() =>
    this.run().status === 'running' ? this.w().notChosen : this.w().noModels,
  );
  protected readonly steps = computed(() => builtInSteps(this.t(), this.builtIn()));
  protected readonly cost = computed(() => usd(this.builtIn().costUsd));

  /** Read again when the run changes what it holds: it ends, or skips one more vacancy. */
  private readonly journalKey = computed(
    () => `${this.run().status}-${this.builtIn().refused.length}`,
  );
  protected readonly journal = this.api.modelCalls(() => ({
    id: this.run().id,
    key: this.journalKey(),
  }));
  /** What the journal last answered for this run: a read again keeps it drawn until the new answer comes. */
  private readonly held = linkedSignal<
    { readonly id: string; readonly value: ModelCalls | undefined },
    ModelCalls | undefined
  >({
    source: () => ({
      id: this.run().id,
      value: this.journal.hasValue() ? this.journal.value() : undefined,
    }),
    computation: (source, previous) =>
      source.value ?? (previous?.source.id === source.id ? previous.value : undefined),
  });
  protected readonly journalRead = computed(() => !!this.held() || !!this.journal.error());
  private readonly calls = computed(() => this.held()?.calls ?? []);
  protected readonly retries = computed(() =>
    retryPairs(this.h(), this.i18n.formats(), this.t().evaluate.steps, this.held()?.retries ?? []),
  );
  protected readonly refused = computed(() =>
    this.builtIn().refused.map((item) => ({
      ...item,
      attempts: vacancyAttempts(this.h(), this.calls(), item.vacancyId, item.stage),
    })),
  );
  protected readonly otherPlaces = computed(() => {
    const shown = this.refused().flatMap((item) => item.attempts.map((attempt) => attempt.callId));
    return otherPlacesCalls(this.h(), this.calls(), new Set(shown));
  });

  protected readonly statusText = computed(() =>
    this.builtIn().stopRequested ? this.w().statusStopping : this.w().status.run,
  );
  /** A run that failed says why in one sentence with the button of the fix; its last error is the one that ended it. */
  protected readonly problem = computed(() => {
    const run = this.run();
    if (run.status !== 'failed') return null;
    const failed = builtInFailed(
      this.t(),
      this.builtIn().stopReason ?? '',
      run.errors.at(-1) ?? null,
      this.builtIn().failed,
    );
    return this.byAgent() && failed.act === 'evaluate'
      ? { ...failed, act: undefined, fix: undefined }
      : failed;
  });
  /** `total $0.37`, and the money limit of a run that has one. */
  protected readonly total = computed(() => {
    const limit = this.builtIn().limits.costUsd;
    return this.w().total(this.cost(), limit > 0 ? usd(limit) : null);
  });
  /** How far the spend went over the money limit, in words; `null` under half a cent, which would read `$0.00`. */
  protected readonly over = computed(() => {
    const { costUsd, limits } = this.builtIn();
    if (costUsd === null || limits.costUsd <= 0) return null;
    const by = costUsd - limits.costUsd;
    return by >= 0.005 ? this.w().over(usd(by)) : null;
  });
  protected readonly pricesNote = computed(() => {
    const day = this.pricesAsOf();
    return day ? this.w().prices(day) : null;
  });

  protected readonly columns = computed<readonly UsageColumn[]>(() => {
    const c = this.w().columns;
    const f = this.i18n.formats();
    const all: readonly UsageColumn[] = [
      { key: 'model', header: c.model, value: (usage) => usage.model },
      { key: 'cost', header: c.cost, value: (usage) => usd(usage.costUsd) },
      {
        key: 'input',
        header: c.input,
        value: (usage) => tokens(f, usage.inputTokens),
        count: (usage) => usage.inputTokens,
      },
      {
        key: 'output',
        header: c.output,
        value: (usage) => tokens(f, usage.outputTokens),
        count: (usage) => usage.outputTokens,
      },
      {
        key: 'cacheWrite',
        header: c.cacheWrite,
        value: (usage) => tokens(f, usage.cacheWriteTokens),
        count: (usage) => usage.cacheWriteTokens,
      },
      {
        key: 'cacheRead',
        header: c.cacheRead,
        value: (usage) => tokens(f, usage.cacheReadTokens),
        count: (usage) => usage.cacheReadTokens,
      },
      {
        key: 'searches',
        header: c.searches,
        value: (usage) => f.number(usage.webSearches),
        count: (usage) => usage.webSearches,
      },
    ];
    return all.filter((column) => this.anyCounted(column));
  });
  protected readonly usage = computed(() => {
    const numbers = this.columns().slice(1);
    return this.builtIn().usage.map((usage) => ({
      provider: usage.provider,
      model: usage.model,
      cells: numbers.map((column) => ({
        key: column.key,
        header: column.header,
        value: column.count?.(usage) === 0 ? '' : column.value(usage),
      })),
    }));
  });

  private anyCounted(column: UsageColumn): boolean {
    const count = column.count;
    return !count || this.builtIn().usage.some((usage) => count(usage) > 0);
  }

  protected journalProblem(error: unknown): string {
    return problemMessage(error, this.t().problem);
  }

  protected stepName(stage: string): string {
    return stage === 'rating' ? this.t().evaluate.steps.rating : this.t().evaluate.steps.filter;
  }
}
