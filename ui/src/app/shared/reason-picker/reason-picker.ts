import { Component, computed, inject, input, output } from '@angular/core';
import { RejectReason } from '../../api/review';
import { reasonLabel } from '../mark-words';
import { I18n } from '../../i18n/i18n';
import { heldKey, WriteControl } from '../writes';

/**
 * The reasons to turn a vacancy down, from the criteria in the order the server gives (most used first, `Other`
 * last). Shown in place of the action buttons while open: `1`–`9` choose the first nine, the rest take a click; `Esc`
 * cancels. Keys are ignored inside inputs and with modifiers.
 */
@Component({
  selector: 'app-reason-picker',
  imports: [WriteControl],
  template: `
    <div class="reasons" role="group" aria-labelledby="reasons-title">
      <p id="reasons-title">
        {{ t().shared.reasonPicker.title }} <span>{{ t().shared.reasonPicker.hint }}</span>
      </p>
      <ul>
        @for (reason of numbered(); track reason.key) {
          <li>
            <button type="button" class="btn" [appWrite]="busy()" (click)="chosen.emit(reason.key)">
              @if (reason.number) {
                <kbd aria-hidden="true">{{ reason.number }}</kbd>
              }
              {{ label(reason) }}
            </button>
          </li>
        }
        <li>
          <button type="button" class="btn" (click)="cancelled.emit()">
            <kbd aria-hidden="true">Esc</kbd> {{ t().shared.actions.cancel }}
          </button>
        </li>
      </ul>
    </div>
  `,
  host: { '(document:keydown)': 'onKey($event)' },
  styles: `
    .reasons {
      margin-top: 14px;
      padding: 12px;
      border: 1px solid var(--line);
      border-radius: var(--r-m);
      background: var(--panel-2);
    }
    p {
      margin: 0 0 8px;
      font-size: var(--t-body);
      font-weight: 500;
    }
    p span {
      color: var(--muted);
      font-weight: 400;
    }
    ul {
      display: flex;
      flex-wrap: wrap;
      gap: 6px;
      margin: 0;
      padding: 0;
      list-style: none;
    }
  `,
})
export class ReasonPicker {
  protected readonly t = inject(I18n).t;
  readonly reasons = input.required<readonly RejectReason[]>();
  /** The rejection of the vacancy is being sent: the reasons take no press. */
  readonly busy = input(false);
  /** The key of the chosen reason. */
  readonly chosen = output<string>();
  readonly cancelled = output();

  /** The first nine get a key. */
  protected readonly numbered = computed(() =>
    this.reasons().map((reason, i) => ({ ...reason, number: i < 9 ? i + 1 : null })),
  );

  protected label(reason: RejectReason): string {
    return reasonLabel(this.t().shared.marks, reason);
  }

  protected onKey(event: KeyboardEvent): void {
    if (event.altKey || event.ctrlKey || event.metaKey || isTyping(event.target) || heldKey(event))
      return;
    if (event.key === 'Escape') {
      event.preventDefault();
      this.cancelled.emit();
      return;
    }
    const n = Number(event.key);
    const reason = Number.isInteger(n) && n >= 1 ? this.reasons()[n - 1] : undefined;
    if (reason && n <= 9) {
      event.preventDefault();
      this.chosen.emit(reason.key);
    }
  }
}

function isTyping(target: EventTarget | null): boolean {
  return (
    target instanceof HTMLElement &&
    (target.isContentEditable || ['INPUT', 'TEXTAREA', 'SELECT'].includes(target.tagName))
  );
}
