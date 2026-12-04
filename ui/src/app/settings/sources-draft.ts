import {
  SourceConfig,
  SourceEdit,
  SourceLimits,
  SourceLocation,
  SourceLocationEdit,
} from '../api/source';
import type { Catalog } from '../i18n/en';
import { Changes, ItemState, newId, totalOf } from './criteria-draft';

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

/** What a save would change: the switch and each limit count as changed items, words as their state says. */
export function changesOf(draft: SourceDraft): Changes {
  const states = [...draft.keywords.map(wordState), ...draft.locations.map(locationState)];
  const limits = LIMITS.filter((limit) => limitChanged(draft, limit.key)).length;
  return {
    changed:
      states.filter((state) => state === 'changed').length +
      limits +
      (draft.enabled !== draft.saved.enabled ? 1 : 0),
    added: states.filter((state) => state === 'new').length,
    removed: states.filter((state) => state === 'removed').length,
  };
}

export function isDirty(draft: SourceDraft): boolean {
  return totalOf(changesOf(draft)) > 0;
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
    keywords: liveWords(draft.keywords),
    locations: liveLocations(draft.locations),
    limits: { ...draft.limits },
    version: draft.saved.version,
  };
}
