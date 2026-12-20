import { RunPause } from '../api/run';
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

/** Why a paused source was not started and from when it can be, for the message after a start and the list of runs. */
export function pauseWords(
  { w, f }: { readonly w: Catalog['collect']; readonly f: Formats },
  name: string,
  pause: RunPause,
  now: Date,
): string {
  const from = timeWords(f, new Date(pause.allowedFrom), now);
  switch (pause.reason) {
    case 'interval':
      return w.pause.interval(name, lengthWords(w, pause.minIntervalMinutes), from);
    case 'blocked':
      return w.pause.blocked(name, from);
  }
}

/** The minimum time between two runs in words: whole hours when it has them, else minutes. */
export function lengthWords(w: Catalog['collect'], minutes: number): string {
  return minutes % 60 === 0 ? w.pause.hours(minutes / 60) : w.pause.minutes(minutes);
}
