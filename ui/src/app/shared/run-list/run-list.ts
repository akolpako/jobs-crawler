import { afterRenderEffect, Component, ElementRef, inject, input, output } from '@angular/core';
import { Pill, PillTone } from '../pill/pill';
import { StatusIcon, StatusKind } from '../status-icon/status-icon';

/** One run in the list. */
export interface RunRow {
  readonly id: string;
  readonly status: StatusKind;
  /** What the status icon says. */
  readonly statusText: string;
  /** Such as `06:00, schedule`. */
  readonly title: string;
  /** Such as `11 new, LinkedIn blocked`. */
  readonly summary: string;
  /** Such as `4 min`; `running` while a run is. */
  readonly took: string;
  /** A violet tag inside the title, such as `Built-in`, and the provider after it; absent for none. */
  readonly badge?: { readonly text: string; readonly hint: string; readonly after: string };
  /** Tags before the duration, such as `limit`. */
  readonly marks?: readonly { readonly text: string; readonly tone: PillTone }[];
}

export interface RunDay {
  /** `Today`, `Yesterday` or such as `Friday 13 November`. */
  readonly day: string;
  readonly rows: readonly RunRow[];
}

/**
 * Runs grouped by day: starts of the collector, records of the evaluation steps. One is current and kept in view;
 * a click selects.
 */
@Component({
  selector: 'app-run-list',
  imports: [StatusIcon, Pill],
  template: `
    @for (day of days(); track day.day) {
      <h3 class="daylabel">{{ day.day }}</h3>
      <ol class="rows">
        @for (row of day.rows; track row.id) {
          <li class="row" [class.is-current]="row.id === current()">
            <button
              type="button"
              class="runrow"
              [attr.aria-pressed]="row.id === current()"
              (click)="picked.emit(row.id)"
            >
              <app-status-icon [kind]="row.status" [label]="row.statusText" />
              <span class="text">
                @if (row.badge; as badge) {
                  <b class="badged"
                    >{{ row.title }}&ngsp;<app-pill
                      [text]="badge.text"
                      tone="violet"
                      [hint]="badge.hint"
                    />&ngsp;{{ badge.after }}</b
                  >
                } @else {
                  <b>{{ row.title }}</b>
                }
                <span class="sub">{{ row.summary }}</span>
              </span>
              <span class="end">
                @for (mark of row.marks ?? []; track mark.text) {
                  <app-pill [text]="mark.text" [tone]="mark.tone" />
                }
                <span class="took">{{ row.took }}</span>
              </span>
            </button>
          </li>
        }
      </ol>
    }
  `,
  styles: `
    .daylabel {
      margin: 0;
      padding: 14px 4px 6px;
      color: var(--faint);
      font-size: var(--t-meta);
      font-weight: 500;
    }
    .daylabel:first-child {
      padding-top: 0;
    }
    .rows {
      margin: 0;
      padding: 0;
      list-style: none;
      margin-inline: -16px;
      border-top: 1px solid var(--line-strong);
      border-bottom: 1px solid var(--line);
      overflow: hidden;
    }
    .row {
      border-top: 1px solid var(--line);
    }
    .row:first-child {
      border-top: 0;
    }
    .row.is-current {
      background: var(--accent-soft);
    }
    .runrow {
      display: grid;
      grid-template-columns: 18px minmax(0, 1fr) auto;
      column-gap: 12px;
      align-items: center;
      width: 100%;
      padding: 12px 14px;
      border: 0;
      background: none;
      color: inherit;
      font: inherit;
      text-align: left;
      cursor: pointer;
    }
    .row:not(.is-current) .runrow:hover {
      background: var(--panel-2);
    }
    .text {
      min-width: 0;
    }
    b {
      display: block;
      font-weight: 500;
    }
    .badged {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 6px;
    }
    .sub {
      display: block;
      overflow: hidden;
      color: var(--muted);
      font-size: var(--t-meta);
      white-space: nowrap;
      text-overflow: ellipsis;
    }
    .end {
      display: flex;
      align-items: center;
      gap: 6px;
    }
    .took {
      color: var(--faint);
      font-size: var(--t-meta);
      font-variant-numeric: tabular-nums;
    }
  `,
})
export class RunList {
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  readonly days = input.required<readonly RunDay[]>();
  /** Id of the current run; `null` for none. */
  readonly current = input<string | null>(null);
  readonly picked = output<string>();

  constructor() {
    afterRenderEffect(() => {
      this.current();
      this.host.nativeElement.querySelector('.is-current')?.scrollIntoView?.({ block: 'nearest' });
    });
  }
}
