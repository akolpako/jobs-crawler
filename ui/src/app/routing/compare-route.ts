import { Location } from '@angular/common';
import { inject } from '@angular/core';
import { Router } from '@angular/router';

/**
 * The pair of Compare lives in the query (`?compare=<otherId>`), so Back in the browser closes it. Opening adds an
 * entry to the history; closing goes back when this page opened it, and otherwise drops the parameter in place, so a
 * link that opened Compare does not leave the app on Close. Created in an injection context.
 */
export function injectCompareRoute() {
  const router = inject(Router);
  const location = inject(Location);
  let opened = false;
  return {
    open(otherId: string): void {
      opened = true;
      void router.navigate([], {
        queryParams: { compare: otherId },
        queryParamsHandling: 'merge',
      });
    },
    close(): void {
      if (opened) {
        opened = false;
        location.back();
        return;
      }
      void router.navigate([], {
        queryParams: { compare: null },
        queryParamsHandling: 'merge',
        replaceUrl: true,
      });
    },
  };
}
