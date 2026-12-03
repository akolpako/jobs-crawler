/** A segment of the Applied screen; the server decides which applications are in it. */
export type ApplicationSegment = 'open' | 'follow_up' | 'closed' | 'all';

/** The status of an application, computed by the server from its last status change. */
export type ApplicationStatus =
  'applied' | 'interview' | 'offer' | 'rejected' | 'withdrawn' | 'no_response';

/** What happened after the application was sent; a note has no status. */
export interface ApplicationEvent {
  /** ISO day. */
  readonly at: string;
  /** `null` for a note. */
  readonly status: ApplicationStatus | null;
  /** `null` for a status change without words. */
  readonly note: string | null;
}

export interface ApplicationFile {
  /** `cv`, `letter` or `other`. */
  readonly kind: string;
  readonly path: string;
}

/** An application as `GET /api/applications` lists it; events are in the order they happened. */
export interface Application {
  readonly id: string;
  readonly company: string;
  /** `null` for a company not in Companies. */
  readonly companyId: string | null;
  readonly role: string;
  /** `null` for an application registered outside the pipeline. */
  readonly vacancyId: string | null;
  readonly link: string | null;
  /** ISO day it was sent. */
  readonly appliedAt: string;
  readonly status: ApplicationStatus;
  readonly events: readonly ApplicationEvent[];
  readonly channel: string | null;
  readonly salary: string | null;
  readonly notePath: string | null;
  readonly files: readonly ApplicationFile[];
  readonly version: number;
  /** The statuses an event may set now; none once the status is final. */
  readonly nextStatuses: readonly ApplicationStatus[];
  /** What the rules of follow-ups suggest; `null` for nothing. */
  readonly reminder: 'follow_up' | 'no_answer' | null;
  /** Days since the last event, or since it was sent; `null` for a status that does not wait. */
  readonly quietDays: number | null;
}

/** One page of a segment, with the counts and metrics over every application whatever the search. */
export interface ApplicationPage {
  readonly items: readonly Application[];
  readonly page: number;
  readonly size: number;
  /** What the segment and the search found. */
  readonly total: number;
  /** The segment the server used, which differs from the one asked when `around` moved to All. */
  readonly segment: ApplicationSegment;
  /** The search the server used; `null` for none. */
  readonly q: string | null;
  /** The application `around` or `aroundVacancy` found; `null` for none. */
  readonly selected: string | null;
  readonly counts: Readonly<Record<ApplicationSegment, number>>;
  readonly metrics: {
    readonly sentThisMonth: number;
    readonly statuses: Readonly<Record<ApplicationStatus, number>>;
  };
}

/**
 * A page of applications: a page number, or the page that holds a known application (`around`) or the application of
 * a vacancy (`aroundVacancy`).
 */
export type ApplicationQuery = {
  readonly segment: ApplicationSegment;
  /** Part of the company or the role; empty for no search. */
  readonly q: string;
} & ({ readonly page: number } | { readonly around: string } | { readonly aroundVacancy: string });

/** A change of an application with the version read; an absent field keeps the stored value. */
export interface ApplicationChange {
  readonly version: number;
  readonly event?: {
    /** ISO day. */
    readonly at: string;
    readonly status: ApplicationStatus | null;
    readonly note: string | null;
  };
  /** ISO day. */
  readonly appliedAt?: string;
  /** An empty string erases it. */
  readonly channel?: string;
  /** An empty string erases it. */
  readonly salary?: string;
}

/** An application sent outside the pipeline; `null` for what is not known. */
export interface ApplicationRegistration {
  readonly company: string;
  readonly role: string;
  readonly link: string | null;
  /** ISO day. */
  readonly appliedAt: string;
  readonly channel: string | null;
  readonly salary: string | null;
  readonly notePath: string | null;
  readonly files: readonly ApplicationFile[];
}

/** The answer to a registration: the new application, or the one stored already (`created` `false`). */
export interface Registered {
  readonly application: Application;
  readonly created: boolean;
}
