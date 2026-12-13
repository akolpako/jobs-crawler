import { Schemas } from './schemas';

/** A segment of the Applied screen; the server decides which applications are in it. */
export type ApplicationSegment = Schemas['ApplicationSegment'];

/** The status of an application, computed by the server from its last status change. */
export type ApplicationStatus = Schemas['ApplicationStatus'];

/** What the rules of follow-ups suggest for a quiet application. */
export type ApplicationReminder = Schemas['ApplicationReminder'];

/** What happened after the application was sent; a note has no status. */
export type ApplicationEvent = Schemas['EventBody'];
export type ApplicationFile = Schemas['FileBody'];

/** An application as `GET /api/applications` lists it; events are in the order they happened. */
export type Application = Schemas['ApplicationResponse'];

/** One page of a segment, with the counts and metrics over every application whatever the search. */
export type ApplicationPage = Schemas['ApplicationPageResponse'];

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
export type ApplicationChange = Schemas['ApplicationPatchRequest'];

/** An application sent outside the pipeline; `null` for what is not known. */
export type ApplicationRegistration = Schemas['ApplicationRequest'];

/** The answer to a registration: the new application, or the one stored already (`created` `false`). */
export interface Registered {
  readonly application: Application;
  readonly created: boolean;
}
