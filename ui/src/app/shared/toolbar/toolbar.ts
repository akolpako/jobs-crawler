import { Component, inject, input, model } from '@angular/core';
import { I18n } from '../../i18n/i18n';
import { Tip } from '../tip/tip';

export interface Segment {
  readonly id: string;
  readonly label: string;
  /** `null` to show no count. */
  readonly count?: number | null;
  /** What the count holds, in the bubble of the segment; none for a count that says it all. */
  readonly hint?: string;
}

/**
 * One row above a table: a segmented filter with counts, the page's own filters (projected) and a search. Search
 * is absent when `searchLabel` is empty.
 */
@Component({
  selector: 'app-toolbar',
  imports: [Tip],
  template: `
    <div class="toolbar">
      @if (segments().length > 0) {
        <div
          class="seg"
          role="group"
          [attr.aria-label]="segmentsLabel() ?? t().shared.toolbar.segments"
        >
          @for (segment of segments(); track segment.id) {
            <button
              type="button"
              [attr.aria-pressed]="segment.id === selected()"
              [appTip]="segment.hint"
              (click)="selected.set(segment.id)"
            >
              {{ segment.label }}
              @if (segment.count !== undefined && segment.count !== null) {
                <b>{{ segment.count }}</b>
              }
            </button>
          }
        </div>
      }
      <ng-content />
      <span class="grow"></span>
      @if (searchLabel()) {
        <label class="search">
          <svg class="i" viewBox="0 0 24 24" aria-hidden="true">
            <circle cx="11" cy="11" r="7" />
            <path d="m20 20-3.5-3.5" />
          </svg>
          <input
            #searchField
            type="search"
            [placeholder]="searchLabel()"
            [attr.aria-label]="searchLabel()"
            [value]="search()"
            (input)="search.set(searchField.value)"
          />
        </label>
      }
    </div>
  `,
  styles: `
    .toolbar {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 8px;
      margin-top: 16px;
    }
    .seg {
      display: inline-flex;
      flex-wrap: wrap;
      gap: 2px;
      padding: 4px;
      border-radius: var(--r-l);
      background: var(--panel-2);
      border: 1px solid var(--line);
    }
    .seg button {
      padding: 4px 10px;
      border: 0;
      border-radius: var(--r-m);
      background: none;
      color: var(--muted);
      font: inherit;
      font-size: var(--t-body);
      cursor: pointer;
      white-space: nowrap;
    }
    .seg b {
      margin-left: 4px;
      color: var(--faint);
      font-family: var(--font-num);
      font-weight: 500;
      font-variant-numeric: tabular-nums;
    }
    .seg button:hover {
      color: var(--text);
    }
    .seg button[aria-pressed='true'] {
      background: var(--panel);
      color: var(--text);
      font-weight: 500;
      box-shadow: inset 0 0 0 1px var(--line-strong);
    }
    .grow {
      flex: 1;
    }
    .search {
      display: inline-flex;
      align-items: center;
      gap: 8px;
      min-width: 200px;
      padding: 4px 10px;
      border: 1px solid var(--field-line);
      border-radius: var(--r-m);
      background: var(--panel);
      color: var(--faint);
    }
    .search input {
      flex: 1;
      min-width: 0;
      border: 0;
      outline: 0;
      background: none;
      color: var(--text);
      font: inherit;
      font-size: var(--t-body);
    }
    .search:focus-within {
      outline: 2px solid var(--accent);
      outline-offset: -1px;
      border-color: transparent;
    }
    .search svg {
      width: 16px;
      height: 16px;
    }
    /* Phone: segments and the search are 40px tall, a finger hits them; the search takes a line of its own. */
    @media (max-width: 899px) {
      .seg button {
        min-height: 40px;
      }
      .search {
        flex: 1 1 100%;
        min-height: 40px;
      }
    }
  `,
})
export class Toolbar {
  protected readonly t = inject(I18n).t;
  readonly segments = input.required<readonly Segment[]>();
  readonly segmentsLabel = input<string>();
  /** Id of the pressed segment. */
  readonly selected = model.required<string>();
  /** Placeholder and label of the search; empty for no search. */
  readonly searchLabel = input('');
  readonly search = model('');
}
