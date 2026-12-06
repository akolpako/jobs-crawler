/** A list of Prepare: the vacancies of one status; its words are in the catalog by `id`. */
export interface PrepareList {
  /** In the query: `?list=ready`. */
  readonly id: PrepareListId;
  /** The status of its vacancies; `closed` for those the employer took down while they were prepared. */
  readonly status: string;
  /** A list under "Other" that waits for nothing: never opened first, and no empty state leads to it. */
  readonly other?: true;
}

export type PrepareListId = 'ready' | 'work' | 'todo' | 'closed';

/** Your CV in the query (`?list=cv`): a view of its own above the lists. */
export const CV_VIEW = 'cv';

/** The lists of what waits: Ready to apply, In work, Not started, in the order of the side panel and the empty states. */
export const PREPARE_LISTS: readonly PrepareList[] = [
  {
    id: 'ready',
    status: 'prepared',
  },
  {
    id: 'work',
    status: 'preparing',
  },
  {
    id: 'todo',
    status: 'shortlisted',
  },
];

/** Closed by the employer, under "Other": the vacancies taken down in the last 30 days while they were prepared. */
export const CLOSED_LIST: PrepareList = {
  id: 'closed',
  status: 'closed',
  other: true,
};

/** Every list of the screen, Closed last. */
export const ALL_LISTS: readonly PrepareList[] = [...PREPARE_LISTS, CLOSED_LIST];

/** The list of an id from the query; `null` for an unknown one. */
export function prepareList(id: string | undefined): PrepareList | null {
  return ALL_LISTS.find((list) => list.id === id) ?? null;
}

/** How many vacancies each list holds; `null` while a list is read. */
export type ListCounts = Readonly<Record<PrepareListId, number | null>>;

/**
 * The list to open without one in the query: the first of the three with rows, else the first; `null` until they are
 * counted, so the choice does not jump while the counts come in. Closed is never opened first.
 */
export function firstList(counts: ListCounts): PrepareList | null {
  if (PREPARE_LISTS.some((list) => counts[list.id] === null)) return null;
  return PREPARE_LISTS.find((list) => (counts[list.id] ?? 0) > 0) ?? PREPARE_LISTS[0];
}

/** Another of the three lists with rows for the empty state of `list` to lead to; `null` when none has any. */
export function nextList(list: PrepareList, counts: ListCounts): PrepareList | null {
  return PREPARE_LISTS.find((other) => other !== list && (counts[other.id] ?? 0) > 0) ?? null;
}
