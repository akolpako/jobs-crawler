import {
  Application,
  ApplicationPage,
  ApplicationSegment,
  ApplicationStatus,
} from '../api/application';
import { PillTone } from '../shared/pill/pill';
import type { Catalog } from '../i18n/en';
import { Formats } from '../i18n/i18n';

type Words = Catalog['applied'];

/** The statuses after which only notes are added. */
export const FINAL_STATUSES: readonly ApplicationStatus[] = ['rejected', 'withdrawn'];

/** A quiet tag; violet only for an offer, which waits for the user's answer. */
export function statusPill(w: Words, status: ApplicationStatus): { text: string; tone: PillTone } {
  return { text: w.statuses[status], tone: status === 'offer' ? 'violet' : 'neutral' };
}

/** The tag of a row's status; `null` for Applied, the default, which is not printed. */
export function rowStatusPill(
  w: Words,
  status: ApplicationStatus,
): { text: string; tone: PillTone } | null {
  return status === 'applied' ? null : statusPill(w, status);
}

/** The tag of what the rules of follow-ups suggest; `null` for nothing. */
export function reminderPill(
  w: Words,
  application: Application,
): { text: string; tone: PillTone } | null {
  if (application.reminder === 'follow_up') return { text: w.followUp, tone: 'violet' };
  if (application.reminder === 'no_answer') return { text: w.noAnswer, tone: 'violet' };
  return null;
}

/** `2026-11-06` reads `6 Nov`, with the year when it is not the year of `today`. */
export function appliedDay(f: Formats, iso: string, today: string): string {
  return iso.slice(0, 4) === today.slice(0, 4) ? f.dayMonth(iso) : f.date(iso);
}

/** Whole days from the ISO day `from` to `today`. */
export function daysBetween(from: string, today: string): number {
  return Math.round((Date.parse(today) - Date.parse(from)) / 86_400_000);
}

/** `today` and `yesterday` for themselves, other days as `13 Nov`. */
export function when(w: Words, f: Formats, iso: string, today: string): string {
  const days = daysBetween(iso, today);
  if (days === 0) return w.today;
  return days === 1 ? w.yesterday : appliedDay(f, iso, today);
}

/**
 * What happened after the application, for its row: the note of the last event or its status, its day, and the quiet
 * days while no reminder says them. Both empty when nothing happened and nothing is quiet.
 */
export function lastActivity(
  { w, f }: { w: Words; f: Formats },
  application: Application,
  today: string,
): { what: string; when: string } {
  const last = application.events.at(-1);
  const what = last ? (last.note ?? (last.status ? w.statuses[last.status] : '')) : '';
  const quiet = application.quietDays;
  const parts = [
    last ? when(w, f, last.at, today) : '',
    application.reminder === null && quiet !== null && quiet > 0 ? w.noNewsFor(quiet) : '',
  ];
  return { what, when: parts.filter(Boolean).join(' · ') };
}

/** `Status: n` of each status with applications, in the order given. */
function statusCounts(
  w: Words,
  f: Formats,
  found: ApplicationPage,
  statuses: readonly ApplicationStatus[],
): string | undefined {
  const n = found.metrics.statuses;
  const parts = statuses
    .filter((status) => n[status] > 0)
    .map((status) => `${w.statuses[status]}: ${f.number(n[status])}`);
  return parts.length > 0 ? parts.join(', ') : undefined;
}

/** `To follow up: n` and `No answer after a follow-up: n` of the reminders there are. */
function reminderCounts(w: Words, f: Formats, found: ApplicationPage): string | undefined {
  const parts = (['follow_up', 'no_answer'] as const)
    .filter((kind) => found.reminders[kind] > 0)
    .map((kind) => `${w.reminderCounts[kind]}: ${f.number(found.reminders[kind])}`);
  return parts.length > 0 ? parts.join(', ') : undefined;
}

/**
 * What a segment's count holds, in its bubble: the open and the closed ones by status, Follow up by reminder. All has
 * none: it is the whole list.
 */
export function segmentHints(
  w: Words,
  f: Formats,
  found: ApplicationPage,
): Partial<Record<ApplicationSegment, string>> {
  return {
    open: statusCounts(w, f, found, ['applied', 'interview', 'offer']),
    follow_up: reminderCounts(w, f, found),
    closed: statusCounts(w, f, found, ['rejected', 'withdrawn', 'no_response']),
  };
}

/** The empty state of a segment, or of a search that found nothing; the text only where the rule is not on screen. */
export function emptyText(
  w: Words,
  segment: string,
  q: string | null,
): { title: string; text?: string } {
  const e = w.empty;
  if (q) return { title: e.noMatchTitle(q) };
  switch (segment) {
    case 'follow_up':
      return { title: e.followUpTitle, text: e.followUpText };
    case 'closed':
      return { title: e.closedTitle };
    default:
      return { title: e.openTitle };
  }
}
