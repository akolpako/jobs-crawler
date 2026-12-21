import { PlaceEntry, PlaceSearch } from '../../api/place';
import type { Formats } from '../../i18n/formats';

/** The stored places with each country named in the language of the interface; the server names them in English. */
export function inCountryNames(entries: readonly PlaceEntry[], formats: Formats): PlaceEntry[] {
  return entries.map((entry) => {
    const { place } = entry;
    if (place.kind !== 'country' || place.code === null) return entry;
    return { ...entry, place: { ...place, name: formats.countryName(place.code, place.name) } };
  });
}

/** What the server found, with each country it names, in the language of the interface. */
export function searchInCountryNames(found: PlaceSearch, formats: Formats): PlaceSearch {
  return {
    ...found,
    found: found.found.map((place) => ({
      ...place,
      name:
        place.kind === 'country' && place.code
          ? formats.countryName(place.code, place.name)
          : place.name,
      countryName: formats.countryName(place.country, place.countryName),
      adds: place.adds.map((added) =>
        added.kind === 'country' && added.code
          ? { ...added, name: formats.countryName(added.code, added.name) }
          : added,
      ),
    })),
  };
}
