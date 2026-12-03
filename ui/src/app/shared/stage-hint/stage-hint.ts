import { Component, input } from '@angular/core';
import { SideCard } from '../side-card/side-card';

/**
 * The card at the bottom of a stage's side panel: who acts at this stage and how it starts. The text and links are
 * projected by the page.
 */
@Component({
  selector: 'app-stage-hint',
  imports: [SideCard],
  template: `
    <app-side-card [title]="title()" [note]="note()">
      <div class="hint"><ng-content /></div>
    </app-side-card>
  `,
  styles: `
    .hint {
      display: grid;
      gap: 6px;
      color: var(--muted);
      line-height: 1.4;
    }
    .hint ::ng-deep a {
      color: inherit;
      text-decoration: none;
      border-bottom: 1px solid var(--line-strong);
    }
    .hint ::ng-deep a:hover {
      border-bottom-color: var(--accent);
      color: var(--accent-strong);
    }
    .hint ::ng-deep b {
      color: var(--text);
      font-weight: 500;
    }
  `,
})
export class StageHint {
  readonly title = input.required<string>();
  readonly note = input<string>();
}
