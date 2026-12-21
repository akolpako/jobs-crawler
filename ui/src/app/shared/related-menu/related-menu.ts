import { NgTemplateOutlet } from '@angular/common';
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
import { VacancyLocation } from '../../api/place';
import { DuplicateKind } from '../../api/vacancy';
import { PlaceName } from '../place/place';
import { SiteBadge } from '../site-badge/site-badge';
import { I18n } from '../../i18n/i18n';

/** Where a vacancy of a group stands for the one it is shown from. */
export type SimilarSection = 'this' | 'primary' | 'merged' | 'similar';

/** The tie of a similar posting: a duplicate kind of the server, or merged. */
export type SimilarKind = DuplicateKind | 'merged';

/** One vacancy of a group of similar ones, as the menu lists it. */
export interface SimilarItem {
  readonly id: string;
  readonly site: {
    readonly name: string;
    readonly letter: string | null;
    readonly color: string | null;
  };
  readonly location: VacancyLocation;
  /** Such as `13 Nov`; empty for none. */
  readonly date: string;
  readonly role: string;
  /** The status in words. */
  readonly status: string;
  readonly section: SimilarSection;
  /** Under "Similar": the tie to the group, shown in words of the catalog; `null` elsewhere. */
  readonly kind: SimilarKind | null;
  /** A few words why it is in the group; `null` for none. */
  readonly why: string | null;
}

const SECTIONS: readonly {
  readonly key: SimilarSection;
  readonly title: 'mergedInto' | 'mergedIntoThis' | 'similarSection';
}[] = [
  { key: 'primary', title: 'mergedInto' },
  { key: 'merged', title: 'mergedIntoThis' },
  { key: 'similar', title: 'similarSection' },
];

/**
 * "N similar ▾": the group of a vacancy in a menu, none without similar postings. The vacancy itself is marked
 * "this", then the one it is merged into, those merged into it and the similar ones, each with its site, place, date,
 * status and why. A native popover above everything; `j` / `k` and the arrows move, Enter or a click opens a vacancy
 * (`opened`), Esc closes; Compare… compares with the row focused last (`compared`). The keys never reach the page.
 */
@Component({
  selector: 'app-related-menu',
  imports: [NgTemplateOutlet, PlaceName, SiteBadge],
  template: `
    @if (others() > 0) {
      <button
        #button
        type="button"
        class="btn rel-btn"
        aria-haspopup="menu"
        [attr.aria-expanded]="menuOpen()"
        (click)="open()"
      >
        {{ t().shared.related.similar(others()) }} <span aria-hidden="true">▾</span>
        <kbd aria-hidden="true">{{ key }}</kbd>
      </button>
      <div
        #menu
        class="rel-menu"
        popover
        role="menu"
        [attr.aria-label]="t().shared.related.label"
        tabindex="-1"
        (toggle)="onToggle($event)"
        (keydown)="onKey($event)"
        (focusin)="onFocus($event)"
      >
        @if (current(); as item) {
          <div class="rel-item is-this" role="menuitem" aria-disabled="true">
            <ng-container *ngTemplateOutlet="line; context: { $implicit: item, self: true }" />
          </div>
        }
        @for (section of sections(); track section.key) {
          <div role="group" [attr.aria-label]="section.title">
            <p class="rel-sec" aria-hidden="true">{{ section.title }}</p>
            @for (item of section.items; track item.id) {
              <button
                type="button"
                role="menuitem"
                class="rel-item"
                tabindex="-1"
                [attr.data-id]="item.id"
                (click)="pick(item.id)"
              >
                <ng-container *ngTemplateOutlet="line; context: { $implicit: item, self: false }" />
              </button>
            }
          </div>
        }
        <div class="rel-foot" role="none">
          <button type="button" role="menuitem" class="btn" tabindex="-1" (click)="compare()">
            {{ t().shared.related.compare }}
          </button>
        </div>
      </div>
    }
    <ng-template #line let-item let-self="self">
      <app-site-badge
        [name]="item.site.name"
        [letter]="item.site.letter"
        [color]="item.site.color"
      />
      <span class="rel-main">
        <span class="rel-line"
          ><b><app-place [location]="item.location" /></b><span>{{ item.date }}</span>
          @if (item.kind) {
            <span class="kind" [class.doubtful]="item.kind === 'doubtful'">{{
              kindWord(item.kind)
            }}</span>
          }
        </span>
        <span class="rel-role">{{ item.role }}</span>
        @if (item.why) {
          <span class="why">{{ item.why }}</span>
        }
      </span>
      <span class="rel-st">
        @if (self) {
          <span class="this">{{ t().shared.related.self }}</span>
        }
        {{ item.status }}
      </span>
    </ng-template>
  `,
  styles: `
    :host {
      display: inline-block;
    }
    .rel-btn kbd {
      margin-left: 2px;
    }
    .rel-menu {
      position: fixed;
      inset: auto;
      margin: 0;
      width: min(440px, calc(100vw - 16px));
      max-height: calc(100vh - 16px);
      overflow-y: auto;
      padding: 4px;
      border: 1px solid var(--line-strong);
      border-radius: var(--r-l);
      background: var(--panel);
      box-shadow: var(--float);
      color: var(--text);
    }
    .rel-menu:popover-open {
      display: grid;
    }
    .rel-sec {
      margin: 0;
      padding: 8px 10px 4px;
      color: var(--muted);
      font-size: var(--t-meta);
      font-weight: 500;
    }
    .rel-item {
      display: grid;
      grid-template-columns: 20px minmax(0, 1fr) auto;
      column-gap: 10px;
      align-items: start;
      width: 100%;
      padding: 8px 10px;
      border: 0;
      border-radius: var(--r-m);
      background: none;
      color: var(--text);
      font: inherit;
      font-size: var(--t-body);
      text-align: left;
    }
    button.rel-item {
      cursor: pointer;
    }
    button.rel-item:hover,
    button.rel-item:focus-visible {
      background: var(--panel-2);
      outline: none;
    }
    button.rel-item:focus-visible {
      box-shadow: inset 0 0 0 2px var(--accent);
    }
    .rel-item.is-this {
      background: var(--accent-soft);
    }
    .rel-main {
      min-width: 0;
    }
    .rel-line {
      display: flex;
      flex-wrap: wrap;
      align-items: baseline;
      gap: 2px 8px;
    }
    .rel-line > span {
      color: var(--muted);
      font-size: var(--t-meta);
    }
    .rel-line b {
      font-weight: 500;
    }
    .rel-role {
      display: block;
      overflow: hidden;
      color: var(--muted);
      font-size: var(--t-meta);
      white-space: nowrap;
      text-overflow: ellipsis;
    }
    .why {
      display: block;
      margin-top: 2px;
      color: var(--muted);
      font-size: var(--t-meta);
      line-height: 1.35;
    }
    .rel-st {
      display: flex;
      flex-direction: column;
      align-items: flex-end;
      gap: 2px;
      color: var(--muted);
      font-size: var(--t-meta);
      white-space: nowrap;
    }
    .this {
      padding: 0 6px;
      border-radius: var(--r-s);
      background: var(--btn);
      color: #fff;
      font-size: var(--t-meta);
      font-weight: 500;
      line-height: 18px;
    }
    .rel-line .kind {
      padding: 0 6px;
      border: 1px solid var(--line-strong);
      border-radius: var(--r-s);
      color: var(--muted);
      font-size: var(--t-meta);
      font-weight: 500;
      line-height: 16px;
    }
    .rel-line .kind.doubtful {
      border-style: dashed;
    }
    .rel-foot {
      display: flex;
      justify-content: flex-end;
      margin-top: 4px;
      padding: 8px 6px 4px;
      border-top: 1px solid var(--line);
    }
    @media (hover: none) {
      .rel-btn kbd {
        display: none;
      }
    }
  `,
})
export class RelatedMenu {
  protected readonly t = inject(I18n).t;

  protected kindWord(kind: SimilarKind): string {
    return this.t().shared.related.kinds[kind];
  }
  /** The key that opens the menu on a page; the same in every language. */
  protected readonly key = 'r';
  /** The whole group, the vacancy itself (`section: 'this'`) included. */
  readonly items = input.required<readonly SimilarItem[]>();
  /** The id of a vacancy to open. */
  readonly opened = output<string>();
  /** The id of a vacancy to compare the current one with. */
  readonly compared = output<string>();

  protected readonly menuOpen = signal(false);
  private readonly focused = signal<string | null>(null);
  private readonly button = viewChild<ElementRef<HTMLButtonElement>>('button');
  private readonly menu = viewChild<ElementRef<HTMLElement>>('menu');

  protected readonly current = computed(
    () => this.items().find((item) => item.section === 'this') ?? null,
  );
  protected readonly others = computed(
    () => this.items().filter((item) => item.section !== 'this').length,
  );
  protected readonly sections = computed(() =>
    SECTIONS.map((section) => ({
      key: section.key,
      title: this.t().shared.related[section.title],
      items: this.items().filter((item) => item.section === section.key),
    })).filter((section) => section.items.length > 0),
  );

  /** Opens the menu, as the `r` key of a page does. */
  open(): void {
    const menu = this.menu()?.nativeElement;
    if (!menu || this.menuOpen()) return;
    menu.showPopover?.();
  }

  protected onToggle(event: Event): void {
    const menu = this.menu()?.nativeElement;
    const button = this.button()?.nativeElement;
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
    menu.style.top = `${Math.max(8, Math.min(place.bottom + 4, innerHeight - menu.offsetHeight - 8))}px`;
    menu.style.left = `${Math.max(8, Math.min(place.left, innerWidth - menu.offsetWidth - 8))}px`;
    this.menuItems().at(0)?.focus();
  }

  /** `j`, `k` and the arrows move; Esc is the popover's; no key reaches the page. */
  protected onKey(event: KeyboardEvent): void {
    const items = this.menuItems();
    const at = items.findIndex((item) => item === document.activeElement);
    const step = { j: 1, ArrowDown: 1, k: -1, ArrowUp: -1 }[event.key] ?? 0;
    if (event.key === 'Escape') return;
    event.stopPropagation();
    if (step === 0 || items.length === 0) return;
    event.preventDefault();
    items[(at + step + items.length) % items.length].focus();
  }

  protected onFocus(event: FocusEvent): void {
    const id = (event.target as HTMLElement | null)?.getAttribute?.('data-id');
    if (id) this.focused.set(id);
  }

  protected pick(id: string): void {
    this.menu()?.nativeElement.hidePopover?.();
    this.opened.emit(id);
  }

  /** Compares with the row focused last, or with the first one. */
  protected compare(): void {
    const first = this.items().find((item) => item.section !== 'this');
    const id = this.focused() ?? first?.id;
    this.menu()?.nativeElement.hidePopover?.();
    if (id) this.compared.emit(id);
  }

  private menuItems(): HTMLElement[] {
    return [
      ...(this.menu()?.nativeElement.querySelectorAll<HTMLElement>(
        '[role=menuitem][data-id], .rel-foot [role=menuitem]',
      ) ?? []),
    ];
  }
}
