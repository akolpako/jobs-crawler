import { afterRenderEffect, Component, ElementRef, inject, input, output } from '@angular/core';
import { VacancyLocation } from '../../api/place';
import { I18n } from '../../i18n/i18n';
import { Pill, PillTone } from '../../shared/pill/pill';
import { PlaceName } from '../../shared/place/place';
import { SiteBadge } from '../../shared/site-badge/site-badge';

/** A site badge of a row. */
export interface RowSite {
  readonly name: string;
  readonly letter: string | null;
  readonly color: string | null;
}

/** A pair of the duplicates as a row: both sites, the role (and the other one when it differs), where, the verdict. */
export interface DuplicateRow {
  readonly key: string;
  readonly sites: readonly [RowSite, RowSite];
  readonly role: string;
  /** The role of the other posting when it differs; `null` otherwise. */
  readonly otherRole: string | null;
  /** `Halden Pay AG`; `Hidden employer` without one. */
  readonly company: string;
  readonly location: VacancyLocation;
  /** The place of the other posting when it differs; `null` otherwise. */
  readonly otherLocation: VacancyLocation | null;
  readonly verdict: string;
  readonly tone: PillTone;
  /** `95% contained`. */
  readonly numbers: string;
  /** `13 Nov`, `you, 13 Nov`. */
  readonly when: string;
}

/**
 * The pairs of the duplicates, the last decision on each: both site badges, the role (and the other role when it
 * differs), company and places, the verdict, the share of the text contained and the day. A click selects a row.
 */
@Component({
  selector: 'app-duplicate-list',
  imports: [Pill, PlaceName, SiteBadge],
  template: `
    <ol class="rows" [attr.aria-label]="label() ?? t().collect.pairs.rows">
      @for (row of rows(); track row.key) {
        <li class="row" [class.is-current]="row.key === current()">
          <button
            type="button"
            class="pick"
            [attr.aria-pressed]="row.key === current()"
            (click)="picked.emit(row.key)"
          >
            <span class="sites">
              @for (site of row.sites; track $index) {
                <app-site-badge [name]="site.name" [letter]="site.letter" [color]="site.color" />
              }
            </span>
            <span class="title">
              <span class="first">
                <b [title]="row.role">{{ row.role }}</b>
                <app-pill [text]="row.verdict" [tone]="row.tone" />
              </span>
              @if (row.otherRole) {
                <span class="and" [title]="row.otherRole"
                  >{{ t().collect.pairs.and }} {{ row.otherRole }}</span
                >
              }
              <span class="where"
                >{{ row.company }} · <app-place [location]="row.location" />
                @if (row.otherLocation) {
                  {{ t().collect.pairs.and }} <app-place [location]="row.otherLocation" />
                }
              </span>
              <span class="nums">{{ row.numbers }} · {{ row.when }}</span>
            </span>
          </button>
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
    .pick {
      display: grid;
      grid-template-columns: 22px minmax(0, 1fr);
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
    .sites {
      display: grid;
      gap: 4px;
      padding-top: 1px;
    }
    .title {
      min-width: 0;
    }
    .first {
      display: flex;
      align-items: center;
      gap: 8px;
      min-width: 0;
    }
    .first b {
      flex: 0 1 auto;
      min-width: 0;
      overflow: hidden;
      font-weight: 500;
      white-space: nowrap;
      text-overflow: ellipsis;
    }
    .first app-pill {
      flex: none;
      margin-left: auto;
    }
    .and,
    .where {
      display: block;
      overflow: hidden;
      font-size: var(--t-body);
      white-space: nowrap;
      text-overflow: ellipsis;
    }
    .where {
      margin-top: 1px;
      color: var(--muted);
    }
    .nums {
      display: block;
      margin-top: 4px;
      color: var(--muted);
      font-size: var(--t-meta);
    }
  `,
})
export class DuplicateList {
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  protected readonly t = inject(I18n).t;

  readonly rows = input.required<readonly DuplicateRow[]>();
  /** For screen readers: what the list holds. */
  readonly label = input<string>();
  /** Key of the current row; `null` for none. */
  readonly current = input<string | null>(null);
  readonly picked = output<string>();

  constructor() {
    afterRenderEffect(() => {
      this.current();
      this.host.nativeElement.querySelector('.is-current')?.scrollIntoView?.({ block: 'nearest' });
    });
  }
}
