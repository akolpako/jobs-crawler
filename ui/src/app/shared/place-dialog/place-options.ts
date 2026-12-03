import { FoundPlace, PlaceEntry, PlaceKind } from '../../api/place';

/** A known place to choose in the place dialog. */
export interface PlaceOption {
  readonly id: string;
  readonly name: string;
  /** `city and region` for a city with the region of its name, one line. */
  readonly kind: PlaceKind | 'city and region';
  /** The region of a `city and region` line, which a new city stands in; `null` otherwise. */
  readonly regionId: string | null;
  /** The place it stands in; empty for a country. */
  readonly where: string;
  /** The place it stands in, shown only where two places share a name; `null` otherwise. */
  readonly hint: string | null;
}

/** Text without case and diacritics, so `zurich` finds `Zürich`. */
export function fold(text: string): string {
  return text.normalize('NFKD').replace(/[̀-ͯ]/g, '').toLowerCase().trim();
}

/**
 * The places to choose from, by name. A region named like a city in it is that city: one option `city and region`.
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
        kind: region ? ('city and region' as const) : place.kind,
        regionId: region?.id ?? null,
        where,
        hint: (names.get(fold(place.name)) ?? 0) > 1 && where ? where : null,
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

/** "a", "a and b", "a, b and c". */
export function listed(words: readonly string[]): string {
  return words.length < 2
    ? words.join('')
    : `${words.slice(0, -1).join(', ')} and ${words[words.length - 1]}`;
}

/**
 * What a place the server knows is and where it stands: `city · Aargau · CH`, `region · Netherlands`, `country`.
 * `as` is how it is offered where a new place looks for where it stands: a region with a city of its name is a
 * region for a city and a city for a district.
 */
export function foundHint(found: FoundPlace): string {
  switch (found.kind) {
    case 'country':
      return 'country';
    case 'region':
      return `region · ${found.countryName}`;
    case 'city_and_region':
      return `city and region · ${found.countryName}`;
    case 'city':
      return `city · ${found.region ? `${found.region} · ${found.country}` : found.countryName}`;
  }
}

/** What a choice stores above the place itself: "Aargau (CH-AG)", "Germany". */
function above(found: FoundPlace): string[] {
  return found.adds.map((place) =>
    place.kind === 'region' ? `${place.name} (${place.code})` : place.name,
  );
}

function label(found: FoundPlace): string {
  switch (found.kind) {
    case 'city':
      return found.name;
    case 'city_and_region':
      return `${found.name}, the city and its region (${found.code})`;
    default:
      return `${found.name} (${found.code})`;
  }
}

/** "Adds Mägenwil and, above it, Aargau (CH-AG)", or with `verb` "Added …". */
export function addsText(found: FoundPlace, verb = 'Adds'): string {
  const up = above(found);
  return `${verb} ${label(found)}${up.length > 0 ? ` and, above it, ${listed(up)}` : ''}`;
}

/** What a new country brings: the download of its towns. */
export function townsText(found: FoundPlace): string {
  return found.newCountry
    ? ` The towns of ${found.countryName} are then downloaded, so its smaller ones are found too.`
    : '';
}

/** Where a place of one's own stands: a place there is, or one the server knows that is stored with it. */
export type StandsIn =
  { readonly id: string; readonly name: string } | { readonly found: FoundPlace };

/** "Adds Suurstoffi in Zug." or "Adds Suurstoffi and, above it, Rotkreuz." */
export function ownText(name: string, at: StandsIn, verb = 'Adds'): string {
  const named = name.trim() || 'the place';
  if ('id' in at) return `${verb} ${named} in ${at.name}.`;
  const { found } = at;
  const first =
    found.kind === 'city' || found.kind === 'city_and_region'
      ? found.name
      : `${found.name} (${found.code})`;
  return `${verb} ${named} and, above it, ${listed([first, ...above(found)])}.`;
}
