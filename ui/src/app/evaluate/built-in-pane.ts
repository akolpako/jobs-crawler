import { Component, computed, inject, input, output } from '@angular/core';
import { RouterLink } from '@angular/router';
import { usd } from '../api/money';
import { Run } from '../api/run';
import { I18n } from '../i18n/i18n';
import { Kv } from '../shared/kv/kv';
import { Pill, PillTone } from '../shared/pill/pill';
import { BuiltInRun, builtInFacts, builtInMarks, builtInSteps, tokens } from './built-in-run';

type Usage = BuiltInRun['usage'][number];

/** A column of the table of tokens and cost: its header and what a model's row shows in it. */
interface UsageColumn {
  readonly key: string;
  readonly header: string;
  readonly value: (usage: Usage) => string;
}

/**
 * The pane of a built-in run: how the models were chosen, the limits and why it ended, the vacancies by step, tokens
 * and cost by model, the vacancies it refused (links) and its errors. While the run goes it has Stop.
 */
@Component({
  selector: 'app-built-in-pane',
  imports: [Kv, Pill, RouterLink],
  template: `
    <div class="screen-head">
      <div>
        <h2>{{ title() }}</h2>
        <p>{{ w().builtInLead }}</p>
      </div>
      <app-pill [text]="statusText()" [tone]="tone()" />
    </div>
    @if (run().status === 'running') {
      <div class="actions">
        <button
          class="btn"
          type="button"
          [disabled]="builtIn().stopRequested || stopping()"
          (click)="stop.emit()"
        >
          {{ builtIn().stopRequested ? w().statusStopping : w().stop }}
        </button>
        <span class="note">{{ w().stopNote }}</span>
      </div>
    }
    <section>
      <app-kv [pairs]="facts()" />
      @if (marks().length > 0) {
        <p class="marks">
          @for (mark of marks(); track mark.text) {
            <app-pill [text]="mark.text" [tone]="mark.tone" />
          }
        </p>
      }
    </section>
    <section>
      <h4>{{ w().vacancies }}</h4>
      <app-kv [pairs]="steps()" />
    </section>
    <section>
      <h4>
        {{ w().tokens }}<small>{{ w().total(cost()) }}</small>
      </h4>
      @if (builtIn().usage.length > 0) {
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
              @for (row of usage(); track row.model) {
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
      } @else {
        <p class="note">{{ w().noTokens }}</p>
      }
      @if (pricesAsOf(); as day) {
        <p class="note">{{ t().settings.ai.prices(day) }}</p>
      }
    </section>
    @if (builtIn().refused.length > 0) {
      <section>
        <h4>
          {{ w().refused }}<small>{{ w().refusedNote(builtIn().refused.length) }}</small>
        </h4>
        <ul class="refused">
          @for (item of builtIn().refused; track item.vacancyId + item.stage) {
            <li>
              <a [routerLink]="['/vacancy', item.vacancyId]">{{ item.role ?? item.vacancyId }}</a>{{
                item.company ? ', ' + item.company : ''
              }}
              · {{ stepName(item.stage) }}
              <span>{{ item.reason }}</span>
            </li>
          }
        </ul>
      </section>
    }
    @if (run().errors.length > 0) {
      <section>
        <h4>{{ run().status === 'failed' ? w().errors : w().notes }}</h4>
        @for (error of run().errors; track $index) {
          <p class="notice-error message">{{ error }}</p>
        }
      </section>
    }
  `,
  styleUrl: './evaluate.css',
  styles: `
    .actions {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 12px;
      margin: 12px 0 0;
    }
    .marks {
      display: flex;
      gap: 8px;
      margin: 8px 0 0;
    }
    .refused {
      margin: 0;
      padding: 0;
      list-style: none;
    }
    .refused li {
      padding: 8px 0;
      border-top: 1px solid var(--line);
    }
    .refused li:first-child {
      border-top: 0;
    }
    .refused span {
      display: block;
      color: var(--muted);
      font-size: var(--t-meta);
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
    .model {
      font-family: var(--font-num);
      font-size: var(--t-meta);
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

  readonly run = input.required<Run>();
  readonly builtIn = input.required<BuiltInRun>();
  /** Such as `Today 09:12`. */
  readonly title = input.required<string>();
  /** The day of the price table, already in words; `null` before it is read. */
  readonly pricesAsOf = input<string | null>(null);
  /** A stop request is on its way. */
  readonly stopping = input(false);
  /** Stop was pressed. */
  readonly stop = output();

  protected readonly facts = computed(() => builtInFacts(this.t(), this.run(), this.builtIn()));
  protected readonly marks = computed(() => builtInMarks(this.t(), this.run()));
  protected readonly steps = computed(() =>
    builtInSteps(this.t(), this.i18n.formats(), this.builtIn()),
  );
  protected readonly cost = computed(() => usd(this.builtIn().costUsd));

  protected readonly statusText = computed(() => {
    const run = this.run();
    if (run.status === 'running') {
      return this.builtIn().stopRequested ? this.w().statusStopping : this.w().status.run;
    }
    return run.status === 'failed' ? this.w().status.fail : this.w().status.ok;
  });
  protected readonly tone = computed<PillTone>(() => {
    const status = this.run().status;
    if (status === 'running') return 'violet';
    return status === 'failed' ? 'red' : 'ok';
  });

  protected readonly columns = computed<readonly UsageColumn[]>(() => {
    const c = this.w().columns;
    const f = this.i18n.formats();
    return [
      { key: 'model', header: c.model, value: (usage) => usage.model },
      { key: 'cost', header: c.cost, value: (usage) => usd(usage.costUsd) },
      { key: 'input', header: c.input, value: (usage) => tokens(f, usage.inputTokens) },
      { key: 'output', header: c.output, value: (usage) => tokens(f, usage.outputTokens) },
      {
        key: 'cacheWrite',
        header: c.cacheWrite,
        value: (usage) => tokens(f, usage.cacheWriteTokens),
      },
      { key: 'cacheRead', header: c.cacheRead, value: (usage) => tokens(f, usage.cacheReadTokens) },
      { key: 'searches', header: c.searches, value: (usage) => f.number(usage.webSearches) },
    ];
  });
  protected readonly usage = computed(() => {
    const numbers = this.columns().slice(1);
    return this.builtIn().usage.map((usage) => ({
      model: usage.model,
      cells: numbers.map((column) => ({
        key: column.key,
        header: column.header,
        value: column.value(usage),
      })),
    }));
  });

  protected stepName(stage: string): string {
    return stage === 'rating' ? this.t().evaluate.steps.rating : this.t().evaluate.steps.filter;
  }
}
