import { Component, inject, input } from '@angular/core';
import { I18n } from '../i18n/i18n';
import { More } from '../shared/more/more';

/** What the one sentence under the heading of a page does not say, closed behind "More". */
@Component({
  selector: 'app-step-more',
  imports: [More],
  template: `
    <app-more [label]="t().onboarding.more">
      <ul>
        @for (item of items(); track $index) {
          <li>{{ item }}</li>
        }
      </ul>
    </app-more>
  `,
  styles: `
    :host {
      display: block;
      max-width: 62ch;
    }
    app-more {
      margin-top: 8px;
    }
    ul {
      display: flex;
      flex-direction: column;
      gap: 4px;
      margin: 0;
      padding-left: 18px;
      color: var(--muted);
      font-size: var(--t-body);
      line-height: 1.5;
    }
  `,
})
export class StepMore {
  protected readonly t = inject(I18n).t;
  readonly items = input.required<readonly string[]>();
}
