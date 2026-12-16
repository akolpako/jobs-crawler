import { PlaceEntry } from '../api/place';
import { SourceConfig } from '../api/source';
import { covers } from '../onboarding/country-presets';

/** The codes of the countries the user has chosen: those stored among the places. */
export function storedCountries(entries: readonly PlaceEntry[]): string[] {
  return entries.flatMap(({ place }) =>
    place.kind === 'country' && place.code ? [place.code] : [],
  );
}

/**
 * Whether a list offers the source: one of the whole world or of a chosen country, any source while no country is
 * stored, and one switched on, so that what still collects stays within reach.
 */
export function offered(
  source: Pick<SourceConfig, 'countries' | 'enabled'>,
  countries: readonly string[],
): boolean {
  return source.enabled || !countries.length || covers(source, countries);
}
