import { Component, input } from '@angular/core';

/**
 * The second column of a screen: its title, its navigation and, at the bottom, small cards (`[cards]`). Under 900px,
 * or under 1180px with `rowBelowWide`, it becomes a row above the sheet and hides the cards and the title, which stays
 * for a screen reader; the screen then gives the sheet the whole width.
 */
@Component({
  selector: 'app-side-panel',
  template: `
    <h1>{{ title() }}</h1>
    <ng-content />
    <div class="grow"></div>
    <div class="cards"><ng-content select="[cards]" /></div>
  `,
  host: {
    role: 'complementary',
    '[attr.aria-label]': 'title()',
    '[class.row-below-wide]': 'rowBelowWide()',
  },
  styles: `
    :host {
      position: sticky;
      top: var(--top);
      height: calc(100vh - var(--top));
      display: flex;
      flex-direction: column;
      padding: 4px 12px 12px;
      overflow-y: auto;
    }
    h1 {
      margin: 0;
      padding: 4px 10px 14px;
      font-size: var(--t-head);
      font-weight: 500;
    }
    .grow {
      flex: 1;
      min-height: 16px;
    }
    .cards {
      display: grid;
      gap: 8px;
    }
    @media (max-width: 899px) {
      :host {
        position: static;
        height: auto;
        padding: 0 12px 8px;
      }
      :host(.row-below-wide) {
        padding: 0 8px 8px;
      }
      h1 {
        width: 1px;
        height: 1px;
        margin: -1px 0 0;
        padding: 0;
        overflow: hidden;
        clip-path: inset(50%);
        white-space: nowrap;
      }
      .grow,
      .cards {
        display: none;
      }
    }
    @media (min-width: 900px) and (max-width: 1179px) {
      :host(.row-below-wide) {
        position: static;
        height: auto;
        padding: 0 8px 8px;
        overflow: visible;
      }
      :host(.row-below-wide) h1 {
        width: 1px;
        height: 1px;
        margin: -1px 0 0;
        padding: 0;
        overflow: hidden;
        clip-path: inset(50%);
        white-space: nowrap;
      }
      :host(.row-below-wide) .grow,
      :host(.row-below-wide) .cards {
        display: none;
      }
    }
  `,
})
export class SidePanel {
  readonly title = input.required<string>();
  /** Turns into a row above the sheet already under 1180px, not only on a phone. */
  readonly rowBelowWide = input(false);
}
