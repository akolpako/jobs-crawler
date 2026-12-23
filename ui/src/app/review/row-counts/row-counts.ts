import { Component, computed, input, inject } from '@angular/core';
import { chipText, JudgedRule } from '../../shared/score/score';
import { I18n } from '../../i18n/i18n';
import { Tip } from '../../shared/tip/tip';

/** One cell of the column: its sign and count and what it lists in its bubble; an empty cell has neither. */
interface Cell {
  readonly kind: 'plus' | 'minus' | 'mark';
  readonly text: string;
  readonly title: string;
  readonly none: boolean;
}

/**
 * What a rated Review row carries, as a column of four cells of the same height from top to bottom: pluses, minuses,
 * marks of the criteria and the company red flag. A zero and a company without a red flag leave their cell empty: no
 * text, no fill, no bubble. The cell keeps its place, so position and colour together say what a filled one counts.
 * The bubbles list the rules and marks and say the fact of the red flag, on hover: a row leaves the Tab order to its
 * list. A screen reader hears one sentence, which leaves the red flag out for a row whose data does not tell it. Under 900px (touch) the four cells are too small to press one by one: the
 * whole column is one 40px press that opens one bubble with all of them.
 */
@Component({
  selector: 'app-row-counts',
  imports: [Tip],
  template: `
    @for (cell of cells(); track cell.kind) {
      <span
        class="cell"
        [class]="cell.kind"
        [class.none]="cell.none"
        [appTip]="cell.none ? null : cell.title"
        tipSilent
        aria-hidden="true"
        >{{ cell.none ? '' : cell.text }}</span
      >
    }
    <span
      class="cell flag"
      [class.none]="!redFlag()"
      [appTip]="flagTip()"
      tipSilent
      aria-hidden="true"
    >
      @if (redFlag()) {
        <svg class="i" viewBox="0 0 24 24"><path d="M5 21V4M5 4h11l-2 4 2 4H5" /></svg>
      }
    </span>
    <span class="press" [appTip]="pressTip()" tipSilent aria-hidden="true"></span>
    <span class="sr-only">{{ spoken() }}</span>
  `,
  styles: `
    :host {
      position: relative;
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
      background: none;
    }
    .cell + .cell.none,
    .cell.none + .cell {
      border-top-color: transparent;
    }
    /* A filled cell next to an empty one ends there: its corners are round, or it looks cut off. */
    .cell.none + .cell {
      border-top-left-radius: var(--r-s);
      border-top-right-radius: var(--r-s);
    }
    .cell:has(+ .cell.none) {
      border-bottom-left-radius: var(--r-s);
      border-bottom-right-radius: var(--r-s);
    }
    .press {
      display: none;
    }
    @media (max-width: 899px) {
      .press {
        position: absolute;
        inset: 0;
        display: block;
        min-width: 40px;
      }
    }
  `,
})
export class RowCounts {
  protected readonly t = inject(I18n).t;
  /** Named in the bubble as their chips: what the text shows, or the rule's name. */
  readonly plus = input.required<readonly JudgedRule[]>();
  readonly minus = input.required<readonly JudgedRule[]>();
  /** Labels of the marks of the criteria; the server's own flags are not counted. */
  readonly marks = input.required<readonly string[]>();
  /** `null` when the row does not tell it: the cell stays empty and nothing is said about a red flag. */
  readonly redFlag = input.required<boolean | null>();
  /** The fact of the company red flag, said in its bubble; the name of the flag alone without it. */
  readonly redFlagFact = input<string | null>(null);

  protected readonly flagTip = computed(() => {
    if (!this.redFlag()) return null;
    const fact = this.redFlagFact();
    const name = this.t().review.counts.redFlag;
    return fact ? `${name}: ${fact}` : name;
  });

  /** Everything the cells say, for the one press of a phone; `null` when no cell has anything to say. */
  protected readonly pressTip = computed(() => {
    const said = this.cells()
      .filter((cell) => !cell.none)
      .map((cell) => (cell.kind === 'mark' ? cell.title : `${cell.text}: ${cell.title}`));
    const flag = this.flagTip();
    if (flag) said.push(flag);
    return said.length > 0 ? said.join(' · ') : null;
  });

  protected readonly cells = computed<Cell[]>(() => {
    const w = this.t().review.counts;
    const plus = this.plus().map((rule) => chipText(rule, rule.found));
    const minus = this.minus().map((rule) => chipText(rule, rule.found));
    const marks = this.marks();
    return [
      {
        kind: 'plus',
        text: `+${plus.length}`,
        title: plus.join('; '),
        none: plus.length === 0,
      },
      {
        kind: 'minus',
        text: `−${minus.length}`,
        title: minus.join('; '),
        none: minus.length === 0,
      },
      {
        kind: 'mark',
        text: `?${marks.length}`,
        title: w.unclear(marks.join('; ')),
        none: marks.length === 0,
      },
    ];
  });

  protected readonly spoken = computed(() => {
    const w = this.t().review.counts;
    const marks = this.marks();
    const said = [
      w.pluses(this.plus().length),
      w.minuses(this.minus().length),
      w.marks(marks.length) + (marks.length > 0 ? ` (${marks.join(', ')})` : ''),
    ];
    const redFlag = this.redFlag();
    if (redFlag !== null) said.push(redFlag ? w.companyRedFlag : w.noRedFlagLower);
    return said.join(', ');
  });
}
