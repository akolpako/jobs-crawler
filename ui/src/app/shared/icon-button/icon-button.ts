import { Component, input } from '@angular/core';
import { Tip } from '../tip/tip';
import { WriteControl } from '../writes';

export type IconButtonIcon = 'edit' | 'remove';

/**
 * A button that is an icon alone: a pencil to change a line, a bin to remove it. What it does is its `label`, read
 * out and shown in its bubble; `hint` replaces the bubble when it has more to say. A click is the click of the
 * button inside, so the page listens to `(click)` on the widget.
 */
@Component({
  selector: 'app-icon-button',
  imports: [Tip, WriteControl],
  template: `
    <button
      type="button"
      [class.remove]="icon() === 'remove'"
      [attr.aria-label]="label()"
      [appTip]="hint() ?? label()"
      [tipSilent]="!hint()"
      [appWrite]="busy()"
    >
      <svg class="i" viewBox="0 0 24 24" aria-hidden="true">
        @if (icon() === 'edit') {
          <path d="M4 20h4L19 9l-4-4L4 16v4Z" />
          <path d="m13.5 6.5 4 4" />
        } @else {
          <path d="M4 7h16M10 11v6M14 11v6M6 7l1 13h10l1-13M9 7V4h6v3" />
        }
      </svg>
    </button>
  `,
  styles: `
    :host {
      display: inline-grid;
      flex: none;
    }
    button {
      display: grid;
      place-items: center;
      width: 28px;
      height: 28px;
      padding: 0;
      border: 0;
      border-radius: var(--r-m);
      background: none;
      color: var(--muted);
      cursor: pointer;
    }
    button:hover {
      background: var(--panel-2);
      color: var(--text);
    }
    button.remove:hover {
      color: var(--red);
    }
    button[aria-disabled='true'],
    button[aria-disabled='true']:hover {
      background: none;
      color: var(--faint);
      cursor: not-allowed;
    }
    .i {
      width: 16px;
      height: 16px;
    }
    /* Phone: a finger hits 40px. */
    @media (max-width: 899px) {
      button {
        width: 40px;
        height: 40px;
      }
    }
  `,
})
export class IconButton {
  readonly icon = input.required<IconButtonIcon>();
  /** What the button does, such as "Remove spelling 8005 Zürich". */
  readonly label = input.required<string>();
  /** A longer tooltip, such as what removing leads to; the label when `null`. */
  readonly hint = input<string | null>(null);
  /** A write of what the button acts on is on its way: it takes no press and keeps the focus. */
  readonly busy = input(false);
}
