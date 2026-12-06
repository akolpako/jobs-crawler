/** A list of Prepare: the vacancies of some statuses; its words are in the catalog by `id`. */
export interface PrepareList {
  /** In the query: `?list=apply`. */
  readonly id: PrepareListId;
  /** A list under "Other" that waits for nothing: never opened first, and no empty state leads to it. */
  readonly other?: true;
}

export type PrepareListId = 'apply' | 'closed';

/** Your CV in the query (`?list=cv`): a view of its own above the lists. */
export const CV_VIEW = 'cv';

/**
 * To apply: what waits to be sent. `preparing` and `prepared` are old preparations of the agent; no new vacancy
 * reaches them, and they show with a quiet pill of their status.
 */
export const APPLY_LIST: PrepareList = { id: 'apply' };

/** The statuses of To apply, in the order of the request. */
export const APPLY_STATUSES: readonly string[] = ['shortlisted', 'preparing', 'prepared'];

/** Closed by the employer, under "Other": the vacancies taken down in the last 30 days while they waited here. */
export const CLOSED_LIST: PrepareList = { id: 'closed', other: true };

/** Every list of the screen, Closed last. */
export const ALL_LISTS: readonly PrepareList[] = [APPLY_LIST, CLOSED_LIST];

/** The list of an id from the query; `null` for an unknown one. */
export function prepareList(id: string | undefined): PrepareList | null {
  return ALL_LISTS.find((list) => list.id === id) ?? null;
}

/** How many vacancies each list holds; `null` while a list is read. */
export type ListCounts = Readonly<Record<PrepareListId, number | null>>;
