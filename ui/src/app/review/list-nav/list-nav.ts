import {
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
import { menuStep } from '../../shared/menu-keys';
import { Tip } from '../../shared/tip/tip';

export type ListIcon = 'eye' | 'copy' | 'mail' | 'undo';

/** A list of the Review screen in the side panel. */
export interface ListNavItem {
  readonly id: string;
  readonly name: string;
  /** The rule of the list: a group shows it as the tooltip of its tab; every list shows it under its title. */
  readonly rule: string;
  /** The letter on the badge of a band; lists that are not bands show `icon`. */
  readonly mark?: string;
  /** The band colouring the badge: `green`, `yellow` or `red`. */
  readonly tone?: string;
  readonly icon?: ListIcon;
  /** Rows still to decide; in a passive list, its rows. A band shows a zero, grey; another list shows it only while it is open. */
  readonly count: number;
  /** Nothing in it waits for a decision (Rejected): its count is grey and stays out of the count of "Other". */
  readonly passive?: boolean;
}

const MORE = 'M6 12h.01 M12 12h.01 M18 12h.01';

const ICONS: Record<ListIcon, string> = {
  eye: 'M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12Z M12 9a3 3 0 1 0 0 6 3 3 0 0 0 0-6Z',
  copy: 'M10 8h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2h-8a2 2 0 0 1-2-2v-8a2 2 0 0 1 2-2Z M16 8V6a2 2 0 0 0-2-2H6a2 2 0 0 0-2 2v8a2 2 0 0 0 2 2h2',
  mail: 'M5 5h14a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2Z m-2 2 9 6 9-6',
  undo: 'M9 14 4 9l5-5 M4 9h11a5 5 0 0 1 0 10h-3',
};

const ROW_OF_TABS = '(max-width: 1179px)';

/** Arrow keys that move between the tabs: down and right forward, up and left back. */
const STEPS: Readonly<Record<string, number>> = {
  ArrowDown: 1,
  ArrowRight: 1,
  ArrowUp: -1,
  ArrowLeft: -1,
};

/**
 * The lists of the Review screen as ARIA tabs: the groups first, then "Other lists". From 1180px they stand in a
 * column of the side panel. Below it they are a row of tabs above the sheet, and the other lists hide behind one
 * "Other" button with a menu, so the row fits without scrolling; on a phone (under 900px) a tab shows its letter or
 * icon and the count, and only the selected one its name; the others say theirs in a bubble. Arrow keys move between the visible tabs while one has
 * focus. The menu is a native popover: it opens above the sheet whatever its ancestors clip, and Esc or a click
 * outside closes it.
 */
@Component({
  selector: 'app-list-nav',
  imports: [Tip],
  template: `
    <div role="tablist" [attr.aria-label]="t().review.nav.lists" aria-orientation="vertical">
      @for (part of parts(); track $index) {
        @if (part.label) {
          <p class="label">{{ part.label }}</p>
        }
        <div class="nav">
          @for (item of part.items; track item.id) {
            <button
              type="button"
              role="tab"
              class="tab"
              [id]="'tab-' + item.id"
              [attr.aria-selected]="item.id === selected()"
              [attr.aria-controls]="panel()"
              [tabIndex]="item.id === selected() ? 0 : -1"
              [appTip]="item.mark ? item.rule : item.name"
              [tipCut]="item.mark ? undefined : '.name'"
              (click)="picked.emit(item.id)"
              (keydown)="onKey($event)"
            >
              <span class="mark" [class]="item.tone ?? ''" aria-hidden="true">
                @if (item.icon) {
                  <svg class="i" viewBox="0 0 24 24"><path [attr.d]="icons[item.icon]" /></svg>
                } @else {
                  {{ item.mark }}
                }
              </span>
              <span class="text">
                <span class="name">{{ item.name }}</span>
              </span>
              @if (item.count > 0 || item.mark || item.id === selected()) {
                <span class="n" [class.quiet]="item.passive || item.count === 0">{{
                  item.count
                }}</span>
              }
            </button>
          }
        </div>
      }
    </div>
    @if (others().length > 0) {
      <div class="other">
        <button
          #otherButton
          type="button"
          class="other-btn"
          [class.is-picked]="pickedOther() !== null"
          aria-haspopup="menu"
          [attr.aria-expanded]="menuOpen()"
          popovertarget="review-other-lists"
          [appTip]="pickedOther()?.name ?? t().review.nav.otherLists"
          [tipCut]="pickedOther() ? '.name' : undefined"
          (keydown)="onButtonKey($event)"
        >
          <span class="mark" aria-hidden="true">
            <svg class="i" viewBox="0 0 24 24">
              <path [attr.d]="pickedOther()?.icon ? icons[pickedOther()!.icon!] : more" />
            </svg>
          </span>
          <span class="name">{{ pickedOther()?.name ?? t().review.nav.other }}</span>
          @if (otherShown(); as n) {
            <span class="n" [class.quiet]="pickedOther()?.passive || n.count === 0">{{
              n.count
            }}</span>
          }
          <span class="caret" aria-hidden="true">▾</span>
        </button>
        <div
          #menu
          id="review-other-lists"
          class="other-menu"
          popover
          role="menu"
          [attr.aria-label]="t().review.nav.otherLists"
          tabindex="-1"
          (toggle)="onToggle($event)"
          (keydown)="onMenuKey($event)"
        >
          @for (item of others(); track item.id) {
            <button
              type="button"
              role="menuitemradio"
              tabindex="-1"
              [attr.aria-checked]="item.id === selected()"
              (click)="pickOther(item.id)"
            >
              <span class="mark" aria-hidden="true">
                <svg class="i" viewBox="0 0 24 24"><path [attr.d]="icons[item.icon!]" /></svg>
              </span>
              <span class="name">{{ item.name }}</span>
              @if (item.count > 0) {
                <span class="n" [class.quiet]="item.passive">{{ item.count }}</span>
              }
            </button>
          }
        </div>
      </div>
    }
  `,
  styles: `
    .label {
      margin: 0;
      padding: 16px 10px 6px;
      color: var(--faint);
      font-size: var(--t-meta);
      font-weight: 500;
    }
    .nav {
      display: flex;
      flex-direction: column;
      gap: 2px;
    }
    .tab {
      display: grid;
      grid-template-columns: 26px minmax(0, 1fr) auto;
      align-items: center;
      column-gap: 10px;
      width: 100%;
      padding: 8px 10px;
      border: 0;
      border-radius: var(--r-m);
      background: none;
      color: var(--muted);
      font: inherit;
      text-align: left;
      cursor: pointer;
    }
    .tab:hover {
      background: var(--nav-active);
    }
    .mark {
      display: grid;
      place-items: center;
      width: 26px;
      height: 26px;
      border-radius: var(--r-s);
      border: 1px solid var(--line-strong);
      background: var(--panel);
      font-size: var(--t-meta);
      font-weight: 500;
    }
    .mark.green {
      border-color: transparent;
      background: var(--plus-soft);
      color: var(--plus);
    }
    .mark.yellow {
      border-color: transparent;
      background: var(--yellow-soft);
      color: var(--yellow);
    }
    .mark.red {
      border-color: transparent;
      background: var(--red-soft);
      color: var(--red);
    }
    .mark svg.i {
      width: 16px;
      height: 16px;
    }
    .text {
      min-width: 0;
    }
    .name {
      display: block;
      color: var(--text);
      font-weight: 500;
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
    .tab[aria-selected='true'] {
      background: var(--panel);
      box-shadow: inset 0 0 0 1px var(--line-strong);
    }
    .tab[aria-selected='true'] .mark {
      border-color: var(--btn);
      background: var(--btn);
      color: #fff;
    }
    .tab[aria-selected='true'] .mark.green {
      border-color: transparent;
      background: var(--plus);
      color: var(--panel);
    }
    .tab[aria-selected='true'] .mark.yellow {
      border-color: transparent;
      background: var(--yellow-fill);
      color: var(--yellow-on);
    }
    .tab[aria-selected='true'] .mark.red {
      border-color: transparent;
      background: var(--red);
      color: var(--panel);
    }
    .tab[aria-selected='true'] .n {
      background: var(--accent-soft);
      color: var(--accent-strong);
    }
    .n.quiet,
    .tab[aria-selected='true'] .n.quiet {
      background: none;
      color: var(--muted);
    }
    .other {
      display: none;
    }
    .other-btn {
      display: inline-flex;
      align-items: center;
      gap: 10px;
      max-width: 100%;
      padding: 4px 10px 4px 4px;
      border: 1px solid var(--line);
      border-radius: var(--r-m);
      background: var(--panel);
      color: var(--text);
      font: inherit;
      font-weight: 500;
      white-space: nowrap;
      cursor: pointer;
    }
    .other-btn > * {
      flex: none;
    }
    .other-btn.is-picked {
      border-color: var(--accent-line);
      box-shadow: inset 0 0 0 1px var(--accent-line);
    }
    .other-btn .mark {
      color: var(--muted);
    }
    .other-btn .name {
      min-width: 0;
      overflow: hidden;
      text-overflow: ellipsis;
    }
    .other-btn.is-picked .name {
      flex: 0 1 auto;
    }
    .caret {
      color: var(--muted);
      font-size: var(--t-meta);
    }
    .other-menu {
      position: fixed;
      inset: auto;
      margin: 0;
      min-width: 220px;
      padding: 4px;
      border: 1px solid var(--line-strong);
      border-radius: var(--r-l);
      background: var(--panel);
      color: var(--text);
      box-shadow: var(--float);
    }
    .other-menu:popover-open {
      display: grid;
    }
    .other-menu button {
      display: grid;
      grid-template-columns: 22px minmax(0, 1fr) auto;
      align-items: center;
      column-gap: 8px;
      padding: 6px 8px;
      border: 0;
      border-radius: var(--r-m);
      background: none;
      color: var(--text);
      font: inherit;
      text-align: left;
      cursor: pointer;
    }
    .other-menu button:hover,
    .other-menu button:focus-visible {
      background: var(--panel-2);
    }
    .other-menu button:focus-visible {
      outline: 2px solid var(--accent);
      outline-offset: -2px;
    }
    .other-menu button[aria-checked='true'] {
      background: var(--accent-soft);
    }
    .other-menu .mark {
      width: 22px;
      height: 22px;
      border: 0;
      background: none;
    }
    /* The row of tabs keeps its height while the lists load, so the sheet under it does not move. */
    @media (max-width: 1179px) {
      :host {
        display: flex;
        align-items: center;
        gap: 6px;
        min-height: 40px;
      }
      [role='tablist'] {
        display: flex;
        flex: none;
        padding: 2px;
      }
      .label,
      .label + .nav {
        display: none;
      }
      .nav {
        flex-direction: row;
        gap: 6px;
      }
      .tab {
        flex: none;
        width: auto;
        grid-template-columns: auto auto auto;
        padding: 4px 10px 4px 4px;
        border: 1px solid var(--line);
        background: var(--panel);
        white-space: nowrap;
      }
      .other {
        display: block;
        flex: 1 1 auto;
        min-width: 0;
      }
    }
    @media (max-width: 899px) {
      :host,
      .nav {
        gap: 4px;
      }
      :host {
        min-height: 44px;
      }
      .tab {
        min-height: 40px;
        column-gap: 4px;
        padding: 4px 6px 4px 4px;
      }
      .text {
        display: contents;
      }
      .tab:not([aria-selected='true']) .name,
      .other-btn:not(.is-picked) .name {
        position: absolute;
        width: 1px;
        height: 1px;
        overflow: hidden;
        clip: rect(0 0 0 0);
        white-space: nowrap;
      }
      .other-btn {
        min-height: 40px;
        gap: 4px;
        padding: 4px 6px 4px 4px;
      }
    }
    @media (prefers-reduced-motion: no-preference) {
      .tab {
        transition: background-color 140ms var(--ease);
      }
    }
  `,
})
export class ListNav {
  protected readonly t = inject(I18n).t;
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  /** Groups (with `mark`) first, then the other lists. */
  readonly items = input.required<readonly ListNavItem[]>();
  readonly selected = input.required<string>();
  /** The id of the panel the tabs control. */
  readonly panel = input('review-panel');
  readonly picked = output<string>();

  protected readonly icons = ICONS;
  protected readonly more = MORE;
  protected readonly menuOpen = signal(false);
  private readonly menu = viewChild<ElementRef<HTMLElement>>('menu');
  private readonly otherButton = viewChild<ElementRef<HTMLButtonElement>>('otherButton');

  protected readonly others = computed(() => this.items().filter((item) => !item.mark));
  protected readonly otherCount = computed(() =>
    this.others().reduce((sum, item) => sum + (item.passive ? 0 : item.count), 0),
  );
  /** The other list that is open, shown on the button instead of "Other"; `null` while a group is. */
  protected readonly pickedOther = computed(
    () => this.others().find((item) => item.id === this.selected()) ?? null,
  );
  /** The count on the "Other" button: of the open other list, a quiet zero included, or what waits in all of them; none for a zero. */
  protected readonly otherShown = computed(() => {
    const picked = this.pickedOther();
    if (picked) return { count: picked.count };
    const waiting = this.otherCount();
    return waiting > 0 ? { count: waiting } : null;
  });

  protected readonly parts = computed(() => {
    const groups = this.items().filter((item) => item.mark);
    const others = this.items().filter((item) => !item.mark);
    return [
      { label: null, items: groups },
      ...(others.length > 0 ? [{ label: this.t().review.nav.otherLists, items: others }] : []),
    ].filter((part) => part.items.length > 0);
  });

  protected onKey(event: KeyboardEvent): void {
    const step = STEPS[event.key] ?? 0;
    if (step === 0) return;
    event.preventDefault();
    event.stopPropagation();
    const ordered = this.rowOfTabs()
      ? this.parts()[0].items
      : this.parts().flatMap((part) => part.items);
    const at = ordered.findIndex((item) => item.id === this.selected());
    const next = ordered[(at + step + ordered.length) % ordered.length];
    this.picked.emit(next.id);
    queueMicrotask(() =>
      this.host.nativeElement.querySelector<HTMLElement>(`#tab-${CSS.escape(next.id)}`)?.focus(),
    );
  }

  protected onButtonKey(event: KeyboardEvent): void {
    if (event.key !== 'ArrowDown' || this.menuOpen()) return;
    event.preventDefault();
    this.menu()?.nativeElement.showPopover();
  }

  /** Places the menu under its button when it opens and gives the focus back to the button when it closes. */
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
   * Up, down, Home and End move through the menu, Enter and space pick, Tab closes it and goes on from its button; the
   * keys never reach the list keys of the page.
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
      this.leaveMenu();
    }
    event.stopPropagation();
  }

  protected pickOther(id: string): void {
    this.picked.emit(id);
    this.leaveMenu();
  }

  /**
   * Closes the menu with the focus on its button. Hiding the menu hands the focus back inside `hidePopover`; the bubble
   * the button opens on focus would be shown while the menu is still hiding, which the browser refuses. So the button
   * does not hear that focus.
   */
  private leaveMenu(): void {
    const button = this.otherButton()?.nativeElement;
    const hearNothing = (event: Event) => event.stopImmediatePropagation();
    button?.addEventListener('focusin', hearNothing, { capture: true });
    try {
      button?.focus();
      this.menu()?.nativeElement.hidePopover();
    } finally {
      button?.removeEventListener('focusin', hearNothing, { capture: true });
    }
  }

  private menuItems(): HTMLElement[] {
    return [
      ...(this.menu()?.nativeElement.querySelectorAll<HTMLElement>('[role=menuitemradio]') ?? []),
    ];
  }

  /** Below 1180px only the groups are tabs; the other lists are in the menu. */
  private rowOfTabs(): boolean {
    return typeof matchMedia === 'function' && matchMedia(ROW_OF_TABS).matches;
  }
}
