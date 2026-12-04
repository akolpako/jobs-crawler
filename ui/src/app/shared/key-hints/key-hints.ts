import { Component, inject, input } from '@angular/core';
import { I18n } from '../../i18n/i18n';

export interface KeyHint {
  /** Keys that do the same, such as `j` and `k`. */
  readonly keys: readonly string[];
  readonly label: string;
}

/**
 * The keys of the screen in a strip at the bottom of the sheet; hidden on touch devices and on screens narrower than
 * `from`.
 */
@Component({
  selector: 'app-key-hints',
  host: { '[class.from-wide]': 'from() === 1180' },
  template: `
    <p class="keys" [attr.aria-label]="t().shared.keyHints">
      @for (hint of hints(); track hint.label) {
        <span>
          @for (key of hint.keys; track key) {
            <kbd>{{ key }}</kbd>
          }
          {{ hint.label }}
        </span>
      }
    </p>
  `,
  styles: `
    .keys {
      display: flex;
      flex-wrap: wrap;
      gap: 6px 20px;
      justify-content: center;
      margin: 0;
      padding: 10px 16px;
      border-top: 1px solid var(--line);
      border-radius: 0 0 var(--r-l) var(--r-l);
      background: var(--panel);
      color: var(--muted);
      font-size: var(--t-meta);
    }
    span {
      display: inline-flex;
      align-items: center;
      gap: 4px;
    }
    @media (min-width: 1180px) {
      .keys {
        border-radius: 0;
      }
    }
    @media (hover: none), (max-width: 899px) {
      .keys {
        display: none;
      }
    }
    @media (max-width: 1179px) {
      :host(.from-wide) .keys {
        display: none;
      }
    }
  `,
})
export class KeyHints {
  protected readonly t = inject(I18n).t;
  readonly hints = input.required<readonly KeyHint[]>();
  /** The narrowest screen, in pixels, that shows the strip. */
  readonly from = input<900 | 1180>(900);
}
