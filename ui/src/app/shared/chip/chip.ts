import { Component, inject, input, output, signal } from '@angular/core';
import { I18n } from '../../i18n/i18n';

/**
 * `mark`: something the text leaves unclear, a mark of the criteria or the agent's own words (`?`, blue);
 * `system`: a flag of the server (dashed, grey).
 */
export type ChipKind = 'plus' | 'minus' | 'mark' | 'system';

/** The room the bubble keeps to each side of the window, in px. */
const EDGE = 8;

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
 * in a bubble on hover and focus, so a keyboard and a tap reach it too. The bubble stays inside the window.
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
        <span class="sr-only">{{ t().shared.chip[kind()] }}</span>{{ text()
        }}<span class="sr-only">. {{ label }}</span>
      </button>
    } @else if (hint(); as tip) {
      <span
        class="chip tipped"
        [class]="kind()"
        tabindex="0"
        (mouseenter)="fit(bubble)"
        (focus)="fit(bubble)"
        ><span class="sr-only">{{ t().shared.chip[kind()] }}</span
        >{{ text() }}<span class="sr-only">. {{ tip }}</span
        ><span #bubble class="tip" aria-hidden="true" [style.left.px]="shift()">{{
          tip
        }}</span></span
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
      display: none;
      width: max-content;
      max-width: min(280px, calc(100vw - 16px));
      padding: 4px 8px;
      border-radius: var(--r-m);
      background: var(--text);
      color: var(--panel);
      font-size: var(--t-meta);
      font-weight: 400;
      line-height: 1.4;
      white-space: normal;
      pointer-events: none;
    }
    .tipped:hover .tip,
    .tipped:focus .tip {
      display: block;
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
  protected readonly t = inject(I18n).t;
  readonly text = input.required<string>();
  readonly kind = input.required<ChipKind>();
  /** With an action, the button's tooltip; without one, the text of the bubble on hover and focus. */
  readonly hint = input<string>();
  /** What pressing the chip does, such as `Show in the text`; a plain chip without it. */
  readonly action = input<string | null>(null);
  readonly pressed = output();
  /** How far the bubble is moved sideways to stay inside the window, in px. */
  protected readonly shift = signal(0);

  /** A bubble near an edge of the window would reach past it and make the page scroll sideways. */
  protected fit(bubble: HTMLElement): void {
    const box = bubble.getBoundingClientRect();
    const left = box.left - this.shift();
    const right = box.right - this.shift();
    const last = document.documentElement.clientWidth - EDGE;
    if (right > last) this.shift.set(Math.max(EDGE - left, last - right));
    else this.shift.set(left < EDGE ? EDGE - left : 0);
  }
}
