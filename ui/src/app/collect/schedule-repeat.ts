/** The usual schedules that build their cron themselves; `custom` is any other cron, written by hand. */
export type RepeatKind = 'daily' | 'weekdays' | 'hours' | 'custom';

/** Hours between runs of `hours`: divisors of 24, so the runs fall on the same hours every day. */
export const EVERY_HOURS: readonly number[] = [1, 2, 3, 4, 6, 8, 12];

export interface Repeat {
  readonly kind: RepeatKind;
  /** `HH:MM` of `daily` and `weekdays`; `06:00` for the other kinds, as the start of a switch to them. */
  readonly at: string;
  /** One of {@link EVERY_HOURS} for `hours`; 6 for the other kinds. */
  readonly every: number;
  /** The cron as it is; the cron of `custom`. */
  readonly cron: string;
}

const DEFAULT_AT = '06:00';
const DEFAULT_EVERY = 6;

/** The choice a saved cron fits; one that fits none is `custom`. */
export function readRepeat(cron: string): Repeat {
  const trimmed = cron.trim();
  const timed = /^0 (\d{1,2}) (\d{1,2}) \* \* (\*|\?|MON-FRI)$/.exec(trimmed);
  if (timed && Number(timed[1]) < 60 && Number(timed[2]) < 24) {
    return {
      kind: timed[3] === 'MON-FRI' ? 'weekdays' : 'daily',
      at: `${pad(Number(timed[2]))}:${pad(Number(timed[1]))}`,
      every: DEFAULT_EVERY,
      cron: trimmed,
    };
  }
  const hourly = /^0 0 \*\/(\d{1,2}) \* \* [*?]$/.exec(trimmed);
  if (hourly && EVERY_HOURS.includes(Number(hourly[1]))) {
    return { kind: 'hours', at: DEFAULT_AT, every: Number(hourly[1]), cron: trimmed };
  }
  return { kind: 'custom', at: DEFAULT_AT, every: DEFAULT_EVERY, cron: trimmed };
}

/** The Spring cron of a choice, six fields with seconds first; empty while a time of the day is not given. */
export function repeatCron(repeat: Repeat): string {
  const timed = repeat.kind === 'daily' || repeat.kind === 'weekdays';
  if (timed && !/^\d{2}:\d{2}$/.test(repeat.at)) return '';
  const [hour, minute] = repeat.at.split(':').map(Number);
  switch (repeat.kind) {
    case 'daily':
      return `0 ${minute} ${hour} * * *`;
    case 'weekdays':
      return `0 ${minute} ${hour} * * MON-FRI`;
    case 'hours':
      return `0 0 */${repeat.every} * * *`;
    case 'custom':
      return repeat.cron.trim();
  }
}

export function pad(n: number): string {
  return String(n).padStart(2, '0');
}
