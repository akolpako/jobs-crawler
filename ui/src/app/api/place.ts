/** `country`, `region` (the first level under a country), `city`, `district` (a part of a city). */
export type PlaceKind = 'country' | 'region' | 'city' | 'district';

/** A place the city of a vacancy stands for, as lists and facts show it. */
export interface VacancyPlace {
  readonly id: string;
  readonly name: string;
  /** ISO 3166 of a country or ISO 3166-2 of a region; `null` for a city or a district. */
  readonly code: string | null;
  /** The names from the country down to the place itself. */
  readonly path: readonly string[];
}

/** Where a vacancy is: its city as the site wrote it and what that stands for. */
export interface VacancyLocation {
  /** `null` when the site gives no city. */
  readonly city: string | null;
  /** Empty while the spelling of the city is not recognised, or when it means remote work. */
  readonly places: readonly VacancyPlace[];
  /** The key of the spelling of the city when it means remote work; `null` otherwise. */
  readonly remoteSpelling: string | null;
}

/** A place as stored. */
export interface Place {
  readonly id: string;
  readonly kind: PlaceKind;
  /** The name used in the place itself; a country is named in English by its code. */
  readonly name: string;
  /** ISO 3166 of a country (`CH`) or ISO 3166-2 of a region (`CH-ZG`); `null` for a city or a district. */
  readonly code: string | null;
  /** `null` for a country. */
  readonly parentId: string | null;
  /** The place it may be the same as; `null` when there is none or the user said they differ. */
  readonly possibleDuplicateOf: string | null;
  /** Who made it: `agent` or `user`. */
  readonly by: string;
  /** ISO instant. */
  readonly createdAt: string;
  readonly version: number;
}

/** A spelling of a place as the sites write it; one for all vacancies whose city has its key. */
export interface Spelling {
  readonly key: string;
  readonly raw: string;
  /** `pending` (waits for the agent), `resolved`, `remote`, `unsure` or `ambiguous`. */
  readonly state: string;
  /** The places of a resolved spelling; empty otherwise. */
  readonly placeIds: readonly string[];
  /** Who set the state: `system`, `agent` or `user`. */
  readonly by: string;
  /** When the state was set. ISO instant. */
  readonly at: string;
}

/** What keeps a place from being deleted; nothing when all are `false` and `sources` is empty. */
export interface HeldBy {
  readonly vacancies: boolean;
  readonly spellings: boolean;
  readonly places: boolean;
  /** The names of the sources with a location linked to it. */
  readonly sources: readonly string[];
}

/** Where the file of a country's towns stands. */
export interface Towns {
  readonly state: 'ready' | 'loading' | 'failed';
  /** When it was downloaded, started downloading or failed. ISO instant. */
  readonly at: string;
  /** How many towns it has; only when ready. */
  readonly count: number | null;
  /** Why it failed; only when failed. */
  readonly reason: string | null;
}

/**
 * A place of the tree with the spellings resolved to it and what holds it; a city with the name of its region is
 * held by what holds either.
 */
export interface PlaceEntry {
  readonly place: Place;
  readonly spellings: readonly Spelling[];
  readonly heldBy: HeldBy;
  /** Only for a country; `null` otherwise. */
  readonly towns: Towns | null;
}

/** A spelling with its vacancies and the latest of them; `example` is `null` when it has none. */
export interface SpellingCount {
  readonly spelling: Spelling;
  readonly vacancies: number;
  readonly example: {
    readonly id: string;
    readonly role: string;
    readonly company: string | null;
  } | null;
}

/** `GET /api/places`: the tree flat, each place naming its parent. */
export interface Places {
  readonly places: readonly PlaceEntry[];
}

/** A step of a path to a place: a known place by its id, or a place by its kind with its code or name. */
export type PlaceStep =
  | { readonly id: string }
  | { readonly kind: 'country'; readonly code: string }
  | { readonly kind: 'region'; readonly code: string; readonly name: string }
  | { readonly kind: 'city' | 'district'; readonly name: string };

/** What `POST /api/places/resolve` takes: the places of a spelling, each a path, or remote work. */
export type SpellingMark =
  | { readonly key: string; readonly paths: readonly (readonly PlaceStep[])[] }
  | { readonly key: string; readonly remote: true };

/** What `PATCH /api/places/{id}` takes; what is absent stays. */
export interface PlaceChange {
  /** A city and the region of its name are renamed together. */
  readonly name?: string;
  readonly parentId?: string;
  /** `true` when it differs from the place it looks like. */
  readonly distinct?: true;
  /** The version read; an older one is refused with 409. */
  readonly version: number;
}

/** A place the server knows that the places do not have yet. */
export interface FoundPlace {
  /** `city_and_region`: a city and the region of its name, one line in the places. */
  readonly kind: 'country' | 'region' | 'city' | 'city_and_region';
  readonly name: string;
  /** The code of a country or a region (of the region for `city_and_region`); `null` for another city. */
  readonly code: string | null;
  /** The other name it was found by (`Lucerne`); `null` when its own name matched. */
  readonly matched: string | null;
  /** The region a city stands in; `null` when it has none. */
  readonly region: string | null;
  /** ISO 3166 code of its country. */
  readonly country: string;
  readonly countryName: string;
  /** The path that stores it with `POST /api/places`. */
  readonly path: readonly PlaceStep[];
  /** What that path stores above it, from the country down. */
  readonly adds: readonly {
    readonly kind: 'country' | 'region';
    readonly name: string;
    readonly code: string;
  }[];
  /** Its country is new, so its towns are downloaded then. */
  readonly newCountry: boolean;
}

/** `GET /api/places/search`: the stored places found and what the server knows beyond them. */
export interface PlaceSearch {
  /** Stored places by id, with the other name they were found by. */
  readonly known: readonly { readonly id: string; readonly matched: string | null }[];
  readonly found: readonly FoundPlace[];
  /** How many more the server knows: the user types another letter. */
  readonly more: number;
}

/** What the place dialog searches for: the text and the kinds to find, empty for all. */
export interface PlaceQuery {
  readonly text: string;
  readonly kinds: readonly PlaceKind[];
}
