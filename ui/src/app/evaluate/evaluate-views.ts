import { inject } from '@angular/core';
import { RedirectFunction, Router, UrlTree } from '@angular/router';

export type EvaluateView = 'filtered' | 'rated' | 'waiting' | 'runs';
export const EVALUATE_VIEWS: readonly EvaluateView[] = ['filtered', 'rated', 'waiting', 'runs'];

/**
 * `/evaluate/runs` is the address a person types for `/evaluate?view=runs`, the one the app links to. The other
 * parameters stay; an unknown name opens Evaluate on the view it opens without one.
 */
export const evaluateViewAddress: RedirectFunction = ({
  params,
  queryParams,
  fragment,
}): UrlTree => {
  const view = EVALUATE_VIEWS.find((known) => known === params['view']);
  return inject(Router).createUrlTree(['/evaluate'], {
    queryParams: view ? { ...queryParams, view } : queryParams,
    fragment: fragment ?? undefined,
  });
};
