import { afterRenderEffect, Component, ElementRef, inject, input, output } from '@angular/core';
import { VacancyLocation } from '../../api/place';
import { CompanyAvatar } from '../company-avatar/company-avatar';
import { Pill, PillTone } from '../pill/pill';
import { PlaceName } from '../place/place';
import { Score } from '../score/score';
import { I18n } from '../../i18n/i18n';
import { Tip } from '../tip/tip';

/** One vacancy in a pick list. */
export interface PickItem {
  readonly key: string;
  readonly role: string;
  /** `null` for a hidden employer. */
  readonly company: string | null;
  /** The company's logo; absent or `null` for the initials. */
  readonly logo?: string | null;
  readonly location: VacancyLocation;
  /** Absent where the list is one status, as in Prepare. */
  readonly pill?: string;
  readonly tone?: PillTone;
  /** Such as `14 Nov`; empty for none. */
  readonly date: string;
  /** The tooltip of the date, such as `Posted 12 Nov`; absent for none. */
  readonly dateHint?: string;
  /** The score before the pill, in the colour of its band, with its breakdown in the tooltip; absent for none. */
  readonly score?: {
    readonly value: number;
    readonly band: string;
    /** `null` or absent: the tooltip names the score alone. */
    readonly breakdown?: string | null;
  };
  /** What was done with the row in this visit, such as `Applied today.`: the row stays, dimmed; absent for none. */
  readonly outcome?: { readonly text: string; readonly tone: 'ok' | 'no' };
}

/**
 * Vacancies as rows of the list column of a sheet: avatar, role, company and city on the left, a pill with the date
 * under it on the right, a score before the pill when the row has one; a list of one status needs no pill. The role
 * takes up to two lines and then ends with an ellipsis; the whole of it is in the tooltip. One row is current and kept
 * in view; a click or Enter selects. A row decided in this visit stays dimmed with what was done under it.
 */
@Component({
  selector: 'app-pick-list',
  imports: [Tip, CompanyAvatar, Pill, Score, PlaceName],
  template: `
    <ol class="rows" [attr.aria-label]="label()">
      @for (item of items(); track item.key) {
        <li
          class="row"
          [class.is-current]="item.key === current()"
          [class.is-decided]="item.outcome !== undefined"
        >
          <button
            type="button"
            class="pick"
            [attr.aria-pressed]="item.key === current()"
            (click)="picked.emit(item.key)"
          >
            <app-company-avatar [name]="item.company" [size]="36" [logo]="item.logo ?? null" />
            <span class="title">
              <b class="role" [appTip]="item.role" tipCut="">{{ item.role }}</b>
              <span class="where"
                >{{ item.company ?? t().shared.hiddenEmployer
                }}<app-place [location]="item.location" lead=", "
              /></span>
            </span>
            <span class="right">
              <span class="line">
                @if (item.score; as score) {
                  <app-score
                    [score]="score.value"
                    [band]="score.band"
                    [breakdown]="score.breakdown ?? null"
                  />
                }
                @if (item.pill; as pill) {
                  <app-pill [text]="pill" [tone]="item.tone ?? 'neutral'" />
                }
              </span>
              @if (item.date) {
                <span class="date" [appTip]="item.dateHint ?? null">{{ item.date }}</span>
              }
            </span>
          </button>
          @if (item.outcome; as done) {
            <p class="outcome" [class]="done.tone">{{ done.text }}</p>
          }
        </li>
      }
    </ol>
  `,
  styles: `
    .rows {
      margin: 12px 0 0;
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
    .row:has(> .pick:focus-visible) {
      outline: 2px solid var(--accent);
      outline-offset: -2px;
    }
    .pick:focus-visible {
      outline: none;
    }
    .pick {
      display: grid;
      grid-template-columns: 36px minmax(0, 1fr) auto;
      column-gap: 12px;
      align-items: start;
      width: 100%;
      padding: 12px 14px;
      border: 0;
      background: none;
      color: inherit;
      font: inherit;
      text-align: left;
      cursor: pointer;
    }
    .row:not(.is-current) .pick:hover {
      background: var(--panel-2);
    }
    .title {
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
    .where {
      display: block;
      overflow: hidden;
      white-space: nowrap;
      text-overflow: ellipsis;
      color: var(--muted);
      font-size: var(--t-meta);
    }
    .right {
      display: flex;
      flex-direction: column;
      align-items: flex-end;
      gap: 4px;
    }
    .line {
      display: inline-flex;
      align-items: center;
      gap: 6px;
    }
    .is-decided .pick > * {
      opacity: 0.45;
    }
    .outcome {
      margin: 0;
      padding: 0 14px 12px 62px;
      font-size: var(--t-body);
      font-weight: 500;
    }
    .outcome.ok {
      color: var(--text);
    }
    .outcome.no {
      color: var(--muted);
    }
    .date {
      color: var(--faint);
      font-size: var(--t-meta);
      font-variant-numeric: tabular-nums;
    }
  `,
})
export class PickList {
  protected readonly t = inject(I18n).t;
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  readonly items = input.required<readonly PickItem[]>();
  /** For screen readers: what the list holds. */
  readonly label = input.required<string>();
  /** Key of the current row; `null` for none. */
  readonly current = input<string | null>(null);
  /** Key of the row chosen by a click or Enter. */
  readonly picked = output<string>();

  constructor() {
    afterRenderEffect(() => {
      this.current();
      this.host.nativeElement.querySelector('.is-current')?.scrollIntoView?.({ block: 'nearest' });
    });
  }
}
