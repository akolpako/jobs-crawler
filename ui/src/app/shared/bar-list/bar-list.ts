import { Component, computed, input } from '@angular/core';
import { Tip } from '../tip/tip';

export interface Bar {
  readonly label: string;
  readonly value: number;
  /** Drawn grey, such as a part that does not count. */
  readonly quiet?: boolean;
}

/**
 * Bars of one hue from zero on one scale, the value as text at the right. A label wider than its share of the block
 * ends with an ellipsis, the whole of it in its bubble, so the bar and the value stay inside the block.
 */
@Component({
  selector: 'app-bar-list',
  imports: [Tip],
  template: `
    <div class="bars">
      @for (bar of scaled(); track bar.label) {
        <span class="lab" [appTip]="bar.label" tipCut="">{{ bar.label }}</span>
        <span class="track" aria-hidden="true"
          ><span class="fill" [class.quiet]="bar.quiet" [style.width.%]="bar.width"></span
        ></span>
        <span class="val">{{ bar.value }}</span>
      }
    </div>
  `,
  styles: `
    .bars {
      display: grid;
      grid-template-columns: minmax(0, max-content) minmax(40%, 1fr) max-content;
      gap: 8px 12px;
      align-items: center;
      font-size: var(--t-body);
    }
    .lab {
      min-width: 0;
      overflow: hidden;
      text-overflow: ellipsis;
      white-space: nowrap;
    }
    .val {
      color: var(--muted);
      font-variant-numeric: tabular-nums;
      text-align: right;
    }
    .track {
      height: 8px;
      border-radius: var(--r-s);
      background: var(--panel-2);
    }
    .fill {
      display: block;
      height: 100%;
      min-width: 2px;
      border-radius: var(--r-s);
      background: var(--muted);
    }
    .fill.quiet {
      background: var(--line-strong);
    }
  `,
})
export class BarList {
  readonly bars = input.required<readonly Bar[]>();

  protected readonly scaled = computed(() => {
    const max = Math.max(0, ...this.bars().map((bar) => bar.value));
    return this.bars().map((bar) => ({ ...bar, width: max === 0 ? 0 : (100 * bar.value) / max }));
  });
}
