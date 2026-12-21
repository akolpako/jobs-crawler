import { Component, computed, inject, input, output } from '@angular/core';
import { ReviewRow } from '../../api/review';
import { CompanyAvatar } from '../../shared/company-avatar/company-avatar';
import { Pill, PillTone } from '../../shared/pill/pill';
import { Score, scoreBreakdown } from '../../shared/score/score';
import { duplicatePill, placeText, shortDay } from '../review-view';
import { PlaceName } from '../../shared/place/place';
import { RowCounts } from '../row-counts/row-counts';
import { I18n } from '../../i18n/i18n';
import { Tip } from '../../shared/tip/tip';
import { WriteControl } from '../../shared/writes';

/** What the user decided on a row in this visit; the row stays, dimmed, until the list is left. */
export interface Outcome {
  readonly text: string;
  /** `ok` for a vacancy taken further, `no` for one turned down. */
  readonly tone: 'ok' | 'no';
  /** The decision can be taken back: the row offers Undo. */
  readonly undo?: boolean;
  /** A merge is taken back by Split, which leaves no link: the button says Split. */
  readonly split?: boolean;
  /** `u` takes this decision back: the Undo button names the key. */
  readonly key?: boolean;
}

/**
 * A vacancy of a Review list in a row of one fixed height: the score instead of the avatar, the role in up to two
 * lines, company, city and date under it in one line, and at the right edge the column of pluses, minuses, marks and
 * the red flag. A row with a pill (Rejected, possible duplicates) shows it and the date on the right; one
 * without a score (possible duplicates) keeps the avatar. A click anywhere selects the row; it never opens the vacancy. When `expanded` (on a phone, under
 * 900px) the current row shows the projected short version of the pane.
 */
@Component({
  selector: 'li[app-vacancy-row]',
  imports: [CompanyAvatar, Score, Pill, RowCounts, PlaceName, Tip, WriteControl],
  host: {
    class: 'row',
    '[attr.tabindex]': 'current() ? 0 : -1',
    '[class.is-current]': 'current()',
    '[class.is-decided]': 'outcome() !== null',
    '[class.rated]': 'pill() === null',
    '[class.rejected]': 'row().rejection !== null',
    '[attr.aria-current]': 'current() ? "true" : null',
  },
  template: `
    <!-- eslint-disable-next-line @angular-eslint/template/click-events-have-key-events, @angular-eslint/template/interactive-supports-focus -- a mouse shortcut: the keyboard moves through rows with the list keys of the page -->
    <div class="head" (click)="onClick()">
      @if (score(); as score) {
        <app-score
          [score]="score.value"
          [band]="score.band"
          [breakdown]="breakdown()"
          [tile]="true"
        />
      } @else {
        <app-company-avatar [name]="row().company" [logo]="logo()" />
      }
      <span class="title">
        <span class="role" [appTip]="row().role" tipCut="">{{ row().role }}</span>
        <span class="where"
          ><span class="co" [appTip]="whereTip()" tipCut=""
            >{{ company() }}<app-place [location]="row()" lead=", " /></span
          ><span class="when">{{ dated() }}</span></span
        >
      </span>
      @if (pill(); as pill) {
        <span class="right">
          <app-pill [text]="pill.text" [tone]="pill.tone" [hint]="pill.hint" />
          <span class="date">{{ date() }}</span>
        </span>
      } @else {
        <app-row-counts
          class="counts"
          [plus]="row().plus"
          [minus]="row().minus"
          [marks]="marks()"
          [redFlag]="row().redFlags.length > 0"
          [redFlagFact]="row().redFlags[0]?.fact ?? null"
        />
      }
    </div>
    @if (expanded()) {
      <div class="details"><ng-content /></div>
    }
    @if (outcome(); as done) {
      <p class="outcome" [class]="done.tone">
        <span class="text">{{ done.text }}</span>
        @if (done.undo) {
          <button type="button" class="btn" [appWrite]="busy()" (click)="undone.emit()">
            @if (done.split) {
              {{ t().review.actions.split }}
            } @else {
              {{ t().review.actions.undo }}
              @if (done.key) {
                <kbd aria-hidden="true">u</kbd>
              }
            }
          </button>
        }
      </p>
    }
  `,
  styles: `
    :host {
      position: relative;
      display: block;
      border-top: 1px solid var(--line);
      outline: none;
    }
    :host(:first-child) {
      border-top: 0;
    }
    :host(.is-current) {
      background: var(--accent-soft);
    }
    :host(:focus-visible) {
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
    :host(.rated) .head {
      padding-right: 72px;
    }
    :host(:not(.is-current)) .head:hover {
      background: var(--panel-2);
    }
    :host(.is-decided) .head > * {
      opacity: 0.45;
    }
    .title {
      height: 58px;
      min-width: 0;
    }
    .role {
      display: -webkit-box;
      max-height: 40px;
      overflow: hidden;
      color: inherit;
      font-weight: 500;
      line-height: 20px;
      text-decoration: none;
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
    .right {
      display: flex;
      flex-direction: column;
      align-items: flex-end;
      gap: 4px;
      min-width: 0;
    }
    /* A reason may be a sentence the agent wrote; the role keeps its room and the pane reads the reason in full. */
    :host(.rejected) .right {
      max-width: 120px;
    }
    .counts {
      position: absolute;
      top: 7px;
      right: 20px;
      bottom: 7px;
    }
    :host(.is-current) .counts {
      --panel-2: var(--panel);
    }
    .date {
      color: var(--faint);
      font-size: var(--t-meta);
      font-variant-numeric: tabular-nums;
    }
    .details {
      padding: 2px 20px 16px 68px;
    }
    .outcome {
      display: flex;
      align-items: center;
      gap: 10px;
      margin: 0;
      padding: 0 20px 12px 68px;
      font-size: var(--t-body);
      font-weight: 500;
    }
    .outcome .btn {
      padding: 2px 8px;
      font-size: var(--t-meta);
    }
    .outcome.ok {
      color: var(--text);
    }
    .outcome.no {
      color: var(--muted);
    }
    @media (max-width: 899px) {
      .head {
        grid-template-columns: 40px minmax(0, 1fr) auto;
      }
      .details,
      .outcome {
        padding-left: 72px;
      }
    }
    @media (max-width: 599px) {
      .details,
      .outcome {
        padding-left: 20px;
      }
    }
    @media (prefers-reduced-motion: no-preference) {
      :host {
        transition: background-color 140ms var(--ease);
      }
      .details {
        animation: open 180ms var(--ease);
      }
      @keyframes open {
        from {
          opacity: 0;
          transform: translateY(-4px);
        }
      }
    }
  `,
})
export class VacancyRow {
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  readonly row = input.required<ReviewRow>();
  readonly current = input(false);
  /** The company's logo, shown in a row without a score; `null` for the initials. */
  readonly logo = input<string | null>(null);
  /** Shows the projected details under the head; for narrow screens without a reading pane. */
  readonly expanded = input(false);
  /** `null` while the row is open. */
  readonly outcome = input<Outcome | null>(null);
  /** A request on the vacancy is in flight: Undo takes no press. */
  readonly busy = input(false);
  /** The row was clicked: the page selects it. */
  readonly picked = output();
  /** Undo was pressed on a decided row. */
  readonly undone = output();

  protected readonly company = computed(() => this.row().company ?? this.t().shared.hiddenEmployer);
  /** The date after company and place in a rated row, whose right edge holds the counts. */
  /** The company and the place in full, for the bubble while they are cut. */
  protected readonly whereTip = computed(() => {
    const place = this.row().city ? placeText(this.t().shared.place.remote, this.row()) : '';
    return place ? `${this.company()}, ${place}` : this.company();
  });
  protected readonly dated = computed(() =>
    this.pill() === null && this.row().postedAt ? `\u00a0· ${this.date()}` : '',
  );
  protected readonly marks = computed(() =>
    this.row()
      .flags.filter((flag) => !flag.system)
      .map((flag) => flag.label),
  );
  /** `null` for a row without a score, which shows the company avatar instead. */
  protected readonly score = computed(() => {
    const row = this.row();
    return row.score !== null && row.group ? { value: row.score, band: row.group } : null;
  });
  /**
   * The reason of a rejection, or how alike a possible duplicate is to its earlier posting. A reason
   * longer than the pill is cut, so it is in the tooltip whole.
   */
  protected readonly pill = computed<{ text: string; tone: PillTone; hint?: string } | null>(() => {
    const rejection = this.row().rejection;
    if (rejection) {
      return {
        text: rejection.label,
        tone: 'neutral',
        hint: this.t().review.rejectedHint(rejection.label),
      };
    }
    const duplicate = this.row().duplicate;
    return duplicate ? duplicatePill(this.t().review, duplicate.similarity) : null;
  });
  /** The day of the rejection in the list of rejected vacancies, else the day it was posted. */
  protected readonly date = computed(() =>
    shortDay(this.i18n.formats(), this.row().rejection?.at ?? this.row().postedAt),
  );
  protected readonly breakdown = computed(() => {
    const row = this.row();
    return row.raw === null || row.score === null
      ? null
      : scoreBreakdown(this.i18n.t().shared.score, row.plus, row.minus, row.raw, row.score);
  });

  /**
   * A click anywhere on the row only selects it, a decided one too, so that its decision can be taken back; the Open
   * button or `o` opens the vacancy.
   */
  protected onClick(): void {
    this.picked.emit();
  }
}
