import { computed, linkedSignal, Signal } from '@angular/core';

/**
 * `true` from the first time `answered` is: the blocks of a view show together once the reads that set their heights
 * have answered, and stay while a later read goes, so nothing on the page moves.
 */
export function shownOnce(answered: () => boolean): Signal<boolean> {
  const now = computed(answered);
  return linkedSignal<boolean, boolean>({
    source: now,
    computation: (value, previous) => value || (previous?.value ?? false),
  });
}
