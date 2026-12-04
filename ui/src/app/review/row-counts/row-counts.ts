import { Component, computed, input, inject } from '@angular/core';
import { RuleText } from '../../api/criteria';
import { ruleName } from '../../shared/score/score';
import { I18n } from '../../i18n/i18n';

/** One cell of the column: its sign and count, what it lists in the tooltip, and whether it is empty. */
interface Cell {
  readonly kind: 'plus' | 'minus' | 'mark';
  readonly text: string;
  readonly title: string;
  readonly none: boolean;
}

/**
 * What a rated Review row carries, as a column of four cells of the same height from top to bottom: pluses, minuses,
 * marks of the criteria and the company red flag. A zero and a company without a red flag are grey, so colour alone
 * says that a cell has something. The tooltips list the rules and marks; a screen reader hears one sentence.
 */
@Component({
  selector: 'app-row-counts',
  template: `
    @for (cell of cells(); track cell.kind) {
      <span
        class="cell"
        [class]="cell.kind"
        [class.none]="cell.none"
        [title]="cell.title"
        aria-hidden="true"
        >{{ cell.text }}</span
      >
    }
    <span
      class="cell flag"
      [class.none]="!redFlag()"
      [title]="redFlag() ? t().review.counts.redFlag : t().review.counts.noRedFlag"
      aria-hidden="true"
    >
      <svg class="i" viewBox="0 0 24 24"><path d="M5 21V4M5 4h11l-2 4 2 4H5" /></svg>
    </span>
    <span class="sr-only">{{ spoken() }}</span>
  `,
  styles: `
    :host {
      display: flex;
      flex-direction: column;
      width: 40px;
      overflow: hidden;
      border-radius: var(--r-s);
      font-family: var(--font-num);
      font-size: var(--t-meta);
      font-weight: 500;
      line-height: 1;
      font-variant-numeric: tabular-nums;
    }
    .cell {
      display: grid;
      flex: 1;
      place-items: center;
      min-height: 0;
    }
    .cell + .cell {
      border-top: 1px solid var(--panel);
    }
    .plus {
      background: var(--plus-soft);
      color: var(--plus);
    }
    .minus {
      background: var(--minus-soft);
      color: var(--minus);
    }
    .mark {
      background: var(--mark-soft);
      color: var(--mark);
    }
    .flag {
      background: var(--red-soft);
      color: var(--red);
    }
    .flag svg {
      width: 12px;
      height: 12px;
    }
    .cell.none {
      background: var(--panel-2);
      color: var(--muted);
    }
  `,
})
export class RowCounts {
  protected readonly t = inject(I18n).t;
  readonly plus = input.required<readonly RuleText[]>();
  readonly minus = input.required<readonly RuleText[]>();
  /** Labels of the marks of the criteria; the server's own flags are not counted. */
  readonly marks = input.required<readonly string[]>();
  readonly redFlag = input.required<boolean>();

  protected readonly cells = computed<Cell[]>(() => {
    const w = this.t().review.counts;
    const plus = this.plus().map(ruleName);
    const minus = this.minus().map(ruleName);
    const marks = this.marks();
    return [
      {
        kind: 'plus',
        text: `+${plus.length}`,
        title: plus.join(', ') || w.noPluses,
        none: plus.length === 0,
      },
      {
        kind: 'minus',
        text: `−${minus.length}`,
        title: minus.join(', ') || w.noMinuses,
        none: minus.length === 0,
      },
      {
        kind: 'mark',
        text: `?${marks.length}`,
        title: marks.length > 0 ? w.unclear(marks.join(', ')) : w.nothingUnclear,
        none: marks.length === 0,
      },
    ];
  });

  protected readonly spoken = computed(() => {
    const w = this.t().review.counts;
    const marks = this.marks();
    return [
      w.pluses(this.plus().length),
      w.minuses(this.minus().length),
      w.marks(marks.length) + (marks.length > 0 ? ` (${marks.join(', ')})` : ''),
      this.redFlag() ? w.companyRedFlag : w.noRedFlagLower,
    ].join(', ');
  });
}
