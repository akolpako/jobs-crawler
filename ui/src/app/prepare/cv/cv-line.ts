import { Component, input } from '@angular/core';
import { StatusIcon, IconKind } from '../../shared/status-icon/status-icon';

/** A line with a status icon before its words: a finding of the CV or the state of a call of the model. */
@Component({
  selector: 'app-cv-line',
  imports: [StatusIcon],
  template: `
    <app-status-icon [kind]="kind()" [label]="label()" />
    <span class="words"><ng-content /></span>
  `,
  styles: `
    :host {
      display: flex;
      gap: 10px;
      align-items: flex-start;
      max-width: 72ch;
      color: var(--muted);
      font-size: var(--t-body);
    }
    app-status-icon {
      margin-top: 1px;
      flex: none;
    }
    .words {
      min-width: 0;
      overflow-wrap: anywhere;
    }
    :host ::ng-deep b,
    :host ::ng-deep a {
      color: var(--text);
      font-weight: 500;
    }
  `,
})
export class CvLine {
  readonly kind = input.required<IconKind>();
  /** The word of the icon, in its tooltip and for readers. */
  readonly label = input.required<string>();
}
