import { Schedule } from '../api/settings';
import type { Catalog } from '../i18n/en';
import { pad, readRepeat, Repeat } from './schedule-repeat';

export interface ScheduleWords {
  /** Such as `every day at 06:00`, or the cron as it is when it fits none of the usual schedules. */
  readonly runs: string;
  /** Such as `tomorrow 06:00`; `null` when off or a cron of its own. */
  readonly next: string | null;
}

type Words = Catalog['collect']['schedule'];

/** The local weekday (0 is Sunday) and minute of the day of a moment in a time zone. */
interface LocalNow {
  readonly day: number;
  readonly minute: number;
}

/** The schedule in words: the usual schedules are spelled out with the next run, any other cron shown as it is. */
export function scheduleWords(w: Words, schedule: Schedule, now: Date): ScheduleWords {
  const repeat = readRepeat(schedule.cron);
  if (repeat.kind === 'custom') {
    return { runs: w.cron(schedule.cron), next: null };
  }
  const runs = runsWords(w, repeat);
  const local = schedule.enabled ? localNow(now, schedule.zone) : null;
  return { runs, next: local ? nextRun(w, repeat, local) : null };
}

function runsWords(w: Words, repeat: Repeat): string {
  switch (repeat.kind) {
    case 'daily':
      return w.daily(repeat.at);
    case 'weekdays':
      return w.weekdays(repeat.at);
    case 'hours':
      return hoursWords(w, repeat.every);
    case 'custom':
      return w.cron(repeat.cron);
  }
}

function hoursWords(w: Words, every: number): string {
  if (every === 1) return w.everyHour;
  if (every < 6) return w.everyHours(every);
  return w.everyHoursAt(
    every,
    runHours(every)
      .map((hour) => `${pad(hour)}:00`)
      .join(', '),
  );
}

function runHours(every: number): number[] {
  return Array.from({ length: 24 / every }, (_, i) => i * every);
}

function nextRun(w: Words, repeat: Repeat, now: LocalNow): string {
  if (repeat.kind === 'hours') {
    const hour = runHours(repeat.every).find((h) => h * 60 > now.minute);
    return hour === undefined
      ? w.nextAt(w.tomorrow, '00:00')
      : w.nextAt(w.today, `${pad(hour)}:00`);
  }
  const [hour, minute] = repeat.at.split(':').map(Number);
  const laterToday = now.minute < hour * 60 + minute;
  const days = repeat.kind === 'weekdays' ? daysToWeekday(now.day, laterToday) : laterToday ? 0 : 1;
  return w.nextAt(dayWords(w, days, now.day), repeat.at);
}

function daysToWeekday(day: number, laterToday: boolean): number {
  const isWeekday = (offset: number) => [1, 2, 3, 4, 5].includes((day + offset) % 7);
  if (laterToday && isWeekday(0)) return 0;
  let offset = 1;
  while (!isWeekday(offset)) offset++;
  return offset;
}

function dayWords(w: Words, days: number, today: number): string {
  if (days === 0) return w.today;
  if (days === 1) return w.tomorrow;
  return w.days[(today + days) % 7];
}

/** `null` when the zone is not one the browser knows, such as one half typed. */
function localNow(now: Date, zone: string): LocalNow | null {
  let format: Intl.DateTimeFormat;
  try {
    format = new Intl.DateTimeFormat('en-US', {
      timeZone: zone,
      weekday: 'short',
      hour: '2-digit',
      minute: '2-digit',
      hourCycle: 'h23',
    });
  } catch {
    return null;
  }
  const parts = format.formatToParts(now);
  const part = (type: Intl.DateTimeFormatPartTypes) =>
    parts.find((p) => p.type === type)?.value ?? '';
  const day = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'].indexOf(part('weekday'));
  return { day, minute: Number(part('hour')) * 60 + Number(part('minute')) };
}
