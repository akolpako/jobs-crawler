import {
  covers,
  initialCountry,
  mergePresets,
  needsKey,
  searchesPerWord,
  workLanguage,
} from './country-presets';
import { CH, ES, PRESETS } from './country-presets-testing';

describe('country presets', () => {
  it('joins the chosen presets by code, each word once in its first spelling', () => {
    const merged = mergePresets(
      [ES, { ...CH, passWords: ['Desarrollador', ...CH.passWords] }],
      ['ES', 'CH'],
    );

    expect(merged.passWords.slice(0, 2)).toEqual(['Desarrollador', 'entwickler']);
    expect(merged.passWords.filter((w) => w.toLowerCase() === 'desarrollador')).toHaveLength(1);
    expect(merged.languages).toEqual(['de', 'fr', 'it', 'es']);
    expect(merged.firstLanguages).toEqual(['de', 'es']);
    expect(merged.currencies).toEqual(['CHF', 'EUR']);
    expect(merged.firstFail).toEqual(['praktik*', 'prácticas', 'practicas']);
  });

  it('adds nothing for a country without a preset', () => {
    expect(mergePresets(PRESETS, ['FR']).searchWords).toEqual([]);
    expect(mergePresets(PRESETS, ['FR', 'ES'])).toEqual(mergePresets(PRESETS, ['ES']));
  });

  it.each([
    [['es-ES', 'en'], 'ES'],
    [['de-CH'], 'CH'],
    [['en-GB', 'ru'], 'CH'],
    [[], 'CH'],
  ])('chooses first the country of the browser %j, or the first one', (browser, code) => {
    expect(initialCountry([ES, CH], browser)).toBe(code);
  });

  it('chooses nothing without presets', () => {
    expect(initialCountry([], ['de-CH'])).toBeNull();
  });

  it('names a language of work by its own name with a capital', () => {
    expect(['de', 'fr', 'it', 'es'].map(workLanguage)).toEqual([
      'Deutsch',
      'Français',
      'Italiano',
      'Español',
    ]);
  });

  it('shows the sites of the whole world and of a chosen country', () => {
    expect(covers({ countries: [] }, ['ES'])).toBe(true);
    expect(covers({ countries: ['CH'] }, ['ES'])).toBe(false);
    expect(covers({ countries: ['CH'] }, ['CH', 'ES'])).toBe(true);
  });

  it('counts a site of the whole world once per chosen country', () => {
    expect(searchesPerWord([{ countries: [] }, { countries: ['CH'] }], ['CH', 'ES'])).toBe(3);
  });

  it('asks for a key only when the source says so', () => {
    expect(needsKey({})).toBe(false);
    expect(needsKey({ key: { needed: true } })).toBe(true);
  });
});
