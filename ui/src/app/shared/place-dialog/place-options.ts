import { FoundPlace, PlaceEntry, PlaceKind } from '../../api/place';
import type { Catalog } from '../../i18n/en';

/** A known place to choose in the place dialog. */
export interface PlaceOption {
  readonly id: string;
  readonly name: string;
  /** `city_and_region` for a city with the region of its name, one line. */
  readonly kind: PlaceKind | 'city_and_region';
  /** The region of a `city_and_region` line, which a new city stands in; `null` otherwise. */
  readonly regionId: string | null;
  /** The place it stands in; empty for a country. */
  readonly where: string;
  /** The place it stands in, shown only where two places share a name; `null` otherwise. */
  readonly hint: string | null;
  /** The code of a country stored without a file of its towns; `null` otherwise. */
  readonly townlessCode: string | null;
}

/** Text without case and diacritics, so `zurich` finds `Zürich`. */
export function fold(text: string): string {
  return text.normalize('NFKD').replace(/[̀-ͯ]/g, '').toLowerCase().trim();
}

/**
 * The places to choose from, by name. A region named like a city in it is that city: one option `city_and_region`.
 */
export function placeOptions(entries: readonly PlaceEntry[]): PlaceOption[] {
  return optionsOf(
    entries.filter((entry) => !cityOfRegion(entry, entries)),
    entries,
  );
}

/** `shown` as options by name; the parent, looked up in `all`, is named only where two of them share a name. */
export function optionsOf(shown: readonly PlaceEntry[], all: readonly PlaceEntry[]): PlaceOption[] {
  const byId = new Map(all.map((entry) => [entry.place.id, entry]));
  const names = new Map<string, number>();
  for (const { place } of shown) {
    names.set(fold(place.name), (names.get(fold(place.name)) ?? 0) + 1);
  }
  return shown
    .map((entry) => {
      const { place } = entry;
      const parent = place.parentId === null ? undefined : byId.get(place.parentId);
      const region = parent && cityOfRegion(parent, all) === entry ? parent.place : null;
      const above = region
        ? region.parentId === null
          ? undefined
          : byId.get(region.parentId)
        : parent;
      const where = above?.place.name ?? '';
      return {
        id: place.id,
        name: place.name,
        kind: region ? ('city_and_region' as const) : place.kind,
        regionId: region?.id ?? null,
        where,
        hint: (names.get(fold(place.name)) ?? 0) > 1 && where ? where : null,
        townlessCode: place.kind === 'country' && !entry.towns ? place.code : null,
      };
    })
    .sort((a, b) => a.name.localeCompare(b.name) || a.where.localeCompare(b.where));
}

/** The city of the region's name inside region `entry`, if `entry` is a region that has one. */
export function cityOfRegion(
  entry: PlaceEntry,
  entries: readonly PlaceEntry[],
): PlaceEntry | undefined {
  if (entry.place.kind !== 'region') return undefined;
  return entries.find(
    (other) =>
      other.place.kind === 'city' &&
      other.place.parentId === entry.place.id &&
      fold(other.place.name) === fold(entry.place.name),
  );
}

/** The words of the place dialog and how a list of names is joined, in the language of the interface. */
export interface PlaceWords {
  readonly words: Catalog['shared']['placeDialog'];
  /** "a", "a and b", "a, b and c". */
  readonly list: (names: readonly string[]) => string;
}

/**
 * What a place the server knows is and where it stands: `city · Aargau · CH`, `region · Netherlands`, `country`.
 */
export function foundHint({ words }: PlaceWords, found: FoundPlace): string {
  const kinds = words.kinds;
  switch (found.kind) {
    case 'country':
      return kinds.country;
    case 'region':
      return `${kinds.region} · ${found.countryName}`;
    case 'city_and_region':
      return `${kinds.cityAndRegion} · ${found.countryName}`;
    case 'city':
      return `${kinds.city} · ${found.region ? `${found.region} · ${found.country}` : found.countryName}`;
  }
}

/** What a choice stores above the place itself: "Aargau (CH-AG)", "Germany". */
function above(found: FoundPlace): string[] {
  return found.adds.map((place) =>
    place.kind === 'region' ? `${place.name} (${place.code})` : place.name,
  );
}

function label({ words }: PlaceWords, found: FoundPlace): string {
  switch (found.kind) {
    case 'city':
      return found.name;
    case 'city_and_region':
      return words.cityAndItsRegion(found.name, found.code ?? '');
    default:
      return `${found.name} (${found.code})`;
  }
}

/** "Adds Mägenwil and, above it, Aargau (CH-AG)", or with `verb` "Added …". */
export function addsText(place: PlaceWords, found: FoundPlace, verb = place.words.adds): string {
  return place.words.addsAbove(verb, label(place, found), place.list(above(found)));
}

/** What a new place in a new country, or in one stored without its towns, brings: their download. */
export function townsText(
  { words }: PlaceWords,
  found: FoundPlace,
  options: readonly PlaceOption[],
): string {
  const downloads =
    found.newCountry || options.some((option) => option.townlessCode === found.country);
  return downloads ? words.towns(found.countryName) : '';
}

/** Where a place of one's own stands: a place there is, or one the server knows that is stored with it. */
export type StandsIn =
  { readonly id: string; readonly name: string } | { readonly found: FoundPlace };

/** "Adds Suurstoffi in Zug." or "Adds Suurstoffi and, above it, Rotkreuz." */
export function ownText(
  place: PlaceWords,
  name: string,
  at: StandsIn,
  verb = place.words.adds,
): string {
  const words = place.words;
  const named = name.trim() || words.thePlace;
  if ('id' in at) return words.addsIn(verb, named, at.name);
  const { found } = at;
  const first =
    found.kind === 'city' || found.kind === 'city_and_region'
      ? found.name
      : `${found.name} (${found.code})`;
  return `${words.addsAbove(verb, named, place.list([first, ...above(found)]))}.`;
}
