import { Component, input } from '@angular/core';

/** A small card at the bottom of the side panel: a title, a quiet note at the right and its content. */
@Component({
  selector: 'app-side-card',
  template: `
    <section class="card" [attr.aria-label]="title()">
      <div class="top">
        <h2>{{ title() }}</h2>
        @if (note(); as text) {
          <span class="note">{{ text }}</span>
        }
      </div>
      <div class="body"><ng-content /></div>
    </section>
  `,
  styles: `
    .card {
      padding: 12px;
      border: 1px solid var(--line);
      border-radius: var(--r-l);
      background: var(--panel);
      font-size: var(--t-body);
    }
    .top {
      display: flex;
      align-items: baseline;
      justify-content: space-between;
      gap: 8px;
    }
    h2 {
      margin: 0;
      font-size: var(--t-body);
      font-weight: 500;
    }
    .note {
      color: var(--muted);
      font-size: var(--t-meta);
    }
    .body {
      margin-top: 8px;
    }
  `,
})
export class SideCard {
  readonly title = input.required<string>();
  /** Such as `on` or `resets at 00:00`; none when absent. */
  readonly note = input<string>();
}
