import {
  afterNextRender,
  Component,
  DestroyRef,
  DOCUMENT,
  ElementRef,
  inject,
  input,
  output,
  viewChild,
} from '@angular/core';
import { Question } from './question';
import { I18n } from '../../i18n/i18n';
import { WriteControl } from '../writes';

/**
 * A modal question before something that cannot be taken back: the question, what will happen, Cancel and the button
 * that goes ahead. The focus starts on Cancel, `Esc` answers Cancel, and the focus goes back where it was when the
 * question goes. The page behind it does not react to keys while it is open (`ignoredKey`).
 */
@Component({
  selector: 'app-confirm',
  imports: [WriteControl],
  template: `
    <dialog
      #dialog
      role="alertdialog"
      aria-modal="true"
      aria-labelledby="confirm-title"
      [attr.aria-describedby]="question().text ? 'confirm-text' : null"
      (cancel)="cancel($event)"
      (keydown.escape)="cancel($event)"
    >
      <h2 id="confirm-title">{{ question().title }}</h2>
      @if (question().text) {
        <p id="confirm-text">{{ question().text }}</p>
      }
      @if (question().link; as link) {
        <p>
          {{ link.before
          }}<a [href]="link.path" (click)="follow($event, link.path)">{{ link.text }}</a
          >{{ link.after }}
        </p>
      }
      <div class="actions">
        <button #cancelButton type="button" class="btn" (click)="answered.emit(false)">
          {{ question().cancel ?? t().shared.actions.cancel }}
        </button>
        @if (question().confirm; as confirm) {
          <button type="button" class="btn primary" appWrite (click)="answered.emit(true)">
            {{ confirm }}
          </button>
        }
      </div>
    </dialog>
  `,
  styles: `
    dialog {
      width: min(440px, calc(100vw - 32px));
      margin: auto;
      padding: 20px 24px;
      border: 1px solid var(--line-strong);
      border-radius: var(--r-l);
      background: var(--panel);
      color: var(--text);
      box-shadow: var(--float);
    }
    dialog::backdrop {
      background: rgba(27, 26, 34, 0.35);
    }
    h2 {
      margin: 0;
      font-size: var(--t-head);
      font-weight: 500;
    }
    a {
      color: var(--accent);
    }
    p {
      margin: 8px 0 0;
      color: var(--muted);
      font-size: var(--t-body);
      line-height: 1.45;
    }
    .actions {
      display: flex;
      justify-content: flex-end;
      gap: 8px;
      margin-top: 20px;
    }
  `,
})
export class Confirm {
  protected readonly t = inject(I18n).t;
  readonly question = input.required<Question>();
  /** `true` to go ahead, `false` for Cancel or `Esc`. */
  readonly answered = output<boolean>();
  /** The path of the link the user followed; the question is answered Cancel. */
  readonly followed = output<string>();

  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');
  private readonly cancelButton = viewChild.required<ElementRef<HTMLButtonElement>>('cancelButton');

  constructor() {
    const before = inject(DOCUMENT).activeElement;
    afterNextRender(() => {
      const dialog = this.dialog().nativeElement;
      // jsdom has no modal dialogs; the attribute shows it there all the same.
      if (typeof dialog.showModal === 'function') dialog.showModal();
      else dialog.setAttribute('open', '');
      this.cancelButton().nativeElement.focus();
    });
    inject(DestroyRef).onDestroy(() => {
      if (before instanceof HTMLElement && before.isConnected) before.focus();
    });
  }

  protected follow(event: MouseEvent, path: string): void {
    if (event.button !== 0 || event.ctrlKey || event.metaKey || event.shiftKey) return;
    event.preventDefault();
    this.answered.emit(false);
    this.followed.emit(path);
  }

  protected cancel(event: Event): void {
    event.preventDefault();
    this.answered.emit(false);
  }
}
