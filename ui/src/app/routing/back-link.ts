import { inject } from '@angular/core';
import { Router, UrlTree } from '@angular/router';

/** Where the back link of a page leads and what it is called. */
export interface BackLink {
  readonly url: UrlTree;
  /** The screen of that address: `Review`, `Evaluate`. */
  readonly screen: string;
}

const SCREENS: Readonly<Record<string, string>> = {
  digest: 'Digest',
  collect: 'Collect',
  evaluate: 'Evaluate',
  review: 'Review',
  prepare: 'Prepare',
  applied: 'Applied',
  companies: 'Companies',
  settings: 'Settings',
};

/**
 * The screen the app came to this page from, with its query, so the list opens as it was left; Review when the page
 * was opened from outside the app or from a screen without a list. Read when the page is created, so moving to
 * another vacancy or opening Compare on the page keeps the link to the list. Created in an injection context.
 */
export function injectBackLink(): BackLink {
  const router = inject(Router);
  const previous = router.currentNavigation()?.previousNavigation?.finalUrl;
  const segment = previous?.root.children['primary']?.segments[0]?.path;
  const screen = segment === undefined ? undefined : SCREENS[segment];
  if (previous && screen) return { url: previous, screen };
  return { url: router.parseUrl('/review'), screen: 'Review' };
}
