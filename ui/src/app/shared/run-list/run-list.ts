import { NgTemplateOutlet } from '@angular/common';
import {
  afterRenderEffect,
  booleanAttribute,
  Component,
  ElementRef,
  inject,
  input,
  output,
  TemplateRef,
} from '@angular/core';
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
  /** The summary is a sentence to read in full: it takes more lines where one is too narrow. */
  readonly wraps?: boolean;
  /** Such as `4 min`; `running` while a run is. */
  readonly took: string;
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
 * a click selects; with `oneStop` the list is one Tab stop.
 */
@Component({
  selector: 'app-run-list',
  imports: [StatusIcon, Pill, NgTemplateOutlet],
  template: `
    @if (oneStop()) {
      @for (day of days(); track day.day; let d = $index) {
        <h3 class="daylabel" [id]="'run-day-' + d">{{ day.day }}</h3>
        <ol class="rows" [attr.aria-labelledby]="'run-day-' + d">
          @for (row of day.rows; track row.id) {
            <li
              class="row"
              [class.is-current]="row.id === current()"
              [attr.data-id]="row.id"
              [attr.tabindex]="row.id === current() ? 0 : -1"
              [attr.aria-current]="row.id === current() ? 'true' : null"
              (keydown)="onKey($event, row.id)"
            >
              <!-- eslint-disable-next-line @angular-eslint/template/click-events-have-key-events, @angular-eslint/template/interactive-supports-focus -- a mouse shortcut: the row itself takes the keys -->
              <div class="runrow" (click)="picked.emit(row.id)">
                <app-status-icon [kind]="row.status" [label]="row.statusText" />
                <span class="text">
                  <b>{{ row.title }}</b>
                  <span class="sub" [class.wraps]="row.wraps">{{ row.summary }}</span>
                </span>
                <span class="end">
                  @for (mark of row.marks ?? []; track mark.text) {
                    <app-pill [text]="mark.text" [tone]="mark.tone" />
                  }
                  <span class="took">{{ row.took }}</span>
                </span>
              </div>
              @if (row.id === current() && expansion(); as template) {
                <div class="details"><ng-container *ngTemplateOutlet="template" /></div>
              }
            </li>
          }
        </ol>
      }
    } @else {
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
                  <b>{{ row.title }}</b>
                  <span class="sub" [class.wraps]="row.wraps">{{ row.summary }}</span>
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
    .row {
      outline: none;
    }
    .row:focus-visible {
      box-shadow: inset 0 0 0 2px var(--accent);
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
    .one-stop .runrow {
      padding-inline: 20px;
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
    .sub {
      display: block;
      overflow: hidden;
      color: var(--muted);
      font-size: var(--t-meta);
      white-space: nowrap;
      text-overflow: ellipsis;
    }
    .sub.wraps {
      white-space: normal;
      overflow-wrap: anywhere;
    }
    .end {
      display: flex;
      align-items: center;
      gap: 6px;
    }
    .details {
      padding: 0 20px 16px;
      cursor: auto;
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
  /** The list is one Tab stop, the current row, and the arrows, Home and End move from it across the days. */
  readonly oneStop = input(false, { transform: booleanAttribute });
  /** With `oneStop`, what the current row shows under itself, such as the pane on a phone; none for nothing. */
  readonly expansion = input<TemplateRef<unknown> | null>(null);
  readonly picked = output<string>();

  /** The current row stays in view; with `oneStop` the focus follows it while it is in the list. */
  constructor() {
    afterRenderEffect(() => {
      this.current();
      const list = this.host.nativeElement;
      const row = list.querySelector<HTMLElement>('.is-current');
      if (!row) return;
      const moved = list.contains(document.activeElement) && document.activeElement !== row;
      if (this.oneStop() && moved) {
        row.focus({ preventScroll: true });
      }
      (row.querySelector<HTMLElement>('.runrow') ?? row).scrollIntoView?.({ block: 'nearest' });
    });
  }

  protected onKey(event: KeyboardEvent, id: string): void {
    const ids = this.days().flatMap((day) => day.rows.map((row) => row.id));
    const at = ids.indexOf(id);
    const next: Readonly<Record<string, number>> = {
      ArrowDown: Math.min(at + 1, ids.length - 1),
      ArrowUp: Math.max(at - 1, 0),
      Home: 0,
      End: ids.length - 1,
    };
    const to = next[event.key];
    if (to === undefined || event.target !== event.currentTarget) return;
    event.preventDefault();
    this.picked.emit(ids[to]);
  }
}
