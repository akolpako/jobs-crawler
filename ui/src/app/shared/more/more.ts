import { Component, input, output } from '@angular/core';

/** The rest of a long text behind one quiet disclosure line, closed until the user opens it. */
@Component({
  selector: 'app-more',
  template: `
    <details #details (toggle)="toggled.emit(details.open)">
      <summary>
        {{ label() }}
        <svg viewBox="0 0 16 16" aria-hidden="true"><path d="M4 6l4 4 4-4" /></svg>
      </summary>
      <div class="rest"><ng-content /></div>
    </details>
  `,
  styles: `
    :host {
      display: block;
      margin-top: 10px;
    }
    summary {
      display: inline-flex;
      align-items: center;
      gap: 6px;
      min-height: 24px;
      color: var(--muted);
      font-size: var(--t-meta);
      list-style: none;
      cursor: pointer;
    }
    summary::-webkit-details-marker {
      display: none;
    }
    summary:hover {
      color: var(--text);
    }
    svg {
      width: 16px;
      height: 16px;
      fill: none;
      stroke: currentColor;
      stroke-width: 1.5;
      stroke-linecap: round;
      stroke-linejoin: round;
      transform: rotate(-90deg);
      transition: transform 0.2s var(--ease);
    }
    details[open] svg {
      transform: none;
    }
    details[open] summary {
      margin-bottom: 6px;
    }
    @media (max-width: 899px) {
      summary {
        min-height: 40px;
      }
    }
    @media (prefers-reduced-motion: reduce) {
      svg {
        transition: none;
      }
    }
  `,
})
export class More {
  /** The words of the disclosure line, such as `More on the company`. */
  readonly label = input.required<string>();
  /** The user opened (`true`) or closed the rest: what is read only on demand loads here. */
  readonly toggled = output<boolean>();
}
