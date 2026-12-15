import {
  afterRenderEffect,
  Component,
  computed,
  DestroyRef,
  DOCUMENT,
  ElementRef,
  inject,
  input,
  output,
  viewChild,
} from '@angular/core';
import { I18n } from '../../i18n/i18n';
import { WriteControl } from '../writes';

/** What a draft changes: items changed, added and removed. */
export interface DraftChanges {
  readonly changed: number;
  readonly added: number;
  readonly removed: number;
}

/**
 * The one save of a draft: a bar stuck to the bottom of its scroller while the draft differs from what is saved, with
 * the count of changes, Discard and the save. Nothing shows while the draft is as saved and no save was refused. A question before the save
 * (such as whether to evaluate again) is projected under the buttons. Under 900px, where the window scrolls, a sticky
 * bar stands at the foot of the window and keeps its room there, so a field reached by Tab scrolls clear of it.
 */
@Component({
  selector: 'app-save-bar',
  imports: [WriteControl],
  template: `
    @if (total() > 0 || refused()) {
      <div #bar class="bar" role="region" [attr.aria-label]="label() ?? t().shared.saveBar.label">
        @if (total() > 0) {
          <div class="top">
            <p class="what">
              <b>{{ t().shared.saveBar.unsaved(total()) }}</b>&ngsp;<span>{{ parts() }}</span>
            </p>
            <button
              type="button"
              class="btn"
              data-edit-handoff
              [appWrite]="busy()"
              (click)="discard.emit()"
            >
              {{ t().shared.actions.discard }}
            </button>
            <button
              #saveButton
              type="button"
              class="btn primary"
              data-edit-handoff
              [appWrite]="busy()"
              [disabled]="holdSave()"
              (click)="save.emit()"
            >
              {{ saveLabel() ?? t().shared.actions.save }}
            </button>
          </div>
        }
        <ng-content />
      </div>
    }
  `,
  styles: `
    :host {
      display: block;
    }
    :host(.stuck) {
      position: sticky;
      bottom: 0;
      z-index: 2;
    }
    .bar {
      padding: 12px 28px;
      border-top: 1px solid var(--line);
      background: var(--panel);
      box-shadow: 0 -6px 16px -12px rgba(0, 0, 0, 0.25);
    }
    .top {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 8px 12px;
    }
    .what {
      flex: 1;
      min-width: 200px;
      margin: 0;
      font-size: var(--t-body);
    }
    .what b {
      font-weight: 500;
    }
    .what span {
      color: var(--muted);
    }
    @media (max-width: 899px) {
      .bar {
        padding: 10px 16px;
      }
      :host(.stuck) .bar {
        position: fixed;
        right: 0;
        bottom: 0;
        left: 0;
        z-index: 20;
      }
    }
  `,
  host: { '[class.stuck]': 'sticky()' },
})
export class SaveBar {
  protected readonly t = inject(I18n).t;
  readonly changes = input.required<DraftChanges>();
  /** Said after the counts, such as "from version 3"; nothing when empty. */
  readonly context = input('');
  readonly saveLabel = input<string>();
  /** Name of the bar for screen readers. */
  readonly label = input<string>();
  /** While a save runs: both buttons take no press and keep the focus. */
  readonly busy = input(false);
  /** The save waits for an answer to the projected question. */
  readonly holdSave = input(false);
  /** A save was refused as stale: the bar stays, with nothing changed too, so the way on stays in sight. */
  readonly refused = input(false);
  /** Sticks to the bottom of its scroller. */
  readonly sticky = input(true);

  readonly save = output<void>();
  readonly discard = output<void>();

  private readonly bar = viewChild<ElementRef<HTMLElement>>('bar');
  private readonly saveButton = viewChild<ElementRef<HTMLButtonElement>>('saveButton');
  private readonly document = inject(DOCUMENT);

  /** For when what the save opened is closed again and took the focus with it. */
  focusSave(): void {
    this.saveButton()?.nativeElement.focus();
  }

  constructor() {
    const host = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement;
    const root = this.document.documentElement;
    const room = (height: string) => {
      host.style.minHeight = height;
      root.style.scrollPaddingBottom = height;
    };
    afterRenderEffect(() => {
      this.total();
      this.holdSave();
      this.refused();
      const bar = this.bar()?.nativeElement;
      const fixed =
        bar !== undefined && this.document.defaultView?.getComputedStyle(bar).position === 'fixed';
      room(fixed ? `${bar.offsetHeight + 8}px` : '');
    });
    inject(DestroyRef).onDestroy(() => room(''));
  }

  protected readonly total = computed(() => {
    const changes = this.changes();
    return changes.changed + changes.added + changes.removed;
  });
  /** What the count is made of; nothing when it holds only changed items and no context, as the count says that. */
  protected readonly parts = computed(() => {
    const { changed, added, removed } = this.changes();
    if (added === 0 && removed === 0 && this.context() === '') return '';
    const words = this.t().shared.saveBar;
    const parts = [
      changed ? words.changed(changed) : '',
      added ? words.added(added) : '',
      removed ? words.removed(removed) : '',
      this.context(),
    ].filter(Boolean);
    return parts.join(', ');
  });
}
