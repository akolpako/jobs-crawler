import { Component, input, output } from '@angular/core';

/**
 * A small card at the bottom of the side panel: a title, a quiet note at the right and its content. Given `fold`,
 * the title is a disclosure button that folds the card to its title line and asks for the change through `toggled`;
 * from 900px such a card opens upwards, so its title line does not move.
 */
@Component({
  selector: 'app-side-card',
  template: `
    <section class="card" [class.folds]="fold() !== undefined" [attr.aria-label]="title()">
      <div class="top">
        @if (fold(); as state) {
          <h2>
            <button
              type="button"
              class="toggle"
              [attr.aria-expanded]="state.open"
              [attr.aria-controls]="'card-' + state.id"
              (click)="toggled.emit(!state.open)"
            >
              {{ title() }}
              <svg viewBox="0 0 16 16" aria-hidden="true"><path d="M4 6l4 4 4-4" /></svg>
            </button>
          </h2>
        } @else {
          <h2>{{ title() }}</h2>
        }
        @if (note(); as text) {
          <span class="note">{{ text }}</span>
        }
      </div>
      <div
        class="body"
        [attr.id]="fold() ? 'card-' + fold()?.id : null"
        [hidden]="fold()?.open === false"
      >
        <ng-content />
      </div>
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
      flex: 1;
      margin: 0;
      font-size: var(--t-body);
      font-weight: 500;
    }
    .toggle {
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 8px;
      width: 100%;
      padding: 0;
      border: 0;
      background: none;
      color: var(--text);
      font: inherit;
      text-align: left;
      cursor: pointer;
    }
    .toggle svg {
      flex: none;
      width: 16px;
      height: 16px;
      fill: none;
      stroke: var(--muted);
      stroke-width: 1.5;
      stroke-linecap: round;
      stroke-linejoin: round;
      transition: transform 0.2s var(--ease);
    }
    .toggle[aria-expanded='false'] svg {
      transform: rotate(-90deg);
    }
    .toggle:hover svg {
      stroke: var(--text);
    }
    @media (prefers-reduced-motion: reduce) {
      .toggle svg {
        transition: none;
      }
    }
    .note {
      color: var(--muted);
      font-size: var(--t-meta);
    }
    .body {
      margin-top: 8px;
    }
    .body[hidden] {
      display: none;
    }
    /* A card that folds opens upwards: its title line stays where it was pressed. */
    @media (min-width: 900px) {
      .folds {
        display: flex;
        flex-direction: column-reverse;
      }
      .folds .body {
        margin: 0 0 8px;
      }
    }
  `,
})
export class SideCard {
  readonly title = input.required<string>();
  /** Such as `on` or `resets at 00:00`; none when absent. */
  readonly note = input<string>();
  /** For a card the user can fold: an id unique on the page and whether it is open; none for a card always open. */
  readonly fold = input<{ readonly id: string; readonly open: boolean }>();
  /** The state the user asked for: true to open the card. */
  readonly toggled = output<boolean>();
}
