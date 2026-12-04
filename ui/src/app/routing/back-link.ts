import { inject } from '@angular/core';
import { Router, UrlTree } from '@angular/router';
import { Catalog } from '../i18n/en';
import { I18n } from '../i18n/i18n';

/** Where the back link of a page leads and what it is called. */
export interface BackLink {
  readonly url: UrlTree;
  /** The screen of that address in the language of the interface, which it follows: `Review`, `Evaluate`. */
  readonly screen: string;
}

type Screen = keyof Catalog['screens'];

function isScreen(segment: string | undefined, screens: Catalog['screens']): segment is Screen {
  return segment !== undefined && Object.hasOwn(screens, segment);
}

/**
 * The screen the app came to this page from, with its query, so the list opens as it was left; Review when the page
 * was opened from outside the app or from a screen without a list. Read when the page is created, so moving to
 * another vacancy or opening Compare on the page keeps the link to the list. Created in an injection context.
 */
export function injectBackLink(): BackLink {
  const router = inject(Router);
  const t = inject(I18n).t;
  const previous = router.currentNavigation()?.previousNavigation?.finalUrl;
  const segment = previous?.root.children['primary']?.segments[0]?.path;
  const screen: Screen = previous && isScreen(segment, t().screens) ? segment : 'review';
  const url = previous && screen === segment ? previous : router.parseUrl('/review');
  return {
    url,
    get screen() {
      return t().screens[screen];
    },
  };
}
