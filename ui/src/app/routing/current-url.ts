import { inject, Signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router } from '@angular/router';
import { filter, map } from 'rxjs';

/** The URL of the router as a signal, path segments only. */
export function injectPath(): Signal<string[]> {
  const router = inject(Router);
  const segments = () =>
    router.url
      .split(/[?#]/)[0]
      .split('/')
      .filter((part) => part !== '');
  return toSignal(
    router.events.pipe(
      filter((event) => event instanceof NavigationEnd),
      map(segments),
    ),
    { initialValue: segments() },
  );
}
