import { Application, ApplicationPage } from '../api/application';

/** An application sent on 6 Nov 2026 with nothing after it; `changes` set the rest. */
export function application(changes: Partial<Application> = {}): Application {
  return {
    id: 'a1',
    company: 'BRISAGO AG',
    companyId: 'c1',
    role: 'Senior Software Engineer',
    vacancyId: 'v1',
    link: 'https://www.jobs.ch/en/vacancies/detail/1d93aa04/',
    appliedAt: '2026-11-06',
    status: 'applied',
    events: [],
    channel: 'jobs.ch',
    salary: null,
    notePath: null,
    files: [],
    version: 1,
    nextStatuses: ['interview', 'offer', 'rejected', 'withdrawn', 'no_response'],
    reminder: null,
    quietDays: 25,
    ...changes,
  };
}

/** A page of the Open segment holding `items`, counted over 10 applications. */
export function applicationPage(
  items: readonly Application[],
  changes: Partial<ApplicationPage> = {},
): ApplicationPage {
  return {
    items,
    page: 0,
    size: 50,
    total: items.length,
    segment: 'open',
    q: null,
    selected: null,
    counts: { open: 6, follow_up: 2, closed: 4, all: 10 },
    reminders: { follow_up: 1, no_answer: 1 },
    metrics: {
      sentThisMonth: 1,
      statuses: { applied: 4, interview: 1, offer: 1, rejected: 2, withdrawn: 1, no_response: 1 },
    },
    ...changes,
  };
}
