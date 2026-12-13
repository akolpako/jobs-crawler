import { NgTemplateOutlet } from '@angular/common';
import {
  afterRenderEffect,
  Component,
  ElementRef,
  inject,
  input,
  output,
  TemplateRef,
} from '@angular/core';
import { VacancyLocation } from '../api/place';
import { I18n } from '../i18n/i18n';
import { RowCounts } from '../review/row-counts/row-counts';
import { CompanyAvatar } from '../shared/company-avatar/company-avatar';
import { Pill, PillTone } from '../shared/pill/pill';
import { PlaceName } from '../shared/place/place';
import { JudgedRule, Score } from '../shared/score/score';
import { Tip } from '../shared/tip/tip';

/** One vacancy of an Evaluate list. */
export interface EvalRow {
  readonly key: string;
  readonly role: string;
  /** `null` for a hidden employer. */
  readonly company: string | null;
  /** The company's logo; `null` for the initials. */
  readonly logo: string | null;
  readonly location: VacancyLocation;
  /** Such as `14 Nov`; empty for none. */
  readonly date: string;
  /** The score tile instead of the avatar, its breakdown in the bubble; absent for none. */
  readonly score?: {
    readonly value: number;
    readonly band: string;
    readonly breakdown: string | null;
  };
  /** The pluses, minuses and marks of the rating, as Review's column at the right edge; absent for none. */
  readonly counts?: {
    readonly plus: readonly JudgedRule[];
    readonly minus: readonly JudgedRule[];
    readonly marks: readonly string[];
  };
  /** What differs on this row, at its right edge, or after the date beside the counts; empty for nothing. */
  readonly pills: readonly {
    readonly text: string;
    readonly tone: PillTone;
    readonly hint?: string;
  }[];
  /** What this visit did with the row, under its head, which dims; none while it waits. */
  readonly outcome?: string;
}

const STEPS: Readonly<Record<string, number | 'first' | 'last'>> = {
  ArrowDown: 1,
  ArrowUp: -1,
  Home: 'first',
  End: 'last',
};

/**
 * The vacancies of an Evaluate list in the rows of Review: the score tile or the avatar, the role in up to two lines,
 * company, place and date in one line, and at the right only what differs, or the column of counts. The list is one
 * Tab stop, the current row; the arrows, Home and End move from it. A click selects. With `expansion` (on a phone)
 * the current row shows the pane under itself.
 */
@Component({
  selector: 'app-eval-list',
  imports: [NgTemplateOutlet, CompanyAvatar, Score, Pill, PlaceName, Tip, RowCounts],
  template: `
    <ol class="rows" [attr.aria-label]="label()">
      @for (row of rows(); track row.key) {
        <li
          class="row"
          [class.is-current]="row.key === current()"
          [class.decided]="row.outcome"
          [attr.data-id]="row.key"
          [attr.tabindex]="row.key === current() ? 0 : -1"
          [attr.aria-current]="row.key === current() ? 'true' : null"
          (keydown)="onKey($event, row.key)"
        >
          <!-- eslint-disable-next-line @angular-eslint/template/click-events-have-key-events, @angular-eslint/template/interactive-supports-focus -- a mouse shortcut: the row itself takes the keys -->
          <div class="head" [class.counted]="row.counts" (click)="picked.emit(row.key)">
            @if (row.score; as score) {
              <app-score
                [score]="score.value"
                [band]="score.band"
                [breakdown]="score.breakdown"
                [tile]="true"
              />
            } @else {
              <app-company-avatar [name]="row.company" [logo]="row.logo" />
            }
            <span class="title">
              <span class="role" [appTip]="row.role" tipCut="">{{ row.role }}</span>
              <span class="where"
                ><span class="co"
                  >{{ row.company ?? t().shared.hiddenEmployer
                  }}<app-place [location]="row.location" lead=", "
                /></span>
                @if (row.date) {
                  <span class="when">&nbsp;· {{ row.date }}</span>
                }
                @if (row.counts) {
                  @for (pill of row.pills; track $index) {
                    <app-pill [text]="pill.text" [tone]="pill.tone" [hint]="pill.hint" />
                  }
                }
              </span>
            </span>
            @if (row.counts; as counts) {
              <app-row-counts
                class="counts"
                [plus]="counts.plus"
                [minus]="counts.minus"
                [marks]="counts.marks"
                [redFlag]="null"
              />
            } @else if (row.pills.length > 0) {
              <span class="right">
                @for (pill of row.pills; track $index) {
                  <app-pill [text]="pill.text" [tone]="pill.tone" [hint]="pill.hint" />
                }
              </span>
            }
          </div>
          @if (row.outcome; as outcome) {
            <p class="outcome">{{ outcome }}</p>
          }
          @if (row.key === current() && expansion(); as template) {
            <div class="details"><ng-container *ngTemplateOutlet="template" /></div>
          }
        </li>
      }
    </ol>
  `,
  styles: `
    .rows {
      margin: 12px -16px 0;
      padding: 0;
      list-style: none;
      border-top: 1px solid var(--line-strong);
      border-bottom: 1px solid var(--line);
    }
    .row {
      position: relative;
      border-top: 1px solid var(--line);
      outline: none;
    }
    .row:first-child {
      border-top: 0;
    }
    .row.is-current {
      background: var(--accent-soft);
    }
    .row:focus-visible {
      box-shadow: inset 0 0 0 2px var(--accent);
    }
    .head {
      position: relative;
      display: grid;
      grid-template-columns: 36px minmax(0, 1fr) auto;
      column-gap: 12px;
      align-items: start;
      padding: 12px 20px;
      cursor: pointer;
    }
    .head.counted {
      padding-right: 72px;
    }
    .counts {
      position: absolute;
      top: 7px;
      right: 20px;
      bottom: 7px;
    }
    .row:not(.is-current) .head:hover {
      background: var(--panel-2);
    }
    .title {
      min-height: 58px;
      min-width: 0;
    }
    .role {
      display: -webkit-box;
      max-height: 40px;
      overflow: hidden;
      font-weight: 500;
      line-height: 20px;
      overflow-wrap: anywhere;
      -webkit-box-orient: vertical;
      -webkit-line-clamp: 2;
      line-clamp: 2;
    }
    /* The date is never cut: the company and the place give way. */
    .where {
      display: flex;
      min-width: 0;
      color: var(--muted);
      font-size: var(--t-meta);
      line-height: 18px;
      white-space: nowrap;
    }
    .co {
      min-width: 0;
      overflow: hidden;
      text-overflow: ellipsis;
    }
    .when {
      flex: none;
    }
    .where app-pill {
      flex: none;
      margin-left: 6px;
    }
    .right {
      display: flex;
      flex-wrap: wrap;
      justify-content: flex-end;
      gap: 4px;
      max-width: 160px;
    }
    .decided .head {
      opacity: 0.55;
    }
    .outcome {
      margin: -4px 0 0;
      padding: 0 20px 12px 68px;
      font-size: var(--t-body);
      font-weight: 500;
    }
    .details {
      padding: 0 16px 20px;
    }
    @media (max-width: 899px) {
      .head {
        grid-template-columns: 40px minmax(0, 1fr) auto;
        padding-inline: 16px;
      }
      .outcome {
        padding-inline: 68px 16px;
      }
      .is-current .outcome {
        display: none;
      }
    }
  `,
})
export class EvalList {
  protected readonly t = inject(I18n).t;
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  readonly rows = input.required<readonly EvalRow[]>();
  /** For screen readers: what the list holds. */
  readonly label = input.required<string>();
  /** The key of the current row; `null` for none. */
  readonly current = input<string | null>(null);
  /** What the current row shows under its head; `null` when the pane beside the list shows it. */
  readonly expansion = input<TemplateRef<unknown> | null>(null);
  /** The key of the row to make current. */
  readonly picked = output<string>();

  /** The focus follows the current row while it is in the list; the current row stays in view. */
  constructor() {
    afterRenderEffect(() => {
      const key = this.current();
      const list = this.host.nativeElement;
      const row = key ? list.querySelector<HTMLElement>(`[data-id="${CSS.escape(key)}"]`) : null;
      if (!row) return;
      if (list.contains(document.activeElement) && document.activeElement !== row) {
        row.focus({ preventScroll: true });
      }
      row.scrollIntoView?.({ block: 'nearest' });
    });
  }

  protected onKey(event: KeyboardEvent, key: string): void {
    const step = STEPS[event.key];
    if (step === undefined || event.target !== event.currentTarget) return;
    event.preventDefault();
    const keys = this.rows().map((row) => row.key);
    const at = keys.indexOf(key);
    const next =
      step === 'first'
        ? 0
        : step === 'last'
          ? keys.length - 1
          : Math.max(0, Math.min(keys.length - 1, at + step));
    this.picked.emit(keys[next]);
  }
}
