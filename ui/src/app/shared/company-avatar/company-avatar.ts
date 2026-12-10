import { Component, computed, input, linkedSignal } from '@angular/core';

/** Dropped from the name before the initials are taken, when the page gives none from the settings. */
export const LEGAL_SUFFIXES: readonly string[] = ['AG', 'SA', 'GmbH', 'Ltd', 'Inc'];

/** Initials of the first two words, legal suffixes left out; `?` for a hidden employer. */
export function initials(name: string | null, suffixes: readonly string[]): string {
  const words = (name ?? '')
    .split(/\s+/)
    .filter(
      (word) =>
        word !== '' && !suffixes.some((suffix) => suffix.toLowerCase() === word.toLowerCase()),
    );
  if (words.length === 0) return '?';
  return words
    .slice(0, 2)
    .map((word) => word.charAt(0))
    .join('')
    .toUpperCase();
}

/**
 * The company's logo, or the initials of its name when it has none or the picture does not load. The initials are
 * grey and the same for every company.
 * The logo stands on a white plate with a thin edge in both themes: a dark mark on a transparent ground stays
 * visible on the dark theme.
 */
@Component({
  selector: 'app-company-avatar',
  template: `@if (showLogo()) {
      <span
        class="avatar logo"
        [style.width.px]="size()"
        [style.height.px]="size()"
        aria-hidden="true"
        ><img [src]="logo()" alt="" loading="lazy" (error)="failed.set(true)"
      /></span>
    } @else {
      <span
        class="avatar letters"
        [class.large]="size() === 48"
        [style.width.px]="size()"
        [style.height.px]="size()"
        aria-hidden="true"
        >{{ letters() }}</span
      >
    }`,
  styles: `
    :host {
      display: inline-flex;
      flex: none;
      vertical-align: middle;
    }
    .avatar {
      display: grid;
      place-items: center;
      border-radius: var(--r-m);
    }
    .letters {
      background: var(--panel-2);
      color: var(--muted);
      font-size: var(--t-meta);
      font-weight: 500;
      box-shadow: inset 0 0 0 1px var(--line);
    }
    .letters.large {
      font-size: var(--t-head);
    }
    /* On a selected row the ground is the panel, so the avatar stays apart from the tint. */
    :host-context(.is-current) .letters {
      background: var(--panel);
    }
    .logo {
      overflow: hidden;
      background: #ffffff;
      outline: 1px solid var(--line);
      outline-offset: -1px;
    }
    .logo img {
      display: block;
      width: 100%;
      height: 100%;
      object-fit: contain;
    }
  `,
})
export class CompanyAvatar {
  /** `null` for a hidden employer. */
  readonly name = input.required<string | null>();
  readonly size = input<28 | 36 | 48>(36);
  readonly suffixes = input<readonly string[]>(LEGAL_SUFFIXES);
  /** The address of the company's logo; `null` when it has none. */
  readonly logo = input<string | null>(null);

  /** The picture did not load; a new address tries again. */
  protected readonly failed = linkedSignal({ source: this.logo, computation: () => false });
  protected readonly showLogo = computed(() => this.logo() !== null && !this.failed());
  protected readonly letters = computed(() => initials(this.name(), this.suffixes()));
}
