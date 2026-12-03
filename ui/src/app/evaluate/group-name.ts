import { BANDS } from '../api/criteria';
import { WATCH_LIST } from '../api/review';

/** `Green`, or `Watch list` for the watch group; an old group key reads as `Group A`. */
export function groupName(key: string): string {
  if (key === WATCH_LIST) return 'Watch list';
  return (BANDS as readonly string[]).includes(key)
    ? key.charAt(0).toUpperCase() + key.slice(1)
    : `Group ${key}`;
}
