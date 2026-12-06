import { Component, computed, inject, input, output } from '@angular/core';
import { RouterLink } from '@angular/router';
import { usd } from '../api/money';
import { Run } from '../api/run';
import { I18n } from '../i18n/i18n';
import { CellTemplate, Column, DataTable, TableRow } from '../shared/data-table/data-table';
import { Kv } from '../shared/kv/kv';
import { Pill, PillTone } from '../shared/pill/pill';
import {
  BuiltInRun,
  builtInFacts,
  builtInMarks,
  builtInSteps,
  Preferred,
  tokens,
} from './built-in-run';

type Usage = BuiltInRun['usage'][number];

/**
 * The pane of a built-in run: how the models were chosen, the limits and why it ended, the vacancies by step, tokens
 * and cost by model, the vacancies it refused (links) and its errors. While the run goes it has Stop.
 */
@Component({
  selector: 'app-built-in-pane',
  imports: [Kv, Pill, DataTable, CellTemplate, RouterLink],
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
        <app-data-table [caption]="w().tokens" [columns]="columns()" [rows]="usage()">
          <ng-template appCell="model" let-row>
            <span class="model">{{ asUsage(row).model }}</span>
          </ng-template>
        </app-data-table>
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
              <a [routerLink]="['/vacancy', item.vacancyId]">{{ item.vacancyId }}</a>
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
    .model {
      font-family: var(--font-num);
      font-size: var(--t-meta);
      white-space: nowrap;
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
  /** The models the tiers prefer now; nothing named before they are read. */
  readonly preferred = input<Preferred>({ small: null, large: null });
  /** The day of the price table, already in words; `null` before it is read. */
  readonly pricesAsOf = input<string | null>(null);
  /** A stop request is on its way. */
  readonly stopping = input(false);
  /** Stop was pressed. */
  readonly stop = output();

  protected readonly facts = computed(() =>
    builtInFacts(this.t(), this.run(), this.builtIn(), this.preferred()),
  );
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

  protected readonly columns = computed<readonly Column[]>(() => {
    const c = this.w().columns;
    // The cost follows the model, so it is seen where the table is wider than the pane and the rest scrolls.
    return [
      { key: 'model', header: c.model },
      { key: 'cost', header: c.cost, num: true },
      { key: 'input', header: c.input, num: true },
      { key: 'output', header: c.output, num: true },
      { key: 'cacheWrite', header: c.cacheWrite, num: true, wide: true },
      { key: 'cacheRead', header: c.cacheRead, num: true, wide: true },
      { key: 'searches', header: c.searches, num: true },
    ];
  });
  protected readonly usage = computed<TableRow<unknown>[]>(() => {
    const f = this.i18n.formats();
    return this.builtIn().usage.map((usage) => ({
      key: usage.model,
      data: {
        ...usage,
        input: tokens(f, usage.inputTokens),
        output: tokens(f, usage.outputTokens),
        cacheWrite: tokens(f, usage.cacheWriteTokens),
        cacheRead: tokens(f, usage.cacheReadTokens),
        searches: f.number(usage.webSearches),
        cost: usd(usage.costUsd),
      },
    }));
  });

  protected asUsage(row: unknown): Usage {
    return row as Usage;
  }

  protected stepName(stage: string): string {
    return stage === 'rating' ? this.t().evaluate.steps.rating : this.t().evaluate.steps.filter;
  }
}
