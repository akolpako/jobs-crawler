import {
  SourceConfig,
  SourceEdit,
  SourceLimits,
  SourceLocation,
  SourceLocationEdit,
} from '../api/source';
import type { Catalog } from '../i18n/en';
import { Changes, ItemState, newId, totalOf } from './criteria-draft';
import { mineOr } from './rebase';

/** A keyword as the page edits it; `orig` is the saved word, `null` for a new one. */
export interface WordItem {
  readonly id: number;
  readonly value: string;
  readonly orig: string | null;
  readonly removed: boolean;
}

/**
 * A location as the page edits it: chosen as a place. `orig` is the saved location, `null` for a new one; a location
 * saved before places has no place and keeps its text.
 */
export interface LocationItem {
  readonly id: number;
  /** What the site gets; `null` for a place just chosen, which the server names after the place once. */
  readonly query: string | null;
  readonly placeId: string | null;
  readonly orig: SourceLocation | null;
  readonly removed: boolean;
}

export type WordList = 'keywords' | 'locations';
export type LimitKey = keyof SourceLimits;

/** A source as the page edits it, against the source as saved. */
export interface SourceDraft {
  readonly id: string;
  readonly enabled: boolean;
  /** Whether the model checks the cards of this source before their texts are downloaded. */
  readonly cardCheck: boolean;
  readonly keywords: readonly WordItem[];
  readonly locations: readonly LocationItem[];
  readonly limits: SourceLimits;
  readonly saved: SourceConfig;
}

/** The limits in the order they are shown, with their names and how a value reads. */
/** The texts of the Sources page in the language of the interface. */
export type SourceWords = Catalog['settings']['sources'];

export const LIMITS: readonly { readonly key: LimitKey; readonly min: number }[] = [
  { key: 'pagesPerQuery', min: 1 },
  { key: 'textsPerRun', min: 1 },
  { key: 'pauseMs', min: 0 },
  { key: 'minIntervalMinutes', min: 0 },
  { key: 'requestsPerDay', min: 1 },
];

/** A limit's value as people say it: `2 s`, `6 h`, `45 min`, `off`. */
export function showLimit(w: SourceWords, key: LimitKey, value: number): string {
  switch (key) {
    case 'pauseMs':
      return w.seconds(value / 1000);
    case 'minIntervalMinutes':
      if (value === 0) return w.off;
      return value % 60 === 0 ? w.hours(value / 60) : w.minutes(value);
    case 'pagesPerQuery':
    case 'textsPerRun':
    case 'requestsPerDay':
      return String(value);
  }
}

function words(values: readonly string[]): WordItem[] {
  return values.map((value) => ({ id: newId(), value, orig: value, removed: false }));
}

function places(locations: readonly SourceLocation[]): LocationItem[] {
  return locations.map((location) => ({
    id: newId(),
    query: location.query,
    placeId: location.placeId,
    orig: location,
    removed: false,
  }));
}

/** A new location in place `placeId`. */
export function newLocation(placeId: string): LocationItem {
  return { id: newId(), query: null, placeId, orig: null, removed: false };
}

/** The location moved to place `placeId`; back to the place it was saved with, it gets back its query too. */
export function moveLocation(item: LocationItem, placeId: string): LocationItem {
  const back = item.orig?.placeId === placeId;
  return { ...item, placeId, query: back && item.orig ? item.orig.query : null };
}

export function toDraft(source: SourceConfig): SourceDraft {
  return {
    id: source.id,
    enabled: source.enabled,
    cardCheck: source.cardCheck,
    keywords: words(source.keywords),
    locations: places(source.locations),
    limits: { ...source.limits },
    saved: source,
  };
}

export function wordState(item: WordItem): ItemState {
  if (item.removed) return 'removed';
  if (item.orig === null) return 'new';
  return item.value !== item.orig ? 'changed' : '';
}

export function locationState(item: LocationItem): ItemState {
  if (item.removed) return 'removed';
  if (item.orig === null) return 'new';
  return item.placeId !== item.orig.placeId || item.query !== item.orig.query ? 'changed' : '';
}

export function limitChanged(draft: SourceDraft, key: LimitKey): boolean {
  return draft.limits[key] !== draft.saved.limits[key];
}

/** What a save would change: each switch and each limit count as changed items, words as their state says. */
export function changesOf(draft: SourceDraft): Changes {
  const states = [...draft.keywords.map(wordState), ...draft.locations.map(locationState)];
  const limits = LIMITS.filter((limit) => limitChanged(draft, limit.key)).length;
  return {
    changed:
      states.filter((state) => state === 'changed').length +
      limits +
      (draft.enabled !== draft.saved.enabled ? 1 : 0) +
      (draft.cardCheck !== draft.saved.cardCheck ? 1 : 0),
    added: states.filter((state) => state === 'new').length,
    removed: states.filter((state) => state === 'removed').length,
  };
}

export function isDirty(draft: SourceDraft): boolean {
  return totalOf(changesOf(draft)) > 0;
}

/**
 * `draft` put on top of the source as stored now: what the user switched, changed, added or removed stays, everything
 * else is as stored.
 */
export function rebaseSource(draft: SourceDraft, now: SourceConfig): SourceDraft {
  const was = draft.saved;
  const stored = toDraft(now);
  const limits = { ...stored.limits };
  for (const { key } of LIMITS) {
    limits[key] = mineOr(was.limits[key], draft.limits[key], stored.limits[key]);
  }
  return {
    ...stored,
    enabled: mineOr(was.enabled, draft.enabled, stored.enabled),
    cardCheck: mineOr(was.cardCheck, draft.cardCheck, stored.cardCheck),
    keywords: rebaseKeywords(draft.keywords, stored.keywords),
    locations: rebaseLocations(draft.locations, stored.locations),
    limits,
  };
}

function rebaseKeywords(mine: readonly WordItem[], stored: readonly WordItem[]): WordItem[] {
  const own = new Map(mine.filter((item) => item.orig !== null).map((item) => [item.orig, item]));
  const known = new Set(stored.map((item) => item.value));
  const merged = stored.map((item) => {
    const kept = own.get(item.value);
    return kept ? { ...kept, orig: item.value } : item;
  });
  const changed = mine
    .filter((item) => item.orig !== null && !known.has(item.orig))
    .filter((item) => wordState(item) === 'changed');
  const added = mine.filter((item) => item.orig === null);
  return [
    ...merged,
    ...[...changed, ...added]
      .filter((item) => item.value.trim() !== '' && !known.has(item.value.trim()))
      .map((item) => ({ ...item, orig: null })),
  ];
}

function rebaseLocations(
  mine: readonly LocationItem[],
  stored: readonly LocationItem[],
): LocationItem[] {
  const idOf = (location: SourceLocation) => JSON.stringify([location.query, location.placeId]);
  const own = new Map(mine.flatMap((item) => (item.orig ? [[idOf(item.orig), item]] : [])));
  const known = new Set(stored.flatMap((item) => (item.orig ? [idOf(item.orig)] : [])));
  const places = new Set(stored.map((item) => item.placeId));
  const merged = stored.map((item) => {
    const kept = item.orig && own.get(idOf(item.orig));
    return kept ? { ...kept, orig: item.orig } : item;
  });
  const moved = mine.filter(
    (item) => item.orig && !known.has(idOf(item.orig)) && locationState(item) === 'changed',
  );
  const added = mine.filter((item) => item.orig === null);
  return [
    ...merged,
    ...[...moved, ...added]
      .filter((item) => item.placeId === null || !places.has(item.placeId))
      .map((item) => ({ ...item, orig: null })),
  ];
}

/** The words a save keeps: not removed and not blank, trimmed. */
export function liveWords(items: readonly WordItem[]): string[] {
  return items
    .filter((item) => !item.removed)
    .map((item) => item.value.trim())
    .filter((value) => value !== '');
}

/** The locations a save keeps; a place just chosen goes without a query, for the server to name it. */
export function liveLocations(items: readonly LocationItem[]): SourceLocationEdit[] {
  return items
    .filter((item) => !item.removed)
    .map(({ query, placeId }) => (query === null ? { placeId } : { query, placeId }));
}

/** How far a run of the draft goes: each keyword in each location, each search up to its pages. */
export function reachOf(draft: SourceDraft): {
  readonly keywords: number;
  readonly locations: number;
  readonly searches: number;
  readonly pages: number;
} {
  const keywords = liveWords(draft.keywords).length;
  const locations = liveLocations(draft.locations).length;
  const searches = keywords * Math.max(1, locations);
  return { keywords, locations, searches, pages: searches * draft.limits.pagesPerQuery };
}

/** "8 searches a run (4 keywords × 2 locations), up to 32 pages" without the pages, which the page bolds. */
export function reachWords(w: SourceWords, reach: ReturnType<typeof reachOf>): string {
  return w.reach(reach.searches, reach.keywords, reach.locations);
}

export function toEdit(draft: SourceDraft): SourceEdit {
  return {
    enabled: draft.enabled,
    cardCheck: draft.cardCheck,
    keywords: liveWords(draft.keywords),
    locations: liveLocations(draft.locations),
    limits: { ...draft.limits },
    version: draft.saved.version,
  };
}
