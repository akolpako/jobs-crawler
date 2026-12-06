import { booleanAttribute, Component, computed, inject, input, output } from '@angular/core';
import { I18n } from '../../i18n/i18n';

export interface ScreenNavItem {
  readonly id: string;
  readonly name: string;
  /** `null` to show no count. */
  readonly count?: number | null;
  /** 2 indents the item under the one before. */
  readonly level?: 1 | 2;
  /** The name of a first-level item on a phone in two levels; `name` when absent. */
  readonly short?: string;
  /** A CSS colour of the dot before a second-level item on a phone, such as a band; no dot when absent. */
  readonly dot?: string;
  /** A quiet second line under the name, such as the file of an item; none when absent. */
  readonly note?: string;
  /** The main action of the screen while it is missing: a violet button in the side panel and a violet segment. */
  readonly want?: boolean;
}

interface NavGroup {
  readonly item: ScreenNavItem;
  readonly children: readonly ScreenNavItem[];
}

/** A heading between groups of items. */
export interface ScreenNavLabel {
  readonly label: string;
}

/**
 * Navigation inside a screen: plain rows with a count in the side panel. Under 900px the rows become one line of tabs;
 * with `twoLevels` they become two lines instead: the first-level items as segments, then the items under the open one
 * as chips that wrap, so nothing hides behind a scroll.
 */
@Component({
  selector: 'app-screen-nav',
  template: `
    <nav
      class="rows"
      [class.wide-only]="twoLevels()"
      [attr.aria-label]="label() ?? t().shared.screenNav.label"
    >
      @for (entry of entries(); track $index) {
        @if (isLabel(entry)) {
          <p class="label">{{ entry.label }}</p>
        } @else {
          @if (entry.want) {
            <button
              type="button"
              class="btn primary want"
              [attr.aria-current]="entry.id === selected() ? 'page' : null"
              (click)="picked.emit(entry.id)"
            >
              {{ entry.name }}
            </button>
          } @else {
            <button
              type="button"
              class="tab"
              [class.sub-item]="entry.level === 2"
              [attr.aria-current]="entry.id === selected() ? 'page' : null"
              (click)="picked.emit(entry.id)"
            >
              <span class="what">
                <span class="name">{{ entry.name }}</span>
                @if (entry.note) {
                  <span class="note">{{ entry.note }}</span>
                }
              </span>
              <span class="n" [class.zero]="!entry.count">{{ entry.count ?? '' }}</span>
            </button>
          }
        }
      }
    </nav>
    @if (twoLevels()) {
      <nav class="levels" [attr.aria-label]="label() ?? t().shared.screenNav.label">
        <div class="segments">
          @for (group of groups(); track group.item.id) {
            <button
              type="button"
              [class.want]="group.item.want"
              [attr.aria-current]="
                group === open() ? (group.item.id === selected() ? 'page' : 'true') : null
              "
              (click)="picked.emit(group.item.id)"
            >
              {{ group.item.short ?? group.item.name }}
              @if (group.item.count !== undefined && group.item.count !== null) {
                <span class="n">{{ group.item.count }}</span>
              }
            </button>
          }
        </div>
        @if (open(); as group) {
          @if (group.children.length) {
            <div class="chips" role="group" [attr.aria-label]="group.item.name">
              <button
                type="button"
                [attr.aria-current]="group.item.id === selected() ? 'page' : null"
                (click)="picked.emit(group.item.id)"
              >
                {{ t().shared.screenNav.all }}
                @if (group.item.count !== undefined && group.item.count !== null) {
                  <span class="n">{{ group.item.count }}</span>
                }
              </button>
              @for (child of group.children; track child.id) {
                <button
                  type="button"
                  [attr.aria-current]="child.id === selected() ? 'page' : null"
                  (click)="picked.emit(child.id)"
                >
                  @if (child.dot; as dot) {
                    <span class="dot" [style.background]="dot"></span>
                  }
                  {{ child.name }}
                  @if (child.count !== undefined && child.count !== null) {
                    <span class="n">{{ child.count }}</span>
                  }
                </button>
              }
            </div>
          }
        }
      </nav>
    }
  `,
  styles: `
    .rows {
      display: flex;
      flex-direction: column;
      gap: 2px;
    }
    .levels {
      display: none;
    }
    .label {
      margin: 0;
      padding: 16px 10px 6px;
      color: var(--faint);
      font-size: var(--t-meta);
      font-weight: 500;
    }
    .tab {
      display: grid;
      grid-template-columns: minmax(0, 1fr) auto;
      align-items: center;
      column-gap: 10px;
      width: 100%;
      padding: 8px 10px;
      border: 0;
      border-radius: var(--r-m);
      background: none;
      text-align: left;
      cursor: pointer;
      color: var(--muted);
      font: inherit;
    }
    .tab:hover {
      background: var(--nav-active);
    }
    .name {
      color: var(--text);
      font-weight: 500;
    }
    .what {
      min-width: 0;
    }
    .note {
      display: block;
      overflow: hidden;
      color: var(--faint);
      font-size: var(--t-meta);
      font-weight: 400;
      text-overflow: ellipsis;
      white-space: nowrap;
    }
    .rows .want {
      justify-content: center;
      width: 100%;
      margin-bottom: 8px;
    }
    .sub-item {
      padding-left: 26px;
    }
    .sub-item .name {
      font-weight: 400;
      color: var(--muted);
    }
    .n {
      min-width: 22px;
      padding: 0 6px;
      border-radius: var(--r-s);
      background: var(--nav-active);
      font-family: var(--font-num);
      font-size: var(--t-meta);
      font-weight: 500;
      line-height: 20px;
      text-align: center;
      font-variant-numeric: tabular-nums;
    }
    .n.zero {
      background: none;
      color: var(--faint);
    }
    .tab[aria-current] {
      background: var(--panel);
      box-shadow: inset 0 0 0 1px var(--line-strong);
    }
    .tab[aria-current] .n {
      background: var(--accent-soft);
      color: var(--accent-strong);
    }
    @media (max-width: 899px) {
      .rows.wide-only {
        display: none;
      }
      .levels {
        display: grid;
        gap: 8px;
      }
      .segments {
        display: flex;
        width: min(100%, 460px);
        gap: 2px;
        padding: 4px;
        border: 1px solid var(--line);
        border-radius: var(--r-l);
        background: var(--panel-2);
      }
      .segments button {
        display: inline-flex;
        flex: 1 1 auto;
        min-width: 0;
        align-items: center;
        justify-content: center;
        gap: 4px;
        padding: 6px 4px;
        border: 0;
        border-radius: var(--r-m);
        background: none;
        color: var(--muted);
        font: inherit;
        font-size: var(--t-body);
        white-space: nowrap;
        cursor: pointer;
      }
      .segments button[aria-current] {
        background: var(--panel);
        color: var(--text);
        font-weight: 500;
        box-shadow: inset 0 0 0 1px var(--line-strong);
      }
      .segments button.want {
        color: var(--accent-strong);
        font-weight: 500;
      }
      .levels .n {
        min-width: 0;
        padding: 0;
        background: none;
        line-height: inherit;
        color: var(--faint);
        font-size: var(--t-meta);
        font-variant-numeric: tabular-nums;
      }
      .chips {
        display: flex;
        flex-wrap: wrap;
        gap: 6px;
      }
      .chips button {
        display: inline-flex;
        align-items: center;
        gap: 6px;
        padding: 4px 10px;
        border: 1px solid var(--line-strong);
        border-radius: 999px;
        background: var(--panel);
        color: var(--text);
        font: inherit;
        font-size: var(--t-body);
        white-space: nowrap;
        cursor: pointer;
      }
      .chips button[aria-current] {
        border-color: var(--accent-line);
        background: var(--accent-soft);
        color: var(--accent-strong);
        font-weight: 500;
      }
      .chips button[aria-current] .n {
        color: var(--accent-strong);
      }
      .dot {
        width: 8px;
        height: 8px;
        border-radius: 50%;
      }
      .rows {
        flex-direction: row;
        gap: 6px;
        overflow-x: auto;
        scrollbar-width: none;
        padding: 2px;
      }
      .label {
        display: none;
      }
      .tab {
        flex: none;
        width: auto;
        grid-template-columns: auto auto;
        border: 1px solid var(--line);
        background: var(--panel);
        white-space: nowrap;
      }
    }
  `,
})
export class ScreenNav {
  protected readonly t = inject(I18n).t;
  readonly entries = input.required<readonly (ScreenNavItem | ScreenNavLabel)[]>();
  readonly selected = input.required<string>();
  readonly label = input<string>();
  /** Under 900px: segments for the first level and chips for the items under the open one. */
  readonly twoLevels = input(false, { transform: booleanAttribute });
  /** The id of the clicked item. */
  readonly picked = output<string>();

  protected readonly groups = computed(() => {
    const groups: { item: ScreenNavItem; children: ScreenNavItem[] }[] = [];
    for (const entry of this.entries()) {
      if (this.isLabel(entry)) continue;
      const last = groups.at(-1);
      if (entry.level === 2 && last) last.children.push(entry);
      else groups.push({ item: entry, children: [] });
    }
    return groups as readonly NavGroup[];
  });
  /** The first-level item that is selected or holds the selected item. */
  protected readonly open = computed(() =>
    this.groups().find(
      (group) =>
        group.item.id === this.selected() ||
        group.children.some((child) => child.id === this.selected()),
    ),
  );

  protected isLabel(entry: ScreenNavItem | ScreenNavLabel): entry is ScreenNavLabel {
    return 'label' in entry;
  }
}
