import { KeyHint } from '../shared/key-hints/key-hints';
import { ignoredKey } from '../shared/keys';
import type { Catalog } from '../i18n/en';

/** What a key asks of a list with a current row. */
export type ListAction =
  { readonly kind: 'select'; readonly id: string } | { readonly kind: 'open'; readonly id: string };

/** The key hints of a list of vacancies in the words of the catalog. */
export function vacancyKeys(w: Catalog['evaluate']['keys']): readonly KeyHint[] {
  return [
    { keys: ['j', 'k'], label: w.move },
    { keys: ['o'], label: w.open },
  ];
}
export function runKeys(w: Catalog['evaluate']['keys']): readonly KeyHint[] {
  return [{ keys: ['j', 'k'], label: w.move }];
}

/**
 * The current row of a list: the selected one when the list has it, else the first; `null` for an empty list. So a
 * selection from the query that is not on this page falls back to the top.
 */
export function currentOf(ids: readonly string[], selected: string | null): string | null {
  return selected !== null && ids.includes(selected) ? selected : (ids[0] ?? null);
}

/**
 * `j` and `k` select the next and the previous row, stopping at the ends; `o` opens the current one when `open` is
 * allowed. `null` when the key is not one of these, the list is empty or the key belongs to a field.
 */
export function listAction(
  event: KeyboardEvent,
  ids: readonly string[],
  current: string | null,
  open: boolean,
): ListAction | null {
  if (ignoredKey(event) || current === null) return null;
  const at = ids.indexOf(current);
  switch (event.key) {
    case 'j':
      return { kind: 'select', id: ids[Math.min(at + 1, ids.length - 1)] };
    case 'k':
      return { kind: 'select', id: ids[Math.max(at - 1, 0)] };
    case 'o':
      return open ? { kind: 'open', id: current } : null;
    default:
      return null;
  }
}
