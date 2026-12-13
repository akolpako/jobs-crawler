import { DestroyRef, inject, signal, Signal } from '@angular/core';

/** Under 900px the pane of a list opens under its current row, as on Review. */
export const PHONE_QUERY = '(max-width: 899px)';

/** Whether the window is a phone's, following its changes; call it in an injection context. */
export function phoneWidth(): Signal<boolean> {
  const media = typeof matchMedia === 'function' ? matchMedia(PHONE_QUERY) : null;
  const phone = signal(media?.matches ?? false);
  if (media) {
    const listener = (event: MediaQueryListEvent) => phone.set(event.matches);
    media.addEventListener('change', listener);
    inject(DestroyRef).onDestroy(() => media.removeEventListener('change', listener));
  }
  return phone.asReadonly();
}
