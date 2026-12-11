import { afterNextRender, Component, ElementRef, inject, Injector, input } from '@angular/core';
import { I18n } from '../../i18n/i18n';
import { HelpState } from '../help/help-state';
import { ignoredKey } from '../keys';

export interface KeyHint {
  /** Keys that do the same, such as `j` and `k`. */
  readonly keys: readonly string[];
  readonly label: string;
}

/**
 * The keys of the screen in a strip at the bottom of the sheet, only from 1180px and with a mouse. It is folded into a
 * small "Keys ?" button in the bottom right corner of the sheet until the user opens it, with the button or `?`, for the
 * whole app.
 */
@Component({
  selector: 'app-key-hints',
  host: {
    '(document:keydown)': 'onKey($event)',
  },
  template: `
    @if (!help.keysShown()) {
      <button
        type="button"
        class="show"
        aria-expanded="false"
        aria-controls="key-strip"
        (click)="setShown(true, true)"
      >
        {{ t().shared.keyHints.show }} <kbd aria-hidden="true">?</kbd>
      </button>
    } @else {
      <p id="key-strip" class="keys" [attr.aria-label]="t().shared.keyHints.label">
        @for (hint of hints(); track hint.label) {
          <span>
            @for (key of hint.keys; track key) {
              <kbd>{{ key }}</kbd>
            }
            {{ hint.label }}
          </span>
        }
        <span><kbd>?</kbd> {{ t().shared.keyHints.hideKey }}</span>
        <button
          type="button"
          class="hide"
          aria-expanded="true"
          aria-controls="key-strip"
          [attr.aria-label]="t().shared.keyHints.hideLabel"
          (click)="setShown(false, true)"
        >
          {{ t().shared.keyHints.hide }}
        </button>
      </p>
    }
  `,
  styles: `
    .keys {
      position: relative;
      display: flex;
      flex-wrap: wrap;
      gap: 6px 20px;
      justify-content: center;
      margin: 0;
      padding: 10px 72px;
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
    .hide {
      position: absolute;
      top: 50%;
      right: 12px;
      transform: translateY(-50%);
      padding: 2px 8px;
      border: 0;
      border-radius: var(--r-s);
      background: none;
      color: var(--muted);
      font: 500 var(--t-meta) / 16px var(--font-ui);
      cursor: pointer;
    }
    .hide:hover {
      background: var(--panel-2);
      color: var(--text);
    }
    .show {
      position: absolute;
      right: 16px;
      bottom: 12px;
      z-index: 2;
      display: inline-flex;
      align-items: center;
      gap: 6px;
      padding: 2px 4px 2px 8px;
      border: 1px solid var(--line);
      border-radius: var(--r-m);
      background: var(--panel);
      color: var(--muted);
      font: 500 var(--t-meta) / 18px var(--font-ui);
      cursor: pointer;
    }
    .show:hover {
      border-color: var(--line-strong);
      color: var(--text);
    }
    @media (min-width: 1180px) {
      .keys {
        border-radius: 0;
      }
    }
    @media (hover: none), (max-width: 1179px) {
      .keys,
      .show {
        display: none;
      }
    }
  `,
})
export class KeyHints {
  protected readonly t = inject(I18n).t;
  protected readonly help = inject(HelpState);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly injector = inject(Injector);
  readonly hints = input.required<readonly KeyHint[]>();

  protected onKey(event: KeyboardEvent): void {
    if (event.key !== '?' || ignoredKey(event)) return;
    event.preventDefault();
    // Focus stays where it is, so the keys of the screen go on working; only a focused toggle passes it on.
    this.setShown(!this.help.keysShown(), this.host.nativeElement.contains(document.activeElement));
  }

  protected setShown(shown: boolean, moveFocus: boolean): void {
    this.help.keysShown.set(shown);
    if (!moveFocus) return;
    afterNextRender(
      () => this.host.nativeElement.querySelector<HTMLElement>(shown ? '.hide' : '.show')?.focus(),
      {
        injector: this.injector,
      },
    );
  }
}
