import { computed, DestroyRef, DOCUMENT, inject, Signal } from '@angular/core';
import { CanDeactivateFn } from '@angular/router';
import { Catalog, en } from '../i18n/en';
import { I18n } from '../i18n/i18n';
import { Confirmation } from '../shared/confirm/confirmation';
import { Question } from '../shared/confirm/question';

/** A page whose drafts live in its signals and are gone when the page closes. */
export interface HasUnsavedChanges {
  /** How many changes differ from what is saved; 0 when the draft is as saved. */
  readonly unsavedChanges: Signal<number>;
}

export function discardQuestion(count: number, words: Catalog['unsaved'] = en.unsaved): Question {
  return {
    title: words.title(count),
    text: words.text,
    confirm: words.confirm,
    cancel: words.stay,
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
  return count === 0 || inject(Confirmation).ask(discardQuestion(count, inject(I18n).t().unsaved));
};
