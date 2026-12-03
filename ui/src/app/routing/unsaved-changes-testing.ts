import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, RouterStateSnapshot } from '@angular/router';
import { Confirmation } from '../shared/confirm/confirmation';
import { discardUnsavedChanges, HasUnsavedChanges } from './unsaved-changes';

/**
 * Leaves the page through its route guard and answers the question with Cancel; the title of the question the user
 * saw, or `null` when leaving asked nothing.
 */
export function questionOnLeaving(page: HasUnsavedChanges): string | null {
  TestBed.runInInjectionContext(() =>
    discardUnsavedChanges(
      page,
      {} as ActivatedRouteSnapshot,
      {} as RouterStateSnapshot,
      {} as RouterStateSnapshot,
    ),
  );
  const confirmation = TestBed.inject(Confirmation);
  const question = confirmation.question()?.title ?? null;
  confirmation.answer(false);
  return question;
}
