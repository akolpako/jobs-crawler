import { PlaceEntry } from '../../api/place';
import { GERMANY, MAGENWIL, TREE } from '../../api/place-testing';
import { Formats } from '../../i18n/formats';
import { inCountryNames, searchInCountryNames } from './country-names';

const GERMAN = new Formats('de');
const ENGLISH = new Formats('en-GB');

describe('country names', () => {
  it('names the stored countries in the language of the interface and leaves the rest', () => {
    const names = (entries: readonly PlaceEntry[]) => entries.map((entry) => entry.place.name);

    expect(names(inCountryNames(TREE, GERMAN)).slice(0, 2)).toEqual(['Schweiz', 'Zürich']);
    expect(names(inCountryNames(TREE, ENGLISH)).slice(0, 2)).toEqual(['Switzerland', 'Zürich']);
  });

  it('names a country that was found, and the country of a town that was found', () => {
    const found = searchInCountryNames({ known: [], found: [GERMANY, MAGENWIL], more: 0 }, GERMAN);

    expect(found.found.map((place) => [place.name, place.countryName])).toEqual([
      ['Deutschland', 'Deutschland'],
      ['Mägenwil', 'Schweiz'],
    ]);
  });
});
