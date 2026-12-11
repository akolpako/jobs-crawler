import { Component, computed, inject, input } from '@angular/core';
import { I18n } from '../../i18n/i18n';

/**
 * Requests of a source today out of its daily limit; amber once the limit is reached. Without `phoneBar` a phone shows
 * only the numbers, for a table that has no room for the bar there.
 */
@Component({
  selector: 'app-usage',
  host: { '[class.numbers-on-phone]': '!phoneBar()' },
  template: `
    <span class="use" [class.full]="full()">
      <span class="track" aria-hidden="true"
        ><span class="fill" [style.width.%]="percent()"></span
      ></span>
      <span
        >{{ used() }} / {{ limit() }}<span class="sr-only">{{ t().shared.usage.today }}</span></span
      >
    </span>
  `,
  styles: `
    .use {
      display: inline-grid;
      grid-template-columns: 56px auto;
      align-items: center;
      gap: 8px;
      white-space: nowrap;
      font-size: var(--t-body);
      font-variant-numeric: tabular-nums;
    }
    .track {
      height: 6px;
      border-radius: var(--r-s);
      background: var(--panel-2);
      box-shadow: inset 0 0 0 1px var(--line);
    }
    .fill {
      display: block;
      height: 100%;
      border-radius: var(--r-s);
      background: var(--accent);
    }
    .full .fill {
      background: var(--minus);
    }
    .full {
      color: var(--minus);
    }
    @media (max-width: 899px) {
      :host(.numbers-on-phone) .use {
        grid-template-columns: auto;
      }
      :host(.numbers-on-phone) .track {
        display: none;
      }
    }
  `,
})
export class Usage {
  protected readonly t = inject(I18n).t;
  readonly used = input.required<number>();
  readonly limit = input.required<number>();
  readonly phoneBar = input(true);

  protected readonly full = computed(() => this.used() >= this.limit());
  protected readonly percent = computed(() =>
    this.limit() <= 0 ? 100 : Math.min(100, (100 * this.used()) / this.limit()),
  );
}
