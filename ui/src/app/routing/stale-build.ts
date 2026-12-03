import { DOCUMENT, inject, InjectionToken } from '@angular/core';
import { NavigationError, Router } from '@angular/router';

/** Loads the page at the URL from the server, the whole app anew. */
export const PAGE_LOAD = new InjectionToken<(url: string) => void>('page load', {
  providedIn: 'root',
  factory: () => {
    const location = inject(DOCUMENT).location;
    return (url) => location.assign(url);
  },
});

/** What Chromium, Firefox and Safari say when a dynamic `import()` cannot load its module. */
const MISSING_CHUNK =
  /Failed to fetch dynamically imported module|error loading dynamically imported module|Importing a module script failed/;

export function isMissingChunk(error: unknown): boolean {
  return error instanceof TypeError && MISSING_CHUNK.test(error.message);
}

/**
 * A tab opened before the server got a new build still asks for the lazy chunks of the old one, which the server no
 * longer has, and the navigation fails. The target is then loaded from the server with the new build. A page just
 * loaded has the chunks of the build the server has: when its first navigation fails too, it stays, so a chunk
 * missing from the new build does not reload in a loop.
 */
export function reloadOnMissingChunk(event: NavigationError): void {
  if (!isMissingChunk(event.error) || !inject(Router).navigated) return;
  inject(PAGE_LOAD)(event.url);
}
