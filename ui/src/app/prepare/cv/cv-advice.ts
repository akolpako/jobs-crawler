import { Component, computed, inject, input, output } from '@angular/core';
import { CvAdvice } from '../../api/cv';
import { JobsApi } from '../../api/jobs-api';
import { ProviderKind } from '../../api/model';
import { usd } from '../../api/money';
import { Schemas } from '../../api/schemas';
import { AttentionItem, AttentionList } from '../../digest/attention/attention';
import { I18n } from '../../i18n/i18n';
import { shortDay } from '../../review/review-view';
import { knownName } from '../../settings/ai/task-models';
import { LoadProblem } from '../../shared/load-problem/load-problem';
import { IconKind } from '../../shared/status-icon/status-icon';
import { Tip } from '../../shared/tip/tip';
import { WriteControl } from '../../shared/writes';
import { CvLine } from './cv-line';
import { modelName } from './cv-view';

/** A call of the model on the CV as the server reports it: the general one or the one for a vacancy. */
export type AdviceCall = Pick<
  Schemas['CvReviewBody'],
  'state' | 'reason' | 'at' | 'by' | 'model' | 'provider' | 'costUsd'
>;

/** Reasons the user fixes in Settings → AI: their row's button goes there. */
const FIXED_IN_SETTINGS: ReadonlySet<string> = new Set([
  'key_rejected',
  'billing',
  'model_unavailable',
]);

/** Reasons that pass by themselves: a warning, not a failure. */
const PASSING: ReadonlySet<string> = new Set(['interrupted', 'unavailable', 'rate_limited']);

const SETTINGS_AI = '/settings/ai';

/** A failed call the user starts again here: the sentence of the row and the word of its icon. */
interface Retry {
  readonly kind: IconKind;
  readonly label: string;
  readonly text: string;
}

/**
 * The recommendations of the model in one of the states of their call, each one phrase: what stops it (no key, the task
 * off or without a model) as a row with the button to Settings → AI, Prepare left to the agent as a row with its
 * command, a CV without text as a line, not asked yet as the button alone, running as a line, failed as a row with the
 * fix, and done as the recommendations (projected) with the day they were checked, the model and what it cost, or the
 * agent that wrote them, and Check again. Done ones stay when a blocker comes later: its row stands under them instead
 * of the button. Wherever a button sends something, a line before it says which provider gets what; the price of the
 * call is in the bubble of the button.
 */
@Component({
  selector: 'app-cv-advice',
  imports: [AttentionList, CvLine, LoadProblem, Tip, WriteControl],
  template: `
    @let w = t().cv.advice;
    @let c = call();
    @if (c.state === 'done') {
      <ng-content />
      @if (sends(); as line) {
        <p class="sends">{{ line }}.</p>
      }
      <div class="foot">
        <span
          ><span class="checked">{{ checked() }}</span
          >{{ signature() }}</span
        >
        @if (advice().blockedBy === null) {
          <button
            type="button"
            class="btn"
            [appTip]="price()"
            [appWrite]="sending()"
            (click)="start.emit()"
          >
            {{ w.again }}
          </button>
        }
      </div>
      @if (blocked(); as item) {
        <app-attention class="under" [items]="[item]" />
      }
    } @else if (blocked(); as item) {
      <app-attention [items]="[item]" />
    } @else if (advice().blockedBy === 'no_text') {
      <app-cv-line kind="idle" [label]="w.noTextLabel">{{ w.noText }}</app-cv-line>
    } @else {
      @if (sends(); as line) {
        <p class="sends">{{ line }}.</p>
      }
      @switch (c.state) {
        @case ('running') {
          <app-cv-line kind="run" [label]="w.runningTip" role="status">{{
            busy() ? w.busy(providerName()) : w.running(providerName())
          }}</app-cv-line>
        }
        @case ('failed') {
          @if (settingsFix(); as item) {
            <app-attention [items]="[item]" />
          } @else {
            @let retry = retried();
            <app-load-problem
              quiet
              [kind]="retry.kind"
              [label]="retry.label"
              [text]="retry.text"
              [fix]="w.retry"
              [busy]="sending()"
              (retried)="start.emit()"
            />
          }
        }
        @default {
          <div class="foot">
            <button
              type="button"
              class="btn primary"
              [appTip]="price()"
              [appWrite]="sending()"
              (click)="start.emit()"
            >
              {{ w.start }}
            </button>
          </div>
        }
      }
    }
    @if (error(); as message) {
      <p class="error" role="alert">{{ message }}</p>
    }
  `,
  styles: `
    :host {
      display: block;
    }
    .foot {
      display: flex;
      flex-wrap: wrap;
      gap: 8px 12px;
      align-items: center;
      margin-top: 10px;
      color: var(--faint);
      font-size: var(--t-meta);
    }
    app-attention,
    app-load-problem {
      display: block;
      max-width: 76ch;
    }
    .sends {
      max-width: 76ch;
      margin: 10px 0 0;
      color: var(--muted);
      font-size: var(--t-body);
    }
    .under {
      margin-top: 8px;
    }
    .error {
      margin: 10px 0 0;
      color: var(--red);
      font-size: var(--t-body);
    }
  `,
})
export class CvAdvicePart {
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  readonly call = input.required<AdviceCall>();
  readonly advice = input.required<CvAdvice>();
  /** What the model reads, the CV alone or a vacancy next to it: the task asked and what the line says it gets. */
  readonly target = input<'cv' | 'vacancy'>('cv');
  /** The running call was started in another tab: the start answered 409. */
  readonly busy = input(false);
  /** A start is in flight: its buttons take no press. */
  readonly sending = input(false);
  /** The refusal of the last start, the server's sentence; `null` for none. */
  readonly error = input<string | null>(null);
  readonly start = output<void>();

  private readonly api = inject(JobsApi);

  /** The names of the providers' models: asked only for stored advice whose id does not read as a name. */
  private readonly options = this.api.modelOptions(() => {
    const { state, by, model } = this.call();
    return state === 'done' && by !== 'agent' && model !== null && modelName(model) === model;
  });

  /** The provider of the call that goes, failed or wrote the advice; of the next call before there is one. */
  private readonly providerName = computed(() =>
    this.nameOf(this.call().provider ?? this.advice().provider),
  );

  /**
   * No key, the task off or without a model: the row with the button to Settings → AI; Prepare left to the agent: its
   * command.
   */
  protected readonly blocked = computed((): AttentionItem | null => {
    const w = this.t().cv.advice;
    const { blockedBy, provider } = this.advice();
    const task =
      this.t().settings.aiPlan.tasks[this.target() === 'vacancy' ? 'cv_fit' : 'cv_review'];
    switch (blockedBy) {
      case 'key_missing':
        return {
          status: 'idle',
          label: w.noKeyLabel,
          text: w.noKey(this.nameOf(provider)),
          fix: w.addKey,
          link: SETTINGS_AI,
        };
      case 'advice_off':
        return {
          status: 'idle',
          label: w.offLabel,
          text: w.off(task),
          fix: w.turnOn,
          link: SETTINGS_AI,
        };
      case 'no_model':
        return {
          status: 'idle',
          label: w.noModelLabel,
          text: w.noModel(task, this.nameOf(provider)),
          fix: w.fixes['model_unavailable'],
          link: SETTINGS_AI,
        };
      case 'by_agent':
        return { status: 'idle', label: w.agentLabel, text: w.agentAdvises };
      default:
        return null;
    }
  });

  /** The price of a call, from Settings → AI, or that the server has none. */
  protected readonly price = computed(() => {
    const estimate = this.advice().estimateUsd;
    const w = this.t().cv.advice;
    return estimate === null ? w.priceUnknown : w.price(usd(estimate));
  });

  /** Which provider gets what at a press; `null` where no button sends anything. */
  protected readonly sends = computed(() => {
    const { blockedBy, provider } = this.advice();
    const state = this.call().state;
    if (blockedBy !== null || state === 'running' || (state === 'failed' && this.settingsFix())) {
      return null;
    }
    const w = this.t().cv.advice;
    const reads = this.target() === 'vacancy' ? w.readsVacancy : w.readsCv;
    return reads(this.nameOf(provider));
  });

  /** `Checked 6 Dec`. */
  protected readonly checked = computed(() => {
    const at = this.call().at;
    return this.t().cv.advice.checked(at ? shortDay(this.i18n.formats(), at) : '');
  });

  /**
   * What follows the day: ` · Sonnet 5.5 · $0.04`, without a cost the server cannot price, or
   * ` · by the agent, /jobs prepare`.
   */
  protected readonly signature = computed(() => {
    const call = this.call();
    const parts =
      call.by === 'agent'
        ? [this.t().cv.advice.byAgent]
        : [this.model(), call.costUsd === null ? '' : usd(call.costUsd)];
    return parts
      .filter(Boolean)
      .map((part) => ` · ${part}`)
      .join('');
  });

  private readonly model = computed(() => {
    const { model, provider } = this.call();
    if (!model) return '';
    const options = this.options.hasValue() ? this.options.value() : null;
    const asked = options?.providers.find((option) => option.provider === provider);
    return (asked && knownName(asked, model)) ?? modelName(model);
  });

  private nameOf(provider: ProviderKind): string {
    return this.t().settings.ai.providers[provider];
  }

  private readonly reason = computed(() => this.call().reason ?? '');
  private readonly stopped = computed(() => {
    const w = this.t().cv.advice;
    return w.stopped[this.reason()]?.(this.providerName()) ?? w.stoppedOther;
  });

  /** A failure fixed in Settings → AI, such as a rejected key. */
  protected readonly settingsFix = computed((): AttentionItem | null => {
    const reason = this.reason();
    if (!FIXED_IN_SETTINGS.has(reason)) return null;
    const w = this.t().cv.advice;
    return {
      status: 'fail',
      label: w.failedLabel,
      text: this.stopped(),
      fix: w.fixes[reason] ?? w.settings,
      link: SETTINGS_AI,
    };
  });

  protected readonly retried = computed((): Retry => {
    const w = this.t().cv.advice;
    const reason = this.reason();
    const label =
      reason === 'interrupted'
        ? w.interruptedLabel
        : reason === 'rate_limited'
          ? w.limitedLabel
          : w.failedLabel;
    return { kind: PASSING.has(reason) ? 'warn' : 'fail', label, text: this.stopped() };
  });
}
