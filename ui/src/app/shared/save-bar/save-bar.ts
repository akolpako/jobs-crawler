import { Component, computed, input, output } from '@angular/core';

/** What a draft changes: items changed, added and removed. */
export interface DraftChanges {
  readonly changed: number;
  readonly added: number;
  readonly removed: number;
}

/**
 * The one save of a draft: a bar stuck to the bottom of its scroller while the draft differs from what is saved, with
 * the count of changes, Discard and the save. Nothing shows while the draft is as saved. A question before the save
 * (such as whether to evaluate again) is projected under the buttons.
 */
@Component({
  selector: 'app-save-bar',
  template: `
    @if (total() > 0) {
      <div class="bar" role="region" [attr.aria-label]="label()">
        <div class="top">
          <p class="what">
            <b>{{ total() }} unsaved {{ total() === 1 ? 'change' : 'changes' }}</b
            >&ngsp;<span>{{ parts() }}</span>
          </p>
          <button
            type="button"
            class="btn"
            data-edit-handoff
            [disabled]="busy()"
            (click)="discard.emit()"
          >
            Discard
          </button>
          <button
            type="button"
            class="btn primary"
            data-edit-handoff
            [disabled]="busy() || holdSave()"
            (click)="save.emit()"
          >
            {{ saveLabel() }}
          </button>
        </div>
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
        padding: 12px 16px;
      }
    }
  `,
  host: { '[class.stuck]': 'sticky()' },
})
export class SaveBar {
  readonly changes = input.required<DraftChanges>();
  /** Said after the counts, such as "from version 3"; nothing when empty. */
  readonly context = input('');
  readonly saveLabel = input('Save');
  /** Name of the bar for screen readers. */
  readonly label = input('Unsaved changes');
  /** While a save runs: both buttons wait. */
  readonly busy = input(false);
  /** The save waits for an answer to the projected question. */
  readonly holdSave = input(false);
  /** Sticks to the bottom of its scroller. */
  readonly sticky = input(true);

  readonly save = output<void>();
  readonly discard = output<void>();

  protected readonly total = computed(() => {
    const changes = this.changes();
    return changes.changed + changes.added + changes.removed;
  });
  protected readonly parts = computed(() => {
    const { changed, added, removed } = this.changes();
    const parts = [
      changed ? `${changed} changed` : '',
      added ? `${added} new` : '',
      removed ? `${removed} removed` : '',
      this.context(),
    ].filter(Boolean);
    return parts.join(', ');
  });
}
