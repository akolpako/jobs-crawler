import { PlaceEntry } from '../api/place';
import type { Formats } from '../i18n/formats';
import { inCountryNames } from '../shared/place/country-names';

export interface OfferedCountry {
  readonly code: string;
  readonly name: string;
}

/**
 * The countries a hard rule can allow: those among the stored places and those of `codes`, each once, by their name
 * in the language of the interface.
 *
 * @param codes countries to offer even when no place is stored in them
 */
export function offeredCountries(
  places: readonly PlaceEntry[],
  codes: readonly string[],
  formats: Formats,
): OfferedCountry[] {
  const names = new Map<string, string>();
  for (const { place } of inCountryNames(places, formats)) {
    if (place.kind === 'country' && place.code !== null) names.set(place.code, place.name);
  }
  for (const code of codes) {
    if (!names.has(code)) names.set(code, formats.countryName(code, code));
  }
  return [...names]
    .map(([code, name]) => ({ code, name }))
    .sort((a, b) => a.name.localeCompare(b.name, formats.locale));
}
