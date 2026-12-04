import { Component, computed, input, inject } from '@angular/core';
import { I18n } from '../../i18n/i18n';

/** Length of the ring's circle, r = 9. */
const CIRCLE = 2 * Math.PI * 9;

/** How many vacancies of the groups are left to decide in this visit, as a ring and in words. */
@Component({
  selector: 'app-review-progress',
  template: `
    <div class="progress" [attr.title]="t().review.progress.title">
      <svg viewBox="0 0 24 24" aria-hidden="true">
        <circle class="track" cx="12" cy="12" r="9" />
        <circle
          class="bar"
          cx="12"
          cy="12"
          r="9"
          [attr.stroke-dasharray]="circle"
          [attr.stroke-dashoffset]="offset()"
        />
      </svg>
      <span
        ><b>{{ left() }}</b> {{ t().review.progress.of }} <b>{{ total() }}</b>
        {{ t().review.progress.left }}</span
      >
    </div>
  `,
  styles: `
    .progress {
      display: flex;
      align-items: center;
      gap: 10px;
      color: var(--muted);
      font-size: var(--t-meta);
    }
    b {
      color: var(--text);
      font-family: var(--font-num);
      font-weight: 500;
      font-variant-numeric: tabular-nums;
    }
    svg {
      width: 22px;
      height: 22px;
      transform: rotate(-90deg);
    }
    circle {
      fill: none;
      stroke-width: 3;
    }
    .track {
      stroke: var(--line-strong);
    }
    .bar {
      stroke: var(--accent);
      stroke-linecap: round;
    }
    @media (prefers-reduced-motion: no-preference) {
      .bar {
        transition: stroke-dashoffset 300ms var(--ease);
      }
    }
  `,
})
export class ReviewProgress {
  protected readonly t = inject(I18n).t;
  readonly left = input.required<number>();
  readonly total = input.required<number>();

  protected readonly circle = CIRCLE;
  /** The full circle is drawn when everything is decided, none while nothing is. */
  protected readonly offset = computed(() =>
    this.total() === 0 ? 0 : CIRCLE * Math.min(1, this.left() / this.total()),
  );
}
