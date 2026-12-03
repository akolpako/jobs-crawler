import {
  DUPLICATES_LIST,
  REJECTED_LIST,
  Rejection,
  ReviewList,
  ReviewRow,
  WATCH_LIST,
} from '../api/review';

/**
 * What became of a vacancy in this visit, as far as the lists go: back in Review (`new`), shortlisted, rejected,
 * merged into its earlier posting, kept apart from it (`unpaired`, it stays in its band), put on the watch list
 * (`watched`) or taken off it back to its band (`unwatched`). Back in Review and rejected keep whether the vacancy
 * was on the watch list when decided, which a move earlier in the visit may have changed.
 */
export type Move =
  | { readonly status: 'new'; readonly watched?: boolean }
  | { readonly status: 'shortlisted' }
  | { readonly status: 'rejected'; readonly rejection: Rejection; readonly watched?: boolean }
  | { readonly status: 'merged' }
  | { readonly status: 'unpaired' }
  | { readonly status: 'watched' }
  | { readonly status: 'unwatched' };

/** The rows decided in the open list: they stay there, dimmed, until the list is left. */
export interface Shown {
  readonly list: string | null;
  readonly ids: ReadonlySet<string>;
}

/**
 * The lists of the review as this visit left them. A vacancy leaves the list it was decided in once that list is
 * left; a rejected one comes to the top of Rejected with its reason, one sent back from Rejected comes into its band
 * or the watch list, a watched one into the watch list and an unwatched one into its band.
 */
export function arrangeLists(
  lists: readonly ReviewList[],
  moves: Readonly<Record<string, Move>>,
  shown: Shown,
): ReviewList[] {
  const rows = uniqueRows(lists);
  return lists.map((list) => {
    const stays = (row: ReviewRow) =>
      belongs(list.key, moves[row.id]) || (shown.list === list.key && shown.ids.has(row.id));
    const arranged = list.key === DUPLICATES_LIST ? list.rows : joined(list, rows, moves);
    return { ...list, rows: arranged.filter(stays) };
  });
}

/** Whether a vacancy with this move of the visit (none: as the server sent it) belongs in the list. */
function belongs(list: string, move: Move | undefined): boolean {
  if (move?.status === 'merged') return false;
  if (list === DUPLICATES_LIST) return move === undefined;
  if (list === REJECTED_LIST) return move === undefined || move.status === 'rejected';
  if (move?.status === 'watched') return list === WATCH_LIST;
  if (move?.status === 'unwatched') return list !== WATCH_LIST;
  return move === undefined || move.status === 'new' || move.status === 'unpaired';
}

/** The rows of a list with those that came into it in this visit, each with its rejection as of now. */
function joined(
  list: ReviewList,
  rows: readonly ReviewRow[],
  moves: Readonly<Record<string, Move>>,
): ReviewRow[] {
  const own = new Set(list.rows.map((row) => row.id));
  const came = rows.filter((row) => !own.has(row.id) && arrives(list, row, moves[row.id]));
  const all = [...list.rows, ...came].map((row) =>
    withWatch(withRejection(row, moves[row.id], list.key), moves[row.id]),
  );
  if (came.length === 0) return all;
  return list.key === REJECTED_LIST
    ? all.sort((a, b) => (b.rejection?.at ?? '').localeCompare(a.rejection?.at ?? ''))
    : all.sort((a, b) => (b.score ?? -1) - (a.score ?? -1));
}

function arrives(list: ReviewList, row: ReviewRow, move: Move | undefined): boolean {
  if (list.key === REJECTED_LIST) return move?.status === 'rejected';
  if (move?.status === 'watched') return list.key === WATCH_LIST;
  if (move?.status === 'unwatched') return row.group === list.key;
  return move?.status === 'new' && home(withWatch(row, move)) === list.key;
}

/** The list a vacancy waits in: the watch list when it is on it, else its band. */
export function home(row: ReviewRow): string | null {
  return row.watched ? WATCH_LIST : row.group;
}

function withWatch(row: ReviewRow, move: Move | undefined): ReviewRow {
  if (move?.status === 'watched') return { ...row, watched: true };
  if (move?.status === 'unwatched') return { ...row, watched: false };
  if ((move?.status === 'new' || move?.status === 'rejected') && move.watched !== undefined)
    return { ...row, watched: move.watched };
  return row;
}

function withRejection(row: ReviewRow, move: Move | undefined, list: string): ReviewRow {
  if (list !== REJECTED_LIST) return row.rejection === null ? row : { ...row, rejection: null };
  return move?.status === 'rejected' ? { ...row, rejection: move.rejection } : row;
}

/** Every vacancy of the review once, the possible duplicates left out. */
function uniqueRows(lists: readonly ReviewList[]): ReviewRow[] {
  const seen = new Map<string, ReviewRow>();
  for (const list of lists) {
    if (list.key === DUPLICATES_LIST) continue;
    for (const row of list.rows) if (!seen.has(row.id)) seen.set(row.id, row);
  }
  return [...seen.values()];
}
