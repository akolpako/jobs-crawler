import { afterNextRender, Injector } from '@angular/core';

/**
 * Moves the focus, and the view with it, to what the next render shows: a button that disappears with what it did
 * would leave the focus on the page's body.
 */
export function focusWhenRendered(injector: Injector, find: () => HTMLElement | null): void {
  afterNextRender(() => find()?.focus(), { injector });
}
