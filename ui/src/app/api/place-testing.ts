import {
  FoundPlace,
  HeldBy,
  Place,
  PlaceEntry,
  PlaceKind,
  Spelling,
  SpellingCount,
  Towns,
  VacancyLocation,
  VacancyPlace,
} from './place';

/** A city of a vacancy found in Switzerland, in the region of `region` unless that is `null`. */
export function vacancyPlace(id: string, name: string, region: string | null = null): VacancyPlace {
  return { id, name, code: null, path: ['Switzerland', ...(region ? [region] : []), name] };
}

/** A city the site wrote as `city`, standing for `places`. */
export function located(city: string, ...places: VacancyPlace[]): VacancyLocation {
  return { city, places, remoteSpelling: null, noPlaceSpelling: null };
}

/** A city whose spelling is not recognised yet, or none at all. */
export function unrecognised(city: string | null): VacancyLocation {
  return { city, places: [], remoteSpelling: null, noPlaceSpelling: null };
}

/** A city whose spelling means remote work; its key is the spelling in lower case. */
export function remote(city: string): VacancyLocation {
  return { city, places: [], remoteSpelling: city.toLowerCase(), noPlaceSpelling: null };
}

/** A city whose spelling the user gave no place; its key is the spelling in lower case. */
export function noPlace(city: string): VacancyLocation {
  return { city, places: [], remoteSpelling: null, noPlaceSpelling: city.toLowerCase() };
}

/** A place made by the agent; a city unless `overrides` say otherwise. */
export function place(id: string, name: string, overrides: Partial<Place> = {}): Place {
  return {
    id,
    kind: 'city',
    name,
    code: null,
    parentId: null,
    possibleDuplicateOf: null,
    by: 'agent',
    createdAt: '2026-11-14T08:00:00Z',
    version: 0,
    ...overrides,
  };
}

/** A spelling the agent resolved to `placeIds`; its key is the spelling in lower case. */
export function spelling(
  raw: string,
  placeIds: readonly string[],
  overrides: Partial<Spelling> = {},
): Spelling {
  return {
    key: raw.toLowerCase(),
    raw,
    state: 'resolved',
    placeIds,
    by: 'agent',
    at: '2026-11-15T08:00:00Z',
    ...overrides,
  };
}

/** Nothing holds the place. */
export const FREE: HeldBy = { vacancies: false, spellings: false, places: false, sources: [] };

/** The towns of Switzerland, downloaded on 19 Nov. */
export const TOWNS_READY: Towns = {
  state: 'ready',
  at: '2026-11-19T08:00:00Z',
  count: 13200,
  reason: null,
};

function entry(
  id: string,
  kind: PlaceKind,
  name: string,
  parentId: string | null,
  heldBy: Partial<HeldBy> = {},
  more: Partial<Place> = {},
  spellings: readonly Spelling[] = [],
): PlaceEntry {
  return {
    place: place(id, name, { kind, parentId, ...more }),
    spellings,
    heldBy: { ...FREE, ...heldBy },
    towns: kind === 'country' ? TOWNS_READY : null,
  };
}

/**
 * A small tree: Switzerland; the region and the city Zürich with the district Oerlikon and the city Winterthur; the
 * region and the city Zug with Cham; the region Vaud with Lausanne; and a second Cham straight under Switzerland
 * that looks like the first. Nothing holds Winterthur, Lausanne and Oerlikon; LinkedIn searches in Switzerland.
 */
export const TREE: readonly PlaceEntry[] = [
  entry(
    'ch',
    'country',
    'Switzerland',
    null,
    { places: true, sources: ['LinkedIn'] },
    { code: 'CH' },
  ),
  entry('zh', 'region', 'Zürich', 'ch', { places: true }, { code: 'CH-ZH', version: 2 }),
  entry('zg', 'region', 'Zug', 'ch', { places: true }, { code: 'CH-ZG' }),
  entry(
    'vd',
    'region',
    'Vaud',
    'ch',
    { vacancies: true, spellings: true, places: true },
    { code: 'CH-VD', version: 1 },
    [spelling('Canton de Vaud', ['vd'])],
  ),
  entry(
    'zurich',
    'city',
    'Zürich',
    'zh',
    { vacancies: true, spellings: true, places: true },
    { version: 3 },
    [
      spelling('Zürich', ['zurich']),
      spelling('8005 Zürich', ['zurich'], { by: 'user', at: '2026-11-20T08:00:00Z' }),
      spelling('Bern, Luzern und Zürich', ['bern', 'lausanne', 'zurich']),
    ],
  ),
  entry('winterthur', 'city', 'Winterthur', 'zh'),
  entry('zug', 'city', 'Zug', 'zg', { vacancies: true, spellings: true, places: true }, {}, [
    spelling('Kanton Zug', ['zug']),
  ]),
  entry('cham', 'city', 'Cham', 'zg', { vacancies: true, spellings: true }, { version: 4 }, [
    spelling('Cham', ['cham']),
  ]),
  entry('lausanne', 'city', 'Lausanne', 'vd'),
  entry(
    'cham2',
    'city',
    'Cham',
    'ch',
    { vacancies: true, spellings: true },
    { possibleDuplicateOf: 'cham', version: 7 },
    [spelling('Cham, Switzerland', ['cham2'])],
  ),
  entry('bern', 'city', 'Bern', 'ch', { vacancies: true }),
  entry('oerlikon', 'district', 'Oerlikon', 'zurich'),
];

/** Mägenwil in Aargau, as the server finds it while Aargau is not stored. */
export const MAGENWIL: FoundPlace = {
  kind: 'city',
  name: 'Mägenwil',
  code: null,
  matched: null,
  region: 'Aargau',
  country: 'CH',
  countryName: 'Switzerland',
  path: [
    { id: null, kind: 'country', code: 'CH', name: null },
    { id: null, kind: 'region', code: 'CH-AG', name: 'Aargau' },
    { id: null, kind: 'city', code: null, name: 'Mägenwil' },
  ],
  adds: [{ kind: 'region', name: 'Aargau', code: 'CH-AG' }],
  newCountry: false,
};

/** Germany, a country not stored yet. */
export const GERMANY: FoundPlace = {
  kind: 'country',
  name: 'Germany',
  code: 'DE',
  matched: 'Deutschland',
  region: null,
  country: 'DE',
  countryName: 'Germany',
  path: [{ id: null, kind: 'country', code: 'DE', name: null }],
  adds: [],
  newCountry: true,
};

/** A spelling waiting for the user, with its vacancies and an example. */
export function waiting(
  raw: string,
  vacancies: number,
  state: Spelling['state'] = 'unsure',
): SpellingCount {
  return {
    spelling: spelling(raw, [], { state }),
    vacancies,
    example:
      vacancies > 0
        ? { id: 'v1', role: 'Senior Java Consultant', company: 'Tannwald IT Services AG' }
        : null,
  };
}
