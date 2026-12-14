import { booleanAttribute, Component, computed, inject, input } from '@angular/core';
import { RuleText } from '../../api/criteria';
import type { Catalog } from '../../i18n/en';
import { I18n } from '../../i18n/i18n';
import { Tip } from '../tip/tip';

/** What names a rule: a rule of the criteria, or a hard rule by its label. */
type Named = Pick<RuleText, 'label' | 'text'> & Partial<RuleText>;

/** The name of a rule in a breakdown: its label, or else its text up to the first colon, or all of it. */
export function ruleName(rule: Named): string {
  if (rule.label) return rule.label;
  const colon = rule.text.indexOf(':');
  return (colon > 0 ? rule.text.slice(0, colon) : rule.text).trim();
}

/** A plus or minus as it was judged: its rule and the words the rater found for it in the vacancy text. */
export type JudgedRule = RuleText & {
  /** What the text shows for this rule; `null` or absent when the rater gave none. */
  readonly found?: string | null;
};

/** The text of a chip of a rule: what the vacancy text shows, or the name of its rule when the rater gave none. */
export function chipText(rule: Named, found: string | null | undefined): string {
  return found ?? ruleName(rule);
}

/** `+2`, `0`, `−1`: a weight with its sign, the minus as a typographic one. */
export function signed(n: number): string {
  return n > 0 ? `+${n}` : n < 0 ? `−${-n}` : '0';
}

/**
 * The score and its parts: `+2 Senior with ownership; +3 Java, Spring; −1 Commute = 4, 74/100`. Each plus and minus
 * with its weight in the criteria version the vacancy was rated by, named as its chip (`chipText`). A chip may hold
 * commas, so the parts are set off by semicolons.
 */
export function scoreBreakdown(
  words: Catalog['shared']['score'],
  plus: readonly JudgedRule[],
  minus: readonly JudgedRule[],
  raw: number,
  score: number,
): string {
  const parts = [...plus, ...minus].map(
    (rule) => `${signed(rule.weight)} ${chipText(rule, rule.found)}`,
  );
  const sum = raw < 0 ? `−${-raw}` : `${raw}`;
  return `${parts.length > 0 ? parts.join('; ') : words.nothing} = ${sum}, ${score}/100`;
}

/**
 * The score of a vacancy from 0 to 100 in the colour of its band; its bubble spells out the breakdown. As a `tile` it
 * is a 36px square (40px on a phone) that stands instead of the company avatar in a Review row. With `reach` the keyboard opens the
 * bubble too; a score inside a row of a list leaves the Tab order to the list.
 */
@Component({
  selector: 'app-score',
  imports: [Tip],
  template: `
    <span
      class="score"
      [class]="band()"
      [class.tile]="tile()"
      [appTip]="breakdown()"
      [tipReach]="reach() && breakdown() !== null"
      role="img"
      [attr.aria-label]="label()"
    >
      {{ score() }}
    </span>
  `,
  styles: `
    :host {
      display: inline-flex;
    }
    .score {
      min-width: 34px;
      padding: 0 8px;
      border-radius: var(--r-m);
      background: var(--panel-2);
      color: var(--muted);
      font-family: var(--font-num);
      font-size: var(--t-meta);
      font-weight: 500;
      line-height: 22px;
      text-align: center;
      font-variant-numeric: tabular-nums;
    }
    .tile {
      display: grid;
      place-items: center;
      width: 36px;
      height: 36px;
      padding: 0;
      border-radius: var(--r-m);
      font-size: var(--t-body);
      line-height: 1;
    }
    /* On a phone the tile only opens its bubble: a finger needs 40px. */
    @media (max-width: 899px) {
      .tile {
        width: 40px;
        height: 40px;
      }
    }
    .green {
      background: var(--plus-soft);
      color: var(--plus);
    }
    .yellow {
      background: var(--yellow-soft);
      color: var(--yellow);
    }
    .red {
      background: var(--red-soft);
      color: var(--red);
    }
  `,
})
export class Score {
  /** From 0 to 100. */
  readonly score = input.required<number>();
  /** The band key: `green`, `yellow` or `red`. */
  readonly band = input.required<string>();
  /** The breakdown for the bubble; no bubble without it. */
  readonly breakdown = input<string | null>(null);
  readonly tile = input(false);
  /** The keyboard reaches the score and opens its bubble. */
  readonly reach = input(false, { transform: booleanAttribute });

  private readonly t = inject(I18n).t;

  protected readonly label = computed(() => this.t().shared.score.label(this.score(), this.band()));
}
