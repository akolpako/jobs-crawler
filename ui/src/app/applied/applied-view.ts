import { Application, ApplicationPage, ApplicationStatus } from '../api/application';
import { Metric } from '../shared/metrics/metrics';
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

/** `today`, `yesterday`, `5 days ago`. */
export function ago(w: Words, iso: string, today: string): string {
  const days = daysBetween(iso, today);
  if (days <= 0) return w.today;
  return days === 1 ? w.yesterday : w.daysAgo(days);
}

/** The last thing that happened: the note of the last event, its status without one, `Sent` without events. */
export function lastActivity(
  { w, f }: { w: Words; f: Formats },
  application: Application,
  today: string,
): { what: string; when: string } {
  const last = application.events.at(-1);
  const what = last ? (last.note ?? (last.status ? w.statuses[last.status] : '')) : w.sent;
  const quiet = application.quietDays;
  const days = quiet !== null && quiet > 0 ? ` · ${w.quietDays(quiet)}` : '';
  return { what, when: appliedDay(f, last?.at ?? application.appliedAt, today) + days };
}

/** The four numbers over every application, from the answer of the list. */
export function appliedMetrics(w: Words, f: Formats, found: ApplicationPage): Metric[] {
  const m = w.metrics;
  const n = found.metrics.statuses;
  const offers = n.offer;
  const closed = (
    [
      [n.rejected, m.rejected],
      [n.withdrawn, m.withdrawn],
      [n.no_response, m.noResponse],
    ] as const
  )
    .filter(([count]) => count > 0)
    .map(([count, words]) => words(f.number(count)))
    .join(', ');
  return [
    {
      label: m.sent,
      value: found.counts.all,
      context: m.thisMonth(f.number(found.metrics.sentThisMonth)),
    },
    { label: m.waiting, value: n.applied },
    {
      label: m.interviews,
      value: n.interview,
      ...(offers > 0 ? { context: m.andOffers(offers) } : {}),
    },
    {
      label: m.closed,
      value: n.rejected + n.withdrawn + n.no_response,
      ...(closed ? { context: closed } : {}),
    },
  ];
}

/** The empty state of a segment, or of a search that found nothing. */
export function emptyText(
  w: Words,
  segment: string,
  q: string | null,
): { title: string; text: string } {
  const e = w.empty;
  if (q) return { title: e.noMatchTitle(q), text: e.noMatchText };
  switch (segment) {
    case 'follow_up':
      return { title: e.followUpTitle, text: e.followUpText };
    case 'closed':
      return { title: e.closedTitle, text: e.closedText };
    default:
      return { title: e.openTitle, text: e.openText };
  }
}
