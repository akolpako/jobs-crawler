import { NgTemplateOutlet } from '@angular/common';
import { Component, inject, input, output } from '@angular/core';
import { Chip, ChipText } from '../chip/chip';
import { Score } from '../score/score';
import { I18n } from '../../i18n/i18n';

/** A plus, a minus, a mark or a flag of a rated vacancy as a chip. */
export interface RuleChip extends ChipText {
  /** The number of a minus, to find its quote in the text. */
  readonly n?: number;
}

/**
 * Why a rated vacancy is in its band: a title with a note, the score with its breakdown, the chips of its pluses,
 * minuses, marks and flags, the agent's summary. A minus whose quote is in the text is a button that asks to reveal it.
 */
@Component({
  selector: 'app-rating-why',
  imports: [Chip, Score, NgTemplateOutlet],
  template: `
    <ng-template #heading>
      {{ title() }}
      @if (note(); as text) {
        <small>{{ text }}</small>
      }
    </ng-template>
    @if (level() === 2) {
      <h2><ng-container [ngTemplateOutlet]="heading" /></h2>
    } @else {
      <h4><ng-container [ngTemplateOutlet]="heading" /></h4>
    }
    @if (score() !== null && band() && breakdown(); as text) {
      <p class="breakdown">
        <app-score [score]="score()!" [band]="band()!" />
        <span>{{ text }}</span>
      </p>
    }
    @if (chips().length > 0) {
      <div class="chips">
        @for (chip of chips(); track $index) {
          <app-chip
            touch
            [kind]="chip.kind"
            [text]="chip.text"
            [hint]="chip.hint"
            [action]="
              chip.n !== undefined && quoted().has(chip.n) ? t().shared.chip.showInText : null
            "
            (pressed)="reveal.emit(chip.n!)"
          />
        }
      </div>
    }
    @if (summary(); as text) {
      <p class="summary">{{ text }}</p>
    }
  `,
  styles: `
    :host {
      display: block;
    }
    h2,
    h4 {
      margin: 0 0 10px;
      font-size: var(--t-body);
      font-weight: 500;
    }
    h2 small,
    h4 small {
      margin-left: 6px;
      color: var(--faint);
      font-size: var(--t-meta);
      font-weight: 400;
    }
    .breakdown {
      display: flex;
      align-items: center;
      gap: 8px;
      margin: 0 0 10px;
      color: var(--muted);
      font-size: var(--t-body);
      font-variant-numeric: tabular-nums;
    }
    .chips {
      display: flex;
      flex-wrap: wrap;
      gap: 6px;
    }
    /* A chip only opens its bubble or shows its quote: on a phone a finger reaches it in rows 40px apart. */
    @media (max-width: 899px) {
      .chips {
        gap: 16px 6px;
        padding-block: 8px;
      }
    }
    .summary {
      margin: 10px 0 0;
      max-width: 68ch;
    }
  `,
})
export class RatingWhy {
  protected readonly t = inject(I18n).t;
  /** Such as `Green band`. */
  readonly title = input.required<string>();
  /** The level of its title: 2 where it is a section of a page, 4 inside a pane. */
  readonly level = input<2 | 4>(4);
  /** Small text after the title; `null` for none. */
  readonly note = input<string | null>(null);
  /** From 0 to 100; `null` without a score (the watch list). */
  readonly score = input<number | null>(null);
  /** The band key; `null` without a score. */
  readonly band = input<string | null>(null);
  /** Such as `+2 Role scope; −1 Commute = 1, 58/100`; `null` hides the score line. */
  readonly breakdown = input<string | null>(null);
  readonly chips = input<readonly RuleChip[]>([]);
  /** Numbers of the minuses whose quote is marked in the text. */
  readonly quoted = input<ReadonlySet<number>>(new Set());
  /** The agent's summary; `null` for none. */
  readonly summary = input<string | null>(null);
  /** The number of a minus whose quote to show. */
  readonly reveal = output<number>();
}
