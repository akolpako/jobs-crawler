import { place, TREE } from '../api/place-testing';
import { offered, storedCountries } from './offered-sources';

const SPANISH = { enabled: false, countries: ['ES'] };

describe('storedCountries', () => {
  it('takes the codes of the countries, not of the places in them', () => {
    const germany = { ...TREE[0], place: place('de', 'Germany', { kind: 'country', code: 'DE' }) };

    expect(storedCountries([...TREE, germany])).toEqual(['CH', 'DE']);
  });
});

describe('offered', () => {
  it('leaves out a source that is off and works in no chosen country', () => {
    expect(offered(SPANISH, ['CH', 'DE'])).toBe(false);
  });

  it('offers a source of a chosen country, one of several is enough', () => {
    expect(offered(SPANISH, ['CH', 'ES'])).toBe(true);
    expect(offered({ enabled: false, countries: ['ES', 'DE'] }, ['CH', 'DE'])).toBe(true);
  });

  it('offers a source of the whole world', () => {
    expect(offered({ enabled: false, countries: [] }, ['CH'])).toBe(true);
  });

  it('offers every source while no country is stored', () => {
    expect(offered(SPANISH, [])).toBe(true);
  });

  it('offers a source that is switched on', () => {
    expect(offered({ enabled: true, countries: ['ES'] }, ['CH'])).toBe(true);
  });
});
