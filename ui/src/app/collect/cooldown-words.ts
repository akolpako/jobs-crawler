import { SourceConfig } from '../api/source';
import type { Catalog } from '../i18n/en';
import { Formats } from '../i18n/i18n';

/** `blocked 2× in a row` when blocks hold the source's next run; `null` when the interval or nothing does. */
export function blockedWords(w: Catalog['collect'], source: SourceConfig): string | null {
  if (source.nextRunReason !== 'blocked' || source.blockedInARow === null) return null;
  return w.blocked(source.blockedInARow);
}

/** A moment of a source's next run: the time alone on the day of `now` (`18:00`), else day and time. */
export function timeWords(f: Formats, at: Date, now: Date): string {
  return at.toDateString() === now.toDateString() ? f.time(at) : f.dateTime(at);
}
