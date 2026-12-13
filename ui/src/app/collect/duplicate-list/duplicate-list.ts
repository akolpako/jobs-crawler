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
import { VacancyLocation } from '../../api/place';
import { I18n } from '../../i18n/i18n';
import { Pill, PillTone } from '../../shared/pill/pill';
import { PlaceName } from '../../shared/place/place';
import { SiteBadge } from '../../shared/site-badge/site-badge';
import { Tip } from '../../shared/tip/tip';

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
  /** What the verdict means when its name does not say it all; none otherwise. */
  readonly verdictHint?: string;
  /** `95%`, or who decided when the decision has no numbers. */
  readonly numbers: string;
  /** The whole sentence of the numbers, in their bubble; none when they say it all. */
  readonly numbersHint?: string;
  /** `13 Nov`, `you, 13 Nov`. */
  readonly when: string;
}

/**
 * The pairs of the duplicates, the last decision on each: both site badges, the role (and the other role when it
 * differs), company and places, the verdict, the share of the text contained and the day. The list is one Tab stop,
 * the current row; the arrows, Home and End move from it, a click selects. With `expansion` (on a phone) the current
 * row shows the pane under itself.
 */
@Component({
  selector: 'app-duplicate-list',
  imports: [Pill, PlaceName, SiteBadge, Tip, NgTemplateOutlet],
  template: `
    <ol class="rows" [attr.aria-label]="label() ?? t().collect.pairs.rows">
      @for (row of rows(); track row.key) {
        <li
          class="row"
          [class.is-current]="row.key === current()"
          [attr.data-id]="row.key"
          [attr.tabindex]="row.key === current() ? 0 : -1"
          [attr.aria-current]="row.key === current() ? 'true' : null"
          (keydown)="onKey($event, row.key)"
        >
          <!-- eslint-disable-next-line @angular-eslint/template/click-events-have-key-events, @angular-eslint/template/interactive-supports-focus -- a mouse shortcut: the row itself takes the keys -->
          <div class="pick" (click)="picked.emit(row.key)">
            <span class="sites">
              @for (site of row.sites; track $index) {
                <app-site-badge [name]="site.name" [letter]="site.letter" [color]="site.color" />
              }
            </span>
            <span class="title">
              <span class="first">
                <b [appTip]="row.role" tipCut="">{{ row.role }}</b>
                <app-pill [text]="row.verdict" [tone]="row.tone" [hint]="row.verdictHint" />
              </span>
              @if (row.otherRole) {
                <span class="and" [appTip]="row.otherRole" tipCut=""
                  >{{ t().collect.pairs.and }} {{ row.otherRole }}</span
                >
              }
              <span class="where"
                >{{ row.company }} · <app-place [location]="row.location" />
                @if (row.otherLocation) {
                  {{ t().collect.pairs.and }} <app-place [location]="row.otherLocation" />
                }
              </span>
              <span class="nums"
                ><span class="share" [appTip]="row.numbersHint">{{ row.numbers }}</span> ·
                {{ row.when }}</span
              >
            </span>
          </div>
          @if (row.key === current() && expansion(); as template) {
            <div class="details"><ng-container *ngTemplateOutlet="template" /></div>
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
    .row {
      outline: none;
    }
    .row:focus-visible {
      box-shadow: inset 0 0 0 2px var(--accent);
    }
    .details {
      padding: 0 20px 16px;
      cursor: auto;
    }
    .share {
      text-decoration: underline dotted var(--line-strong);
      text-underline-offset: 3px;
    }
    .pick {
      display: grid;
      grid-template-columns: 22px minmax(0, 1fr);
      column-gap: 12px;
      align-items: start;
      padding: 12px 20px;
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
  /** What the current row shows under itself, such as the pane on a phone; none for nothing. */
  readonly expansion = input<TemplateRef<unknown> | null>(null);
  readonly picked = output<string>();

  constructor() {
    afterRenderEffect(() => {
      this.current();
      const row = this.host.nativeElement.querySelector<HTMLElement>('.is-current');
      if (!row) return;
      const list = this.host.nativeElement;
      if (list.contains(document.activeElement) && document.activeElement !== row) {
        row.focus({ preventScroll: true });
      }
      (row.querySelector<HTMLElement>('.pick') ?? row).scrollIntoView?.({ block: 'nearest' });
    });
  }

  protected onKey(event: KeyboardEvent, key: string): void {
    if (event.target !== event.currentTarget) return;
    const keys = this.rows().map((row) => row.key);
    const at = keys.indexOf(key);
    const next: Readonly<Record<string, number>> = {
      ArrowDown: Math.min(at + 1, keys.length - 1),
      ArrowUp: Math.max(at - 1, 0),
      Home: 0,
      End: keys.length - 1,
    };
    const to = next[event.key];
    if (to === undefined) return;
    event.preventDefault();
    this.picked.emit(keys[to]);
  }
}
