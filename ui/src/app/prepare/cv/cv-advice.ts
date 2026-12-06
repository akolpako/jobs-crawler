import { Component, computed, inject, input, output } from '@angular/core';
import { RouterLink } from '@angular/router';
import { CvAdvice } from '../../api/cv';
import { usd } from '../../api/money';
import { Schemas } from '../../api/schemas';
import { I18n } from '../../i18n/i18n';
import { shortDay } from '../../review/review-view';
import { StatusKind } from '../../shared/status-icon/status-icon';
import { CvLine } from './cv-line';
import { modelName } from './cv-view';

/** A call of the model on the CV as the server reports it: the general one or the one for a vacancy. */
export type AdviceCall = Pick<
  Schemas['CvReviewBody'],
  'state' | 'reason' | 'at' | 'by' | 'model' | 'costUsd'
>;

/** Reasons the user fixes in Settings → AI: their line links there. */
const FIXED_IN_SETTINGS: ReadonlySet<string> = new Set([
  'key_rejected',
  'billing',
  'model_unavailable',
]);

/** Reasons that pass by themselves: a warning, not a failure. */
const PASSING: ReadonlySet<string> = new Set(['interrupted', 'unavailable', 'rate_limited']);

/**
 * The recommendations of the model in one of the states of their call: what stops it (no key, CV advice off, no text),
 * not asked yet, running, failed with its reason in words, or done with the recommendations (projected), the model,
 * the price and the day. A new call starts by `start`; while one runs the button is inactive.
 */
@Component({
  selector: 'app-cv-advice',
  imports: [CvLine, RouterLink],
  template: `
    @let w = t().cv.advice;
    @let c = call();
    @if (c.state === 'done') {
      <ng-content />
    }
    @switch (advice().blockedBy) {
      @case ('no_text') {
        <app-cv-line kind="idle" [label]="w.noTextLabel">{{ w.noText }}</app-cv-line>
      }
      @case ('key_missing') {
        <app-cv-line kind="idle" [label]="w.noKeyLabel"
          >{{ w.noKey }} <a routerLink="/settings/ai">{{ w.settings }}</a>{{
            w.noKeyRest
          }}</app-cv-line
        >
      }
      @case ('advice_off') {
        <app-cv-line kind="idle" [label]="w.offLabel"
          >{{ w.off }} <a routerLink="/settings/ai">{{ w.settings }}</a>{{ w.offRest }}</app-cv-line
        >
      }
      @default {
        @switch (c.state) {
          @case ('none') {
            <app-cv-line kind="idle" [label]="w.noneLabel">{{ noneText() ?? w.none }}</app-cv-line>
          }
          @case ('running') {
            <app-cv-line kind="run" [label]="w.runningLabel" role="status"
              ><b>{{ w.running }}</b
              >{{ busy() ? w.busy : '' }}{{ w.runningRest }}</app-cv-line
            >
          }
          @case ('failed') {
            @let failure = failed();
            <app-cv-line [kind]="failure.kind" [label]="failure.label"
              ><b>{{ failure.head }}</b> {{ failure.rest }}
              @if (failure.settings) {
                <a routerLink="/settings/ai">{{ w.settings }}</a>.
              }
            </app-cv-line>
          }
        }
      }
    }
    @if (footShown()) {
      <div class="foot">
        @if (c.state === 'done') {
          <span>{{ signature() }}</span>
        }
        @if (advice().blockedBy === null) {
          <button
            type="button"
            class="btn"
            [class.primary]="c.state === 'none'"
            [disabled]="c.state === 'running'"
            [title]="price()"
            (click)="start.emit()"
          >
            {{ buttonLabel() }}
          </button>
        }
      </div>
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
    .btn[disabled] {
      opacity: 0.55;
      cursor: default;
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
  /** The running call was started in another tab: the start answered 409. */
  readonly busy = input(false);
  /** The refusal of the last start, the server's sentence; `null` for none. */
  readonly error = input<string | null>(null);
  /** What "not asked" says instead of the words of the general recommendations; `null` for those. */
  readonly noneText = input<string | null>(null);
  readonly start = output<void>();

  protected readonly footShown = computed(
    () => this.call().state === 'done' || this.advice().blockedBy === null,
  );

  protected readonly buttonLabel = computed(() => {
    const w = this.t().cv.advice;
    switch (this.call().state) {
      case 'done':
        return w.again;
      case 'failed':
        return w.retry;
      default:
        return w.start;
    }
  });

  protected readonly price = computed(() => {
    const estimate = this.advice().estimateUsd;
    return estimate === null ? '' : this.t().cv.advice.price(usd(estimate));
  });

  /** `Sonnet 5.5 · $0.04 · 6 Dec` or `by the agent · 6 Dec`. */
  protected readonly signature = computed(() => {
    const w = this.t().cv.advice;
    const call = this.call();
    const day = call.at ? shortDay(this.i18n.formats(), call.at) : '';
    if (call.by === 'agent') return w.byAgent(day);
    return w.byModel(call.model ? modelName(call.model) : '', usd(call.costUsd), day);
  });

  protected readonly failed = computed(() => {
    const w = this.t().cv.advice;
    const reason = this.call().reason ?? '';
    const words = w.reasons[reason] ?? w.failedOther;
    const kind: StatusKind = PASSING.has(reason) ? 'warn' : 'fail';
    const label =
      reason === 'interrupted'
        ? w.interruptedLabel
        : reason === 'rate_limited'
          ? w.limitedLabel
          : w.failedLabel;
    return {
      kind,
      label,
      head: words.head,
      rest: words.rest,
      settings: FIXED_IN_SETTINGS.has(reason),
    };
  });
}
