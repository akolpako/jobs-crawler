import { Narrows, Schemas } from './schemas';

/** `country`, `region` (the first level under a country), `city`, `district` (a part of a city). */
export type PlaceKind = Schemas['PlaceKind'];

/** A place the city of a vacancy stands for, as lists and facts show it. */
export type VacancyPlace = Schemas['VacancyPlaceBody'];

/** Where a vacancy is: its city as the site wrote it and what that stands for. */
export type VacancyLocation = Pick<
  Schemas['VacancySummaryResponse'],
  'city' | 'places' | 'remoteSpelling' | 'noPlaceSpelling'
>;

/** A place as stored. */
export type Place = Schemas['PlaceResponse'];

/** A spelling of a place as the sites write it; one for all vacancies whose city has its key. */
export type Spelling = Schemas['SpellingBody'];

/** What keeps a place from being deleted; nothing when all are `false` and `sources` is empty. */
export type HeldBy = Schemas['HeldByBody'];

/** Where the file of a country's towns stands. */
export type Towns = Schemas['TownsBody'];

/**
 * A place of the tree with the spellings resolved to it and what holds it; a city with the name of its region is
 * held by what holds either.
 */
export type PlaceEntry = Schemas['PlaceEntryResponse'];

/** A spelling with its vacancies and the latest of them; `example` is `null` when it has none. */
export type SpellingCount = Schemas['SpellingCountResponse'];

/** `GET /api/places`: the tree flat, each place naming its parent. */
export type Places = Schemas['PlacesResponse'];

/** A step of a path to a place: a known place by its id, or a place by its kind with its code or name. */
export type PlaceStep = Narrows<
  | { readonly id: string }
  | { readonly kind: 'country'; readonly code: string }
  | { readonly kind: 'region'; readonly code: string; readonly name: string }
  | { readonly kind: 'city' | 'district'; readonly name: string },
  Schemas['StepRequest']
>;

/** A step of the path of a place the server found: what it does not use is `null`. */
export type FoundStep = Schemas['StepBody'];

/** A step of a path `POST /api/places` stores: one the user chose, or one of a found place as the server gave it. */
export type PathStep = PlaceStep | FoundStep;

/** What `POST /api/places/resolve` takes: the places of a spelling, each a path, remote work, or no place. */
export type SpellingMark = Narrows<
  | { readonly key: string; readonly paths: readonly (readonly PlaceStep[])[] }
  | { readonly key: string; readonly remote: true }
  | { readonly key: string; readonly noPlace: true },
  Schemas['ResolveRequest']
>;

/** What `PATCH /api/places/{id}` takes; what is absent stays. */
export type PlaceChange = Narrows<
  {
    /** A city and the region of its name are renamed together. */
    readonly name?: string;
    readonly parentId?: string;
    /** `true` when it differs from the place it looks like. */
    readonly distinct?: true;
    /** The version read; an older one is refused with 409. */
    readonly version: number;
  },
  Schemas['PlacePatchRequest']
>;

/** A place the server knows that the places do not have yet. */
export type FoundPlace = Schemas['FoundBody'];

/** `GET /api/places/search`: the stored places found and what the server knows beyond them. */
export type PlaceSearch = Schemas['PlaceSearchResponse'];

/** What the place dialog searches for: the text and the kinds to find, empty for all. */
export interface PlaceQuery {
  readonly text: string;
  readonly kinds: readonly PlaceKind[];
}
