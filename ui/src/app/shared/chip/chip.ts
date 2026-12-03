import { Component, input, output } from '@angular/core';

/**
 * `mark`: something the text leaves unclear, a mark of the criteria or the agent's own words (`?`, blue);
 * `system`: a flag of the server (dashed, grey).
 */
export type ChipKind = 'plus' | 'minus' | 'mark' | 'system';

/** What a chip shows: its kind, its text and what it says on hover and focus. */
export interface ChipText {
  readonly kind: ChipKind;
  readonly text: string;
  /** Shown in a bubble on hover and focus; none when absent. */
  readonly hint?: string;
}

/**
 * A plus, a minus, a mark or a server flag of a vacancy, as the text of its rule. With `action` it is a button that
 * emits `pressed`: a minus with a quote shows it in the text. Without one, a hint makes it focusable and shows the hint
 * in a bubble on hover and focus, so a keyboard and a tap reach it too.
 */
@Component({
  selector: 'app-chip',
  template: `@if (action(); as label) {
      <button
        type="button"
        class="chip"
        [class]="kind()"
        [attr.title]="hint() ?? label"
        (click)="pressed.emit()"
      >
        <span class="sr-only">{{ prefix[kind()] }}</span>{{ text()
        }}<span class="sr-only">. {{ label }}</span>
      </button>
    } @else if (hint(); as tip) {
      <span class="chip tipped" [class]="kind()" tabindex="0"
        ><span class="sr-only">{{ prefix[kind()] }}</span
        >{{ text() }}<span class="sr-only">. {{ tip }}</span
        ><span class="tip" aria-hidden="true">{{ tip }}</span></span
      >
    } @else {
      <span class="chip" [class]="kind()"
        ><span class="sr-only">{{ prefix[kind()] }}</span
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
      position: relative;
      cursor: help;
    }
    .tip {
      position: absolute;
      left: 0;
      bottom: calc(100% + 6px);
      z-index: 2;
      width: max-content;
      max-width: 280px;
      padding: 4px 8px;
      border-radius: var(--r-m);
      background: var(--text);
      color: var(--panel);
      font-size: var(--t-meta);
      font-weight: 400;
      line-height: 1.4;
      white-space: normal;
      pointer-events: none;
      opacity: 0;
      visibility: hidden;
    }
    .tipped:hover .tip,
    .tipped:focus .tip {
      opacity: 1;
      visibility: visible;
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
  readonly text = input.required<string>();
  readonly kind = input.required<ChipKind>();
  /** With an action, the button's tooltip; without one, the text of the bubble on hover and focus. */
  readonly hint = input<string>();
  /** What pressing the chip does, such as `Show in the text`; a plain chip without it. */
  readonly action = input<string | null>(null);
  readonly pressed = output();

  protected readonly prefix: Record<ChipKind, string> = {
    plus: 'Plus: ',
    minus: 'Minus: ',
    mark: 'Unclear: ',
    system: 'Note: ',
  };
}
