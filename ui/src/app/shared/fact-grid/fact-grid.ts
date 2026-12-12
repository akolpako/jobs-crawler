import { NgTemplateOutlet } from '@angular/common';
import { Component, input, TemplateRef } from '@angular/core';

export interface Fact {
  readonly label: string;
  readonly value: string;
  /** Makes the value a link. */
  readonly href?: string;
  /** Draws the value instead of `value`, which stays its text for a reader of the facts. */
  readonly template?: TemplateRef<unknown>;
}

/**
 * Facts in cells that wrap, 104px at least: five stand in one row of the Review pane at 1440. `inline` writes them as
 * one line of label and value that wraps, for a short version with no room for cells.
 */
@Component({
  selector: 'app-fact-grid',
  imports: [NgTemplateOutlet],
  template: `
    <dl class="grid-facts" [class.inline]="inline()">
      @for (fact of facts(); track $index) {
        <div>
          <dt>{{ fact.label }}</dt>
          <dd>
            @if (fact.template) {
              <ng-container [ngTemplateOutlet]="fact.template" />
            } @else if (fact.href) {
              <a [href]="fact.href" target="_blank" rel="noopener noreferrer">{{ fact.value }}</a>
            } @else {
              {{ fact.value }}
            }
          </dd>
        </div>
      }
    </dl>
  `,
  styles: `
    .grid-facts {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(104px, 1fr));
      gap: 0 16px;
      margin: 0;
      border-block: 1px solid var(--line);
    }
    div {
      padding: 10px 0;
    }
    dt {
      color: var(--faint);
      font-size: var(--t-meta);
    }
    dd {
      margin: 0;
      font-weight: 500;
    }
    .inline {
      display: flex;
      flex-wrap: wrap;
      gap: 4px 16px;
      border-block: 0;
    }
    .inline div {
      display: flex;
      align-items: baseline;
      gap: 6px;
      padding: 0;
    }
    .inline dt {
      color: var(--muted);
      font-size: var(--t-body);
    }
    .inline dd {
      font-weight: 400;
    }
    a {
      color: inherit;
      text-decoration: none;
      border-bottom: 1px solid var(--line-strong);
    }
    a:hover {
      border-bottom-color: var(--accent);
      color: var(--accent-strong);
    }
  `,
})
export class FactGrid {
  readonly facts = input.required<readonly Fact[]>();
  readonly inline = input(false);
}
