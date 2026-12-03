import { Component, input } from '@angular/core';

export interface Metric {
  readonly label: string;
  readonly value: string | number;
  /** A line under the number, such as `251 open in total`. */
  readonly context?: string;
}

/** A row of numbers: label above, number in text colour, context below. */
@Component({
  selector: 'app-metrics',
  template: `
    <dl class="metrics">
      @for (metric of metrics(); track metric.label) {
        <div>
          <dt>{{ metric.label }}</dt>
          <dd>
            {{ metric.value }}
            @if (metric.context) {
              <small>{{ metric.context }}</small>
            }
          </dd>
        </div>
      }
    </dl>
  `,
  styles: `
    .metrics {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
      margin: 0;
      border-block: 1px solid var(--line);
    }
    div {
      padding: 12px 16px;
      box-shadow: -1px 0 0 var(--line);
    }
    div:first-child {
      padding-left: 0;
      box-shadow: none;
    }
    dt {
      color: var(--muted);
      font-size: var(--t-meta);
    }
    dd {
      margin: 0;
      font-family: var(--font-num);
      font-size: var(--t-title);
      font-weight: 500;
      line-height: 1.3;
      font-variant-numeric: tabular-nums;
    }
    small {
      display: block;
      color: var(--faint);
      font-family: var(--font-ui);
      font-size: var(--t-meta);
      font-weight: 400;
    }
  `,
})
export class Metrics {
  readonly metrics = input.required<readonly Metric[]>();
}
