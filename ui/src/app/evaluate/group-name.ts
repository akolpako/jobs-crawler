import type { Catalog } from '../i18n/en';

/** `Green`, or `Watch list` for the watch group; an old group key reads as `Group A`. */
export function groupName(t: Catalog, key: string): string {
  return t.review.lists[key] ?? t.review.group(key);
}
