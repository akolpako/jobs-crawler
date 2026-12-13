import { Component, input } from '@angular/core';
import { Tip } from '../tip/tip';

export type PillTone = 'neutral' | 'violet' | 'warn' | 'ok' | 'red';

/**
 * A status as a quiet tag, so a list of them stays calm: its word in a hairline, a tone only colours the border and the
 * text, never fills the box; a box narrower than the word cuts it with an ellipsis. With the class `wrap` its words
 * take a second line on a phone instead, so a narrow table column leaves its room to the text beside it.
 */
@Component({
  selector: 'app-pill',
  imports: [Tip],
  template: `<span class="pill" [class]="tone()" [appTip]="hint()"
    ><span class="text">{{ text() }}</span></span
  >`,
  styles: `
    :host {
      display: inline-flex;
      max-width: 100%;
    }
    .pill {
      display: inline-flex;
      box-sizing: border-box;
      max-width: 100%;
      align-items: center;
      padding: 0 6px;
      border: 1px solid var(--line-strong);
      border-radius: var(--r-s);
      color: var(--muted);
      font-size: var(--t-meta);
      font-weight: 500;
      line-height: 20px;
      white-space: nowrap;
    }
    @media (max-width: 599px) {
      :host(.wrap) .pill {
        white-space: normal;
      }
    }
    .text {
      min-width: 0;
      overflow: hidden;
      text-overflow: ellipsis;
    }
    /* A status is one look in every tone: a hairline in its colour and coloured text, never a fill. */
    .violet {
      border-color: color-mix(in oklch, var(--accent-strong) 45%, transparent);
      color: var(--accent-strong);
    }
    /* Mixed a little towards the text colour: the bare amber falls just under 4.5:1 on the light panel. */
    .warn {
      border-color: color-mix(in oklch, var(--minus) 45%, transparent);
      color: color-mix(in srgb, var(--minus) 80%, var(--text));
    }
    .ok {
      border-color: color-mix(in oklch, var(--plus) 45%, transparent);
      color: var(--plus);
    }
    .red {
      border-color: color-mix(in oklch, var(--red) 45%, transparent);
      color: var(--red);
    }
  `,
})
export class Pill {
  readonly text = input.required<string>();
  readonly tone = input<PillTone>('neutral');
  /** The text of its bubble; none when absent. */
  readonly hint = input<string>();
}
