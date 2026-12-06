import {
  afterNextRender,
  Component,
  computed,
  DestroyRef,
  DOCUMENT,
  ElementRef,
  inject,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { JobsApi } from '../../api/jobs-api';
import { problemMessage } from '../../api/problem';
import { I18n } from '../../i18n/i18n';
import { textPieces } from './cv-view';

/**
 * The text of the CV as the parser reads it, in its order, in a modal window: what an ATS gets of the file. Characters
 * the parser could not map are marked. `Esc` and Close close it, and the focus goes back where it was.
 */
@Component({
  selector: 'app-cv-text-dialog',
  template: `
    <dialog #dialog aria-modal="true" [attr.aria-label]="w().label" (cancel)="close($event)">
      <header>
        <div>
          <h2>{{ w().title }}</h2>
          <p>{{ w().lead }}</p>
        </div>
        <button #closeButton type="button" class="btn" (click)="closed.emit()">
          {{ w().close }}
        </button>
      </header>
      @if (error(); as message) {
        <p class="state notice-error" role="alert">{{ w().failed }} {{ message }}</p>
      } @else if (text() === null) {
        <p class="state" role="status">{{ w().loading }}</p>
      } @else if (pieces().length === 0) {
        <p class="state">{{ w().empty }}</p>
      } @else {
        <pre
          tabindex="0"
        >@for (piece of pieces(); track $index) {@if (piece.lost) {<mark>{{ piece.text }}</mark>} @else {{{ piece.text }}}}</pre>
      }
    </dialog>
  `,
  styles: `
    dialog {
      width: min(760px, calc(100vw - 32px));
      max-height: calc(100vh - 48px);
      margin: auto;
      padding: 0;
      border: 1px solid var(--line-strong);
      border-radius: var(--r-l);
      background: var(--panel);
      color: var(--text);
      box-shadow: var(--float);
    }
    dialog::backdrop {
      background: rgba(27, 26, 34, 0.35);
    }
    header {
      display: flex;
      gap: 12px;
      align-items: center;
      padding: 14px 20px;
      border-bottom: 1px solid var(--line);
    }
    h2 {
      margin: 0;
      font-size: var(--t-head);
      font-weight: 500;
    }
    header p {
      margin: 0;
      color: var(--muted);
      font-size: var(--t-meta);
    }
    header .btn {
      margin-left: auto;
    }
    pre {
      margin: 0;
      padding: 16px 20px 24px;
      max-height: calc(100vh - 170px);
      overflow: auto;
      font-family: var(--font-num);
      font-size: 13px;
      line-height: 1.55;
      white-space: pre-wrap;
      overflow-wrap: anywhere;
    }
    mark {
      border-radius: 2px;
      background: var(--minus-soft);
      color: var(--minus);
    }
    .state {
      margin: 0;
      padding: 16px 20px 24px;
      color: var(--muted);
    }
  `,
})
export class CvTextDialog {
  private readonly api = inject(JobsApi);
  private readonly t = inject(I18n).t;
  protected readonly w = computed(() => this.t().cv.textWindow);
  /** Close or `Esc`. */
  readonly closed = output<void>();

  protected readonly text = signal<string | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly pieces = computed(() => textPieces(this.text() ?? ''));

  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');
  private readonly closeButton = viewChild.required<ElementRef<HTMLButtonElement>>('closeButton');

  constructor() {
    const before = inject(DOCUMENT).activeElement;
    this.api.cvText().then(
      (read) => this.text.set(read.text),
      (error: unknown) => this.error.set(problemMessage(error, this.t().problem)),
    );
    afterNextRender(() => {
      const dialog = this.dialog().nativeElement;
      // jsdom has no modal dialogs; the attribute shows it there all the same.
      if (typeof dialog.showModal === 'function') dialog.showModal();
      else dialog.setAttribute('open', '');
      this.closeButton().nativeElement.focus();
    });
    inject(DestroyRef).onDestroy(() => {
      if (before instanceof HTMLElement && before.isConnected) before.focus();
    });
  }

  protected close(event: Event): void {
    event.preventDefault();
    this.closed.emit();
  }
}
