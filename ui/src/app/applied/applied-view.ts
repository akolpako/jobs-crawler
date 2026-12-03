import { Application, ApplicationPage, ApplicationStatus } from '../api/application';
import { Metric } from '../shared/metrics/metrics';
import { PillTone } from '../shared/pill/pill';

const MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];

export const STATUS_NAMES: Readonly<Record<ApplicationStatus, string>> = {
  applied: 'Applied',
  interview: 'Interview',
  offer: 'Offer',
  rejected: 'Rejected',
  withdrawn: 'Withdrawn',
  no_response: 'No response',
};

/** The statuses after which only notes are added. */
export const FINAL_STATUSES: readonly ApplicationStatus[] = ['rejected', 'withdrawn'];

/** A quiet tag; violet only for an offer, which waits for the user's answer. */
export function statusPill(status: ApplicationStatus): { text: string; tone: PillTone } {
  return { text: STATUS_NAMES[status], tone: status === 'offer' ? 'violet' : 'neutral' };
}

/** The tag of what the rules of follow-ups suggest; `null` for nothing. */
export function reminderPill(application: Application): { text: string; tone: PillTone } | null {
  if (application.reminder === 'follow_up') return { text: 'Follow up', tone: 'violet' };
  if (application.reminder === 'no_answer') return { text: 'No answer', tone: 'violet' };
  return null;
}

/** `2026-11-06` reads `6 Nov`, with the year when it is not the year of `today`. */
export function appliedDay(iso: string, today: string): string {
  const [year, month, day] = iso.split('-').map(Number);
  const same = iso.slice(0, 4) === today.slice(0, 4);
  return `${day} ${MONTHS[month - 1]}${same ? '' : ' ' + year}`;
}

/** Whole days from the ISO day `from` to `today`. */
export function daysBetween(from: string, today: string): number {
  return Math.round((Date.parse(today) - Date.parse(from)) / 86_400_000);
}

/** `today`, `yesterday`, `5 days ago`. */
export function ago(iso: string, today: string): string {
  const days = daysBetween(iso, today);
  if (days <= 0) return 'today';
  return days === 1 ? 'yesterday' : `${days} days ago`;
}

/** The last thing that happened: the note of the last event, its status without one, `Sent` without events. */
export function lastActivity(
  application: Application,
  today: string,
): { what: string; when: string } {
  const last = application.events.at(-1);
  const what = last ? (last.note ?? (last.status ? STATUS_NAMES[last.status] : '')) : 'Sent';
  const quiet = application.quietDays;
  const days = quiet !== null && quiet > 0 ? ` · ${quiet} day${quiet === 1 ? '' : 's'} quiet` : '';
  return { what, when: appliedDay(last?.at ?? application.appliedAt, today) + days };
}

/** The four numbers over every application, from the answer of the list. */
export function appliedMetrics(found: ApplicationPage): Metric[] {
  const n = found.metrics.statuses;
  const offers = n.offer;
  const closed = (
    [
      [n.rejected, 'rejected'],
      [n.withdrawn, 'withdrawn'],
      [n.no_response, 'no response'],
    ] as const
  )
    .filter(([count]) => count > 0)
    .map(([count, word]) => `${count} ${word}`)
    .join(', ');
  return [
    {
      label: 'Sent',
      value: found.counts.all,
      context: `${found.metrics.sentThisMonth} this month`,
    },
    { label: 'Waiting for an answer', value: n.applied },
    {
      label: 'Interviews',
      value: n.interview,
      context: offers > 0 ? `and ${offers} offer${offers === 1 ? '' : 's'}` : 'no offer yet',
    },
    {
      label: 'Closed',
      value: n.rejected + n.withdrawn + n.no_response,
      context: closed || 'none',
    },
  ];
}

/** The empty state of a segment, or of a search that found nothing. */
export function emptyText(segment: string, q: string | null): { title: string; text: string } {
  if (q)
    return { title: `Nothing matches “${q}”`, text: 'Search looks at the company and the role.' };
  switch (segment) {
    case 'follow_up':
      return {
        title: 'Nothing to follow up',
        text: 'An application waits for a follow-up after 14 quiet days.',
      };
    case 'closed':
      return {
        title: 'Nothing closed',
        text: 'Rejected, withdrawn and unanswered applications come here.',
      };
    default:
      return { title: 'Nothing open', text: 'Every application has an answer.' };
  }
}
