import { TREE } from '../api/place-testing';
import { Formats } from '../i18n/formats';
import { offeredCountries } from './allowed-countries';

const GERMAN = new Formats('de-CH');

describe('offeredCountries', () => {
  it('offers the stored countries and the codes, by name in the language', () => {
    expect(offeredCountries(TREE, ['ES', 'DE'], GERMAN)).toEqual([
      { code: 'DE', name: 'Deutschland' },
      { code: 'CH', name: 'Schweiz' },
      { code: 'ES', name: 'Spanien' },
    ]);
  });

  it('offers a country once when it is stored and among the codes', () => {
    expect(offeredCountries(TREE, ['CH', 'CH'], GERMAN)).toEqual([{ code: 'CH', name: 'Schweiz' }]);
  });
});
