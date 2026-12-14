import { booleanAttribute, Component, computed, inject, input, output } from '@angular/core';
import { I18n } from '../../i18n/i18n';
import { Tip } from '../tip/tip';
import { TipBubble } from '../tip/tip-bubble';

/**
 * `mark`: something the text leaves unclear, a mark of the criteria or the agent's own words (`?`, blue);
 * `system`: a flag of the server (dashed, grey).
 */
export type ChipKind = 'plus' | 'minus' | 'mark' | 'system';

/** What a chip shows: its kind, its text and what its bubble says. */
export interface ChipText {
  readonly kind: ChipKind;
  readonly text: string;
  /** The text of the bubble on hover, focus and tap; none when absent. */
  readonly hint?: string;
}

/**
 * A plus, a minus, a mark or a server flag of a vacancy in a few words, the whole rule in its bubble. With `action` it
 * is a button that emits `pressed`: a minus with a quote shows it in the text. Without one, a hint puts it into the Tab
 * order, so a keyboard and a tap open the bubble too.
 */
@Component({
  selector: 'app-chip',
  imports: [Tip],
  host: { '[class.touch]': 'touch()' },
  template: `@if (action(); as label) {
      <button
        type="button"
        class="chip"
        [class]="kind()"
        [appTip]="actionTip()"
        (pointerdown)="noteTouch($event)"
        (pointercancel)="forgetTouch()"
        (click)="press()"
      >
        <span class="sr-only">{{ t().shared.chip[kind()] }}</span>{{ text()
        }}<span class="sr-only">. {{ label }}</span>
      </button>
    } @else if (hint(); as tip) {
      <span class="chip tipped" [class]="kind()" [appTip]="tip" tipReach
        ><span class="sr-only">{{ t().shared.chip[kind()] }}</span
        >{{ text() }}</span
      >
    } @else {
      <span class="chip" [class]="kind()"
        ><span class="sr-only">{{ t().shared.chip[kind()] }}</span
        >{{ text() }}</span
      >
    }`,
  styles: `
    :host {
      display: inline-flex;
    }
    .chip {
      display: inline-flex;
      align-items: center;
      gap: 4px;
      padding: 0 8px 0 8px;
      border-radius: var(--r-s);
      font-size: var(--t-meta);
      font-weight: 500;
      line-height: 24px;
    }
    button.chip {
      border: 0;
      font: inherit;
      font-size: var(--t-meta);
      font-weight: 500;
      line-height: 24px;
      cursor: pointer;
    }
    button.chip.minus {
      text-decoration: underline 1px var(--red-line);
      text-underline-offset: 3px;
    }
    button.chip:hover {
      filter: brightness(0.96);
    }
    button.chip:focus-visible,
    .tipped:focus-visible {
      outline: 2px solid var(--accent);
      outline-offset: 1px;
    }
    .tipped {
      cursor: default;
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
    .plus::before {
      content: '+';
      font-weight: 500;
    }
    .minus::before {
      content: '\\2212';
      font-weight: 500;
    }
    .mark::before {
      content: '?';
      font-weight: 500;
    }
    /* A finger reaches a chip that opens a bubble or acts in 40px of height, its 24px and 8px above and below. */
    @media (max-width: 899px) {
      :host(.touch) .tipped,
      :host(.touch) button.chip {
        position: relative;
      }
      /* The global touch area of .tip-reach is 40px centred by a shift; here the area follows the chip instead. */
      :host(.touch) .tipped::after,
      :host(.touch) button.chip::after {
        content: '';
        position: absolute;
        inset: -8px 0;
        height: auto;
        transform: none;
      }
    }
    .system {
      background: transparent;
      border: 1px dashed var(--line-strong);
      color: var(--muted);
      line-height: 22px;
      padding: 0 8px;
    }
  `,
})
export class Chip {
  protected readonly t = inject(I18n).t;
  readonly text = input.required<string>();
  readonly kind = input.required<ChipKind>();
  /** The text of the bubble: the whole rule, or what a mark leaves unclear. */
  readonly hint = input<string>();
  /** What pressing the chip does, such as `Show in the text`; a plain chip without it. */
  readonly action = input<string | null>(null);
  /** On a phone the chip takes a press 40px high; its row of chips leaves the room for it. */
  readonly touch = input(false, { transform: booleanAttribute });
  readonly pressed = output();

  private readonly bubble = inject(TipBubble);
  /** A finger pressed the chip while its bubble was closed: that tap only opens the bubble. */
  private readingTap = false;

  /** The bubble of a chip that acts: the rule, then what pressing it does. */
  protected readonly actionTip = computed(() => {
    const hint = this.hint();
    const action = this.action() ?? '';
    return hint ? `${hint} · ${action}` : action;
  });

  /**
   * A finger cannot hover: the first tap of a chip whose bubble says its rule opens the bubble, and a tap while it is
   * open acts. A mouse, a pen and the keyboard act at once.
   */
  protected noteTouch(event: PointerEvent): void {
    this.readingTap =
      event.pointerType === 'touch' && !!this.hint() && this.bubble.openFor !== event.currentTarget;
  }

  /** A touch that became a scroll is no tap: the next press, such as Enter, acts. */
  protected forgetTouch(): void {
    this.readingTap = false;
  }

  protected press(): void {
    if (this.readingTap) {
      this.readingTap = false;
      return;
    }
    this.pressed.emit();
  }
}
