import { Component, input } from '@angular/core';
import { Tip } from '../tip/tip';

/**
 * The site of a posting as its adapter declares it: a letter on its colour, the name in its bubble and for screen
 * readers. The letter is drawn by CSS, so the colour of a site is not held to a contrast it was not chosen for; the
 * name says the same in words. A site without an adapter shows a grey `?`.
 */
@Component({
  selector: 'app-site-badge',
  imports: [Tip],
  template: `<span
      class="badge"
      [attr.data-letter]="letter() ?? '?'"
      [style.--site]="color() ?? null"
      [appTip]="name()"
      tipSilent
      aria-hidden="true"
    ></span
    ><span class="sr-only">{{ name() }}</span>`,
  styles: `
    :host {
      display: inline-flex;
      flex: none;
    }
    .badge {
      display: inline-grid;
      place-items: center;
      width: 20px;
      height: 20px;
      border-radius: var(--r-s);
      background: var(--site, var(--faint));
    }
    .badge::before {
      content: attr(data-letter);
      color: #fff;
      font-size: var(--t-meta);
      font-weight: 500;
      line-height: 1;
    }
  `,
})
export class SiteBadge {
  readonly name = input.required<string>();
  /** `null` for a site without an adapter. */
  readonly letter = input<string | null>(null);
  /** A CSS colour; `null` for a site without an adapter. */
  readonly color = input<string | null>(null);
}
