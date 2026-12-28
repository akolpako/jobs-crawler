import { booleanAttribute, Component, inject, input, output } from '@angular/core';
import { I18n } from '../../i18n/i18n';
import { IconKind, StatusIcon } from '../status-icon/status-icon';
import { WriteControl } from '../writes';

/**
 * A problem as one row: its status icon, one sentence what stopped and why, and one button named after the fix. By
 * default a read of a page that failed, with Retry; `fix` names another fix, `kind` and `label` another state.
 */
@Component({
  selector: 'app-load-problem',
  imports: [StatusIcon, WriteControl],
  host: { '[class.stacked]': 'stacked()' },
  template: `
    <div class="problem" [attr.role]="quiet() ? null : 'alert'">
      <app-status-icon [kind]="kind()" [label]="label()" />
      <span class="text">{{ text() }}</span>
      @if (fix() !== '') {
        <button type="button" class="btn" [appWrite]="busy()" (click)="retried.emit()">
          {{ fix() ?? t().common.retry }}
        </button>
      }
    </div>
  `,
  styles: `
    :host {
      display: block;
    }
    .problem {
      display: grid;
      grid-template-columns: 18px minmax(0, 1fr) auto;
      column-gap: 10px;
      align-items: center;
      padding: 6px 0;
      font-size: var(--t-body);
    }
    .btn {
      white-space: nowrap;
    }
    @media (max-width: 640px) {
      :host(.stacked) .btn {
        grid-column: 2;
        justify-self: start;
        margin-top: 6px;
        white-space: normal;
      }
    }
  `,
})
export class LoadProblem {
  protected readonly t = inject(I18n).t;
  /** What stopped and why, in one sentence. */
  readonly text = input.required<string>();
  /** The words of the button, named after the fix; Retry when absent; no button when empty, a fix the page lacks. */
  readonly fix = input<string | null>(null);
  readonly kind = input<IconKind>('fail');
  /** The word of the icon; the state's own when absent. */
  readonly label = input<string>();
  /** A state shown as the page opens, not the answer to what the user did: not announced. */
  readonly quiet = input(false, { transform: booleanAttribute });
  /** On a phone the button stands on its own row under the text: for a long label. */
  readonly stacked = input(false, { transform: booleanAttribute });
  /** The write the button starts is in flight: the button takes no press. */
  readonly busy = input(false);
  /** The button was pressed. */
  readonly retried = output();
}
