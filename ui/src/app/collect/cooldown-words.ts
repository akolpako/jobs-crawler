import { SourceConfig } from '../api/source';

const AT = new Intl.DateTimeFormat('en-GB', { dateStyle: 'medium', timeStyle: 'short' });
const TIME = new Intl.DateTimeFormat('en-GB', {
  hour: '2-digit',
  minute: '2-digit',
  hourCycle: 'h23',
});

/** `blocked 2× in a row` when blocks hold the source's next run; `null` when the interval or nothing does. */
export function blockedWords(source: SourceConfig): string | null {
  if (source.nextRunReason !== 'blocked' || source.blockedInARow === null) return null;
  return `blocked ${source.blockedInARow}× in a row`;
}

/** A moment of a source's next run: the time alone on the day of `now` (`18:00`), else day and time. */
export function timeWords(at: Date, now: Date): string {
  return at.toDateString() === now.toDateString() ? TIME.format(at) : AT.format(at);
}
