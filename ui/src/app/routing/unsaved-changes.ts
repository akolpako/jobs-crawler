import { computed, DestroyRef, DOCUMENT, inject, Signal } from '@angular/core';
import { CanDeactivateFn } from '@angular/router';
import { Confirmation } from '../shared/confirm/confirmation';
import { Question } from '../shared/confirm/question';

/** A page whose drafts live in its signals and are gone when the page closes. */
export interface HasUnsavedChanges {
  /** How many changes differ from what is saved; 0 when the draft is as saved. */
  readonly unsavedChanges: Signal<number>;
}

export function discardQuestion(count: number): Question {
  return {
    title: `Discard ${count} unsaved ${count === 1 ? 'change' : 'changes'}?`,
    text: 'They are lost when you leave the page.',
    confirm: 'Discard',
  };
}

/**
 * The count of a page's unsaved changes. While it is above 0 the browser asks before the tab closes or reloads;
 * leaving by a link asks through {@link discardUnsavedChanges} on the page's route.
 */
export function unsavedChanges(count: () => number): Signal<number> {
  const changes = computed(count);
  const window = inject(DOCUMENT).defaultView;
  if (!window) return changes;
  const warn = (event: BeforeUnloadEvent) => {
    if (changes() > 0) event.preventDefault();
  };
  window.addEventListener('beforeunload', warn);
  inject(DestroyRef).onDestroy(() => window.removeEventListener('beforeunload', warn));
  return changes;
}

/** Leaving a page with unsaved changes asks first; without them it leaves at once. */
export const discardUnsavedChanges: CanDeactivateFn<HasUnsavedChanges> = (page) => {
  const count = page.unsavedChanges();
  return count === 0 || inject(Confirmation).ask(discardQuestion(count));
};
