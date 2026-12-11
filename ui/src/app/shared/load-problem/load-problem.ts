import { Component, inject, input, output } from '@angular/core';
import { I18n } from '../../i18n/i18n';
import { StatusIcon } from '../status-icon/status-icon';

/** A read of a page that failed: its status icon, one sentence why and one button that reads it again. */
@Component({
  selector: 'app-load-problem',
  imports: [StatusIcon],
  template: `
    <div class="problem" role="alert">
      <app-status-icon kind="fail" />
      <span class="text">{{ text() }}</span>
      <button type="button" class="btn" (click)="retried.emit()">{{ t().common.retry }}</button>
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
  `,
})
export class LoadProblem {
  protected readonly t = inject(I18n).t;
  /** What stopped and why, in one sentence. */
  readonly text = input.required<string>();
  /** Retry was pressed. */
  readonly retried = output();
}
