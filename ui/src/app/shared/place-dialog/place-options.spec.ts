import { FoundPlace } from '../../api/place';
import { GERMANY, MAGENWIL, TREE } from '../../api/place-testing';
import {
  addsText,
  cityOfRegion,
  fold,
  foundHint,
  listed,
  optionsOf,
  ownText,
  placeOptions,
  townsText,
} from './place-options';

const LUZERN: FoundPlace = {
  ...MAGENWIL,
  kind: 'city_and_region',
  name: 'Luzern',
  code: 'CH-LU',
  region: null,
  adds: [{ kind: 'country', name: 'Switzerland', code: 'CH' }],
  newCountry: true,
};

describe('placeOptions', () => {
  it('lists the places by name, a region shown as its city once', () => {
    expect(placeOptions(TREE).map((option) => [option.id, option.kind])).toEqual([
      ['bern', 'city'],
      ['cham2', 'city'],
      ['cham', 'city'],
      ['lausanne', 'city'],
      ['oerlikon', 'district'],
      ['ch', 'country'],
      ['vd', 'region'],
      ['winterthur', 'city'],
      ['zug', 'city and region'],
      ['zurich', 'city and region'],
    ]);
  });

  it('names the parent only where two places share a name, and the region of a city and region', () => {
    const named = placeOptions(TREE)
      .filter((option) => option.hint !== null || option.regionId !== null)
      .map((option) => [option.id, option.hint, option.regionId, option.where]);

    expect(named).toEqual([
      ['cham2', 'Switzerland', null, 'Switzerland'],
      ['cham', 'Zug', null, 'Zug'],
      ['zug', null, 'zg', 'Switzerland'],
      ['zurich', null, 'zh', 'Switzerland'],
    ]);
  });
});

describe('optionsOf', () => {
  it('keeps a region that is shown as its city when asked for it', () => {
    const regions = TREE.filter((entry) => entry.place.kind === 'region');

    expect(optionsOf(regions, TREE).map((option) => [option.name, option.kind])).toEqual([
      ['Vaud', 'region'],
      ['Zug', 'region'],
      ['Zürich', 'region'],
    ]);
  });
});

describe('cityOfRegion', () => {
  const byId = (id: string) => TREE.find((entry) => entry.place.id === id)!;

  it('finds the city of the name of a region in it', () => {
    expect(cityOfRegion(byId('zh'), TREE)?.place.id).toBe('zurich');
  });

  it('finds none for a region without one and for a place that is no region', () => {
    expect(cityOfRegion(byId('vd'), TREE)).toBeUndefined();
    expect(cityOfRegion(byId('zurich'), TREE)).toBeUndefined();
  });
});

describe('fold', () => {
  it('drops case and diacritics', () => {
    expect(fold(' Zürich ')).toBe('zurich');
    expect(fold('Genève')).toBe('geneve');
  });
});

describe('listed', () => {
  it('joins words with commas and a last "and"', () => {
    expect([listed(['a']), listed(['a', 'b']), listed(['a', 'b', 'c'])]).toEqual([
      'a',
      'a and b',
      'a, b and c',
    ]);
  });
});

describe('foundHint', () => {
  it('says what a found place is and where it stands', () => {
    expect([foundHint(MAGENWIL), foundHint(GERMANY), foundHint(LUZERN)]).toEqual([
      'city · Aargau · CH',
      'country',
      'city and region · Switzerland',
    ]);
  });
});

describe('addsText', () => {
  it('says what a choice stores above the place', () => {
    expect(addsText(MAGENWIL)).toBe('Adds Mägenwil and, above it, Aargau (CH-AG)');
  });

  it('names a city and its region as one, a country with its code', () => {
    expect([addsText(LUZERN, 'Added'), addsText(GERMANY)]).toEqual([
      'Added Luzern, the city and its region (CH-LU) and, above it, Switzerland',
      'Adds Germany (DE)',
    ]);
  });
});

describe('townsText', () => {
  it('says that the towns of a new country are downloaded', () => {
    expect([townsText(GERMANY), townsText(MAGENWIL)]).toEqual([
      ' The towns of Germany are then downloaded, so its smaller ones are found too.',
      '',
    ]);
  });
});

describe('ownText', () => {
  it('says where a place of one’s own goes', () => {
    expect([
      ownText('Suurstoffi', { id: 'zug', name: 'Zug' }),
      ownText('', { found: MAGENWIL }, 'Added'),
    ]).toEqual([
      'Adds Suurstoffi in Zug.',
      'Added the place and, above it, Mägenwil and Aargau (CH-AG).',
    ]);
  });
});
