import { Component, computed, inject, input } from '@angular/core';
import { I18n } from '../../i18n/i18n';

/**
 * How much of the shorter text of two postings the other one holds, with a mark at the threshold from which they merge
 * on their own.
 */
@Component({
  selector: 'app-similarity',
  template: `
    <div class="meter">
      <div
        class="bar"
        role="meter"
        [attr.aria-label]="t().shared.similarity.label"
        aria-valuemin="0"
        aria-valuemax="100"
        [attr.aria-valuenow]="percent()"
      >
        <span class="fill" [style.width.%]="percent()"></span>
        <span class="need" [style.left.%]="threshold() * 100"></span>
      </div>
      <div class="legend">
        <span
          >{{ t().shared.similarity.before }} <b>{{ percent() }}%</b>
          {{ t().shared.similarity.after }}</span
        >
        <span
          >{{ t().shared.similarity.merges }} <b>{{ thresholdPercent() }}%</b></span
        >
      </div>
    </div>
  `,
  styles: `
    .meter {
      margin-top: 14px;
      max-width: 420px;
    }
    .bar {
      position: relative;
      height: 8px;
      border-radius: var(--r-s);
      background: var(--panel);
      border: 1px solid var(--line);
    }
    .fill {
      position: absolute;
      inset: 0 auto 0 0;
      border-radius: var(--r-s);
      background: var(--muted);
    }
    .need {
      position: absolute;
      top: -4px;
      bottom: -4px;
      width: 2px;
      background: var(--text);
    }
    .legend {
      display: flex;
      justify-content: space-between;
      margin-top: 6px;
      color: var(--muted);
      font-size: var(--t-meta);
    }
    b {
      color: var(--text);
      font-weight: 500;
    }
  `,
})
export class Similarity {
  protected readonly t = inject(I18n).t;
  /** The containment, from 0 to 1; links made before it hold the Jaccard similarity. */
  readonly similarity = input.required<number>();
  /** From 0 to 1: `settings.dedupThreshold`. */
  readonly threshold = input.required<number>();

  protected readonly percent = computed(() => Math.round(this.similarity() * 100));
  protected readonly thresholdPercent = computed(() => Math.round(this.threshold() * 100));
}
