import {
  booleanAttribute,
  Component,
  computed,
  ElementRef,
  inject,
  input,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { I18n } from '../../i18n/i18n';
import { menuStep } from '../menu-keys';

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
  /** The heading of the items under this one in the phone menu, such as `Filtered by rule`; its name when absent. */
  readonly menuLabel?: string;
}

/** A heading of the phone menu and the items under it. */
interface MenuSection {
  readonly label: string;
  readonly items: readonly ScreenNavItem[];
}

interface NavGroup {
  readonly item: ScreenNavItem;
  readonly children: readonly ScreenNavItem[];
}

/** A heading between groups of items. */
export interface ScreenNavLabel {
  readonly label: string;
  /** Only the heading of the phone menu: the side panel prints no label (a screen of two or three lists). */
  readonly menuOnly?: boolean;
}

/**
 * Navigation inside a screen: plain rows with a count in the side panel. Under 900px the rows become tabs, which wrap
 * where one line does not hold them; with `twoLevels` they become two lines instead: the first-level items as segments, then the items under the open one
 * as chips that wrap, so nothing hides behind a scroll. With `phoneMenu` the first-level items before the first label
 * become tiles with their full names, and everything else (the items under a tile, grouped under its `menuLabel`,
 * and the items under each label) sits in one menu behind an "Other" button, which names the item picked from it.
 * The menu is a native popover: Esc or a click outside closes it, the arrows move inside it. With `phoneSelect` every
 * item is one option of a native select, and the items where something waits stand beside it as buttons.
 */
@Component({
  selector: 'app-screen-nav',
  template: `
    <nav
      class="rows"
      [class.wide-only]="twoLevels() || phoneMenu() || phoneSelect()"
      [attr.aria-label]="label() ?? t().shared.screenNav.label"
    >
      @for (entry of entries(); track $index) {
        @if (isLabel(entry)) {
          @if (!entry.menuOnly) {
            <p class="label">{{ entry.label }}</p>
          }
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
    @if (phoneSelect()) {
      <div class="levels select-mode">
        <select
          [attr.aria-label]="label() ?? t().shared.screenNav.label"
          (change)="pickFromSelect($event)"
        >
          @for (group of optionGroups(); track $index) {
            @if (group.label) {
              <optgroup [label]="group.label">
                @for (item of group.items; track item.id) {
                  <option [value]="item.id" [selected]="item.id === selected()">
                    {{ optionText(item) }}
                  </option>
                }
              </optgroup>
            } @else {
              @for (item of group.items; track item.id) {
                <option [value]="item.id" [selected]="item.id === selected()">
                  {{ optionText(item) }}
                </option>
              }
            }
          }
        </select>
        @if (waiting().length > 0) {
          <nav class="waits" [attr.aria-label]="t().shared.screenNav.waiting">
            @for (item of waiting(); track item.id) {
              <button type="button" class="tile" (click)="picked.emit(item.id)">
                {{ item.name }}<span class="n">{{ item.count }}</span>
              </button>
            }
          </nav>
        }
      </div>
    }
    @if (phoneMenu()) {
      <nav class="levels menu-mode" [attr.aria-label]="label() ?? t().shared.screenNav.label">
        @for (group of tiles(); track group.item.id) {
          <button
            type="button"
            class="tile"
            [class.want]="group.item.want"
            [attr.aria-current]="group === tileOpen() ? 'page' : null"
            (click)="picked.emit(group.item.id)"
          >
            {{ group.item.short ?? group.item.name }}
            @if (group.item.count !== undefined && group.item.count !== null) {
              <span class="n">{{ group.item.count }}</span>
            }
          </button>
        }
        @if (sections().length > 0) {
          <button
            #otherButton
            type="button"
            class="tile other"
            aria-haspopup="menu"
            [attr.aria-expanded]="menuOpen()"
            [attr.aria-current]="inMenu() ? 'page' : null"
            popovertarget="screen-nav-menu"
            (keydown)="onButtonKey($event)"
          >
            @if (inMenu(); as item) {
              @if (item.dot; as dot) {
                <span class="dot" [style.background]="dot"></span>
              }
              <span class="name">{{ item.name }}</span>
              @if (item.count !== undefined && item.count !== null) {
                <span class="n">{{ item.count }}</span>
              }
            } @else {
              <span aria-hidden="true">···</span>
              <span class="sr-only">{{ t().shared.screenNav.other }}</span>
            }
            <svg viewBox="0 0 16 16" aria-hidden="true"><path d="M4 6l4 4 4-4" /></svg>
          </button>
          <div
            #menu
            id="screen-nav-menu"
            class="menu"
            popover
            role="menu"
            [attr.aria-label]="t().shared.screenNav.other"
            tabindex="-1"
            (toggle)="onToggle($event)"
            (keydown)="onMenuKey($event)"
          >
            @for (section of sections(); track section.label) {
              <p class="menu-label" role="presentation">{{ section.label }}</p>
              @for (item of section.items; track item.id) {
                <button
                  type="button"
                  role="menuitemradio"
                  tabindex="-1"
                  [attr.aria-checked]="item.id === selected()"
                  (click)="pickFromMenu(item.id)"
                >
                  <span class="dot" [style.background]="item.dot ?? 'transparent'"></span>
                  <span class="name">{{ item.name }}</span>
                  @if (item.count !== undefined && item.count !== null) {
                    <span class="n">{{ item.count }}</span>
                  }
                </button>
              }
            }
          </div>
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
    .menu {
      position: fixed;
      inset: auto;
      margin: 0;
      min-width: 220px;
      max-height: calc(100vh - 120px);
      overflow-y: auto;
      padding: 4px;
      border: 1px solid var(--line-strong);
      border-radius: var(--r-l);
      background: var(--panel);
      color: var(--text);
      box-shadow: var(--float);
    }
    .menu:popover-open {
      display: grid;
    }
    .menu-label {
      margin: 0;
      padding: 8px 8px 4px;
      color: var(--faint);
      font-size: var(--t-meta);
      font-weight: 500;
    }
    .menu button {
      display: grid;
      grid-template-columns: 8px minmax(0, 1fr) auto;
      align-items: center;
      column-gap: 8px;
      min-height: 40px;
      padding: 4px 8px;
      border: 0;
      border-radius: var(--r-m);
      background: none;
      color: var(--text);
      font: inherit;
      font-size: var(--t-body);
      text-align: left;
      cursor: pointer;
    }
    .menu button:hover,
    .menu button:focus-visible {
      background: var(--panel-2);
    }
    .menu button:focus-visible {
      outline: 2px solid var(--accent);
      outline-offset: -2px;
    }
    .menu button[aria-checked='true'] {
      background: var(--accent-soft);
      font-weight: 500;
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
      .tile {
        display: inline-flex;
        align-items: center;
        gap: 4px;
        min-height: 40px;
        padding: 4px 6px;
        border: 1px solid var(--line);
        border-radius: var(--r-m);
        background: var(--panel);
        color: var(--text);
        font: inherit;
        font-size: var(--t-body);
        white-space: nowrap;
        cursor: pointer;
      }
      .tile[aria-current] {
        border-color: var(--accent-line);
        box-shadow: inset 0 0 0 1px var(--accent-line);
        font-weight: 500;
      }
      .tile.want {
        color: var(--accent-strong);
        font-weight: 500;
      }
      .tile svg {
        width: 16px;
        height: 16px;
        fill: none;
        stroke: currentColor;
        stroke-width: 1.5;
        stroke-linecap: round;
        stroke-linejoin: round;
      }
      .levels.select-mode {
        display: flex;
        flex-wrap: wrap;
        align-items: center;
        gap: 6px;
        padding: 2px;
      }
      .select-mode select {
        flex: 1 1 140px;
        min-width: 0;
        min-height: 44px;
        padding: 6px 8px;
        border: 1px solid var(--field-line);
        border-radius: var(--r-m);
        background: var(--panel);
        color: var(--text);
        font: inherit;
        font-size: var(--t-body);
      }
      .select-mode select:focus-visible {
        outline: 2px solid var(--accent);
        outline-offset: -1px;
      }
      .waits {
        display: flex;
        flex-wrap: wrap;
        gap: 6px;
      }
      .waits .tile {
        min-height: 44px;
        padding: 4px 10px;
        gap: 8px;
      }
      .select-mode .n {
        min-width: 22px;
        padding: 0 6px;
        border-radius: var(--r-s);
        background: var(--nav-active);
        line-height: 20px;
        color: var(--text);
      }
      .levels.menu-mode {
        display: flex;
        flex-wrap: wrap;
        gap: 4px;
      }
      .menu-mode .n {
        min-width: 22px;
        padding: 0 6px;
        border-radius: var(--r-s);
        background: var(--nav-active);
        line-height: 20px;
        color: var(--text);
      }
      .rows {
        flex-direction: row;
        flex-wrap: wrap;
        gap: 6px;
        padding: 2px;
      }
      .label {
        display: none;
      }
      .tab {
        flex: none;
        width: auto;
        grid-template-columns: auto auto;
        min-height: 40px;
        padding: 8px;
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
  /** Under 900px: tiles for the first level, the rest in one menu. */
  readonly phoneMenu = input(false, { transform: booleanAttribute });
  /**
   * Under 900px: every item in one select, grouped under its label, and a button beside it for each other item with a
   * count, where something waits for the user.
   */
  readonly phoneSelect = input(false, { transform: booleanAttribute });

  private readonly menu = viewChild<ElementRef<HTMLElement>>('menu');
  private readonly otherButton = viewChild<ElementRef<HTMLElement>>('otherButton');
  protected readonly menuOpen = signal(false);

  /** The first-level items before the first label, each with the items under it. */
  protected readonly tiles = computed(() => {
    const tiles: { item: ScreenNavItem; children: ScreenNavItem[] }[] = [];
    for (const entry of this.entries()) {
      if (this.isLabel(entry)) break;
      const last = tiles.at(-1);
      if (entry.level === 2 && last) last.children.push(entry);
      else tiles.push({ item: entry, children: [] });
    }
    return tiles as readonly NavGroup[];
  });
  /** The items under the tiles, then those under each label. */
  protected readonly sections = computed(() => {
    const sections: MenuSection[] = this.tiles()
      .filter((tile) => tile.children.length > 0)
      .map((tile) => ({ label: tile.item.menuLabel ?? tile.item.name, items: tile.children }));
    let current: { label: string; items: ScreenNavItem[] } | null = null;
    for (const entry of this.entries()) {
      if (this.isLabel(entry)) {
        current = { label: entry.label, items: [] };
        sections.push(current);
      } else if (current) {
        current.items.push(entry);
      }
    }
    return sections.filter((section) => section.items.length > 0);
  });
  /** The tile that is selected. */
  protected readonly tileOpen = computed(() =>
    this.tiles().find((tile) => tile.item.id === this.selected()),
  );
  /** The selected item when the menu holds it. */
  protected readonly inMenu = computed(
    () =>
      this.sections()
        .flatMap((section) => section.items)
        .find((item) => item.id === this.selected()) ?? null,
  );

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

  /** The items of the select: those before the first label without a group, then one group per label. */
  protected readonly optionGroups = computed(() => {
    const groups: { label: string; items: ScreenNavItem[] }[] = [{ label: '', items: [] }];
    for (const entry of this.entries()) {
      if (this.isLabel(entry)) groups.push({ label: entry.label, items: [] });
      else groups.at(-1)?.items.push(entry);
    }
    return groups.filter((group) => group.items.length > 0);
  });
  /** The items other than the selected one where something waits: a count above zero. */
  protected readonly waiting = computed(() =>
    this.entries().filter(
      (entry): entry is ScreenNavItem =>
        !this.isLabel(entry) && entry.id !== this.selected() && (entry.count ?? 0) > 0,
    ),
  );

  protected optionText(item: ScreenNavItem): string {
    return item.count ? `${item.name} · ${item.count}` : item.name;
  }

  /**
   * The select keeps naming the open item: a pick the parent does not follow (a guard the user cancels) leaves it
   * there, and one it follows moves it through `selected`.
   */
  protected pickFromSelect(event: Event): void {
    const select = event.target as HTMLSelectElement;
    this.picked.emit(select.value);
    select.value = this.selected();
  }

  protected isLabel(entry: ScreenNavItem | ScreenNavLabel): entry is ScreenNavLabel {
    return 'label' in entry;
  }

  protected onButtonKey(event: KeyboardEvent): void {
    if (event.key !== 'ArrowDown' || this.menuOpen()) return;
    event.preventDefault();
    this.menu()?.nativeElement.showPopover();
  }

  /** Places the menu under its button, 8px inside the window, and focuses the picked item when it opens. */
  protected onToggle(event: Event): void {
    const menu = this.menu()?.nativeElement;
    const button = this.otherButton()?.nativeElement;
    if (!menu || !button) return;
    const open = (event as ToggleEvent).newState === 'open';
    this.menuOpen.set(open);
    if (!open) {
      if (menu.contains(document.activeElement) || document.activeElement === document.body) {
        button.focus();
      }
      return;
    }
    const place = button.getBoundingClientRect();
    menu.style.top = `${place.bottom + 4}px`;
    menu.style.left = `${Math.max(8, Math.min(place.left, innerWidth - menu.offsetWidth - 8))}px`;
    const items = this.menuItems();
    (items.find((item) => item.getAttribute('aria-checked') === 'true') ?? items.at(0))?.focus();
  }

  /**
   * Up, down, Home and End move through the menu; Tab closes it and goes on from its button. No key of it reaches the
   * list keys of the page.
   */
  protected onMenuKey(event: KeyboardEvent): void {
    const items = this.menuItems();
    const at = items.findIndex((item) => item === document.activeElement);
    const to = menuStep(event.key, at, items.length);
    if (to !== null) {
      event.preventDefault();
      items[to]?.focus();
    } else if (event.key === 'Tab') {
      // From the button, so the browser's own Tab goes to its neighbour.
      this.otherButton()?.nativeElement.focus();
      this.menu()?.nativeElement.hidePopover();
    }
    if (event.key !== 'Escape') event.stopPropagation();
  }

  protected pickFromMenu(id: string): void {
    this.picked.emit(id);
    this.menu()?.nativeElement.hidePopover();
    this.otherButton()?.nativeElement.focus();
  }

  private menuItems(): HTMLElement[] {
    return [
      ...(this.menu()?.nativeElement.querySelectorAll<HTMLElement>('[role=menuitemradio]') ?? []),
    ];
  }
}
