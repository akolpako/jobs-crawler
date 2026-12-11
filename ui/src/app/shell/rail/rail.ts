import { Component, computed, inject, input } from '@angular/core';
import { NgTemplateOutlet } from '@angular/common';
import { RouterLink } from '@angular/router';
import { Tip } from '../../shared/tip/tip';
import { I18n } from '../../i18n/i18n';

export type RailIcon = 'digest' | 'companies' | 'settings';

export interface RailItem {
  readonly id: string;
  readonly label: string;
  readonly link: string;
  readonly icon: RailIcon;
  /** Placed at the bottom of the rail. */
  readonly bottom?: boolean;
  /** How much waits for the user there; a badge on the icon unless zero. */
  readonly count?: number;
  /** The count in words, such as "4 wait for you: 4 places"; shown after the label in the tooltip. */
  readonly countWords?: string;
}

/**
 * The app's column of icons; the current item is a raised tile with a bar on the left. A count on an icon says how
 * much waits for the user there.
 */
@Component({
  selector: 'app-rail',
  imports: [Tip, RouterLink, NgTemplateOutlet],
  template: `
    <a class="logo" [routerLink]="home()" [attr.aria-label]="t().shell.home">
      <svg class="mark" viewBox="0 0 32 32" aria-hidden="true">
        <path d="M16 0V11" stroke-width="1.4" stroke-linecap="butt" />
        <path
          d="M13 15.5L9.5 12L8 7.5M12.5 17.5L8 16L5 12.5M12.5 20L8 21L5.5 25M13.5 22L11 25.5L10.5 29M19 15.5L22.5 12L24 7.5M19.5 17.5L24 16L27 12.5M19.5 20L24 21L26.5 25M18.5 22L21 25.5L21.5 29"
          stroke-width="1.9"
        />
        <circle cx="16" cy="13.2" r="2.6" />
        <ellipse cx="16" cy="19.8" rx="3.9" ry="4.9" />
      </svg>
    </a>
    @for (item of top(); track item.id) {
      <ng-container *ngTemplateOutlet="link; context: { $implicit: item }" />
    }
    <span class="spacer"></span>
    @for (item of bottom(); track item.id) {
      <ng-container *ngTemplateOutlet="link; context: { $implicit: item }" />
    }
    <ng-template #link let-item>
      <a
        [routerLink]="item.link"
        [attr.aria-current]="item.id === current() ? 'page' : null"
        [appTip]="item.count ? item.label + ': ' + item.countWords : item.label"
        tipSilent
      >
        <svg class="i" viewBox="0 0 24 24" aria-hidden="true">
          @switch (item.icon) {
            @case ('digest') {
              <rect x="3" y="3" width="7" height="9" rx="1.5" />
              <rect x="14" y="3" width="7" height="5" rx="1.5" />
              <rect x="14" y="12" width="7" height="9" rx="1.5" />
              <rect x="3" y="16" width="7" height="5" rx="1.5" />
            }
            @case ('companies') {
              <path d="M3 21h18M5 21V7l7-4 7 4v14M9 9h1M14 9h1M9 13h1M14 13h1M9 17h1M14 17h1" />
            }
            @default {
              <path d="M4 6h10M18 6h2M4 12h4M12 12h8M4 18h12M20 18h0" />
              <circle cx="16" cy="6" r="2" />
              <circle cx="10" cy="12" r="2" />
              <circle cx="18" cy="18" r="2" />
            }
          }
        </svg>
        <span class="sr-only">{{ item.label }}{{ item.count ? ', ' + item.countWords : '' }}</span>
        @if (item.count) {
          <span class="rail-n" aria-hidden="true">{{ item.count }}</span>
        }
      </a>
    </ng-template>
  `,
  host: { role: 'navigation', '[attr.aria-label]': 't().shell.main' },
  styles: `
    :host {
      position: sticky;
      top: 0;
      height: 100vh;
      display: flex;
      flex-direction: column;
      align-items: center;
      gap: 6px;
      padding: 14px 0;
      background: var(--rail);
      border-right: 1px solid var(--line);
    }
    a {
      position: relative;
      display: grid;
      place-items: center;
      width: 40px;
      height: 40px;
      border-radius: var(--r-m);
      color: var(--muted);
    }
    a:hover {
      background: var(--rail-hover);
      color: var(--text);
    }
    a[aria-current] {
      background: var(--panel);
      color: var(--accent);
      box-shadow: inset 0 0 0 1px var(--line-strong);
    }
    .rail-n {
      position: absolute;
      top: -3px;
      right: -5px;
      min-width: 20px;
      height: 20px;
      padding: 0 4px;
      border: 2px solid var(--rail);
      border-radius: var(--r-s);
      background: var(--btn);
      color: #fff;
      font-family: var(--font-num);
      font-size: var(--t-meta);
      font-weight: 500;
      line-height: 16px;
      text-align: center;
      font-variant-numeric: tabular-nums;
    }
    .logo {
      width: 34px;
      height: 34px;
      margin-bottom: 12px;
      overflow: hidden;
      background: var(--btn);
      color: #fff;
    }
    .mark {
      width: 34px;
      height: 34px;
      fill: none;
      stroke: currentColor;
      stroke-linecap: round;
      stroke-linejoin: round;
    }
    .mark circle,
    .mark ellipse {
      fill: currentColor;
      stroke: none;
    }
    .logo:hover {
      background: var(--btn-hover);
      color: #fff;
    }
    .spacer {
      flex: 1;
    }
    @media (max-width: 899px) {
      :host {
        position: static;
        height: auto;
        flex-direction: row;
        justify-content: center;
        gap: 14px;
        padding: 8px;
        border-right: 0;
        border-bottom: 1px solid var(--line-strong);
      }
      .logo,
      .spacer {
        display: none;
      }
    }
  `,
})
export class Rail {
  protected readonly t = inject(I18n).t;
  readonly items = input.required<readonly RailItem[]>();
  /** Id of the current item; `null` on a screen of the strip. */
  readonly current = input<string | null>(null);
  /** Where the logo leads. */
  readonly home = input('/');

  protected readonly top = computed(() => this.items().filter((item) => !item.bottom));
  protected readonly bottom = computed(() => this.items().filter((item) => item.bottom));
}
