import { preferredLanguage } from './language';

describe('preferredLanguage', () => {
  it.each([
    [['de-CH', 'en'], 'de'],
    [['fr-CH', 'ru-RU', 'en'], 'ru'],
    [['EN-gb'], 'en'],
    [['fr', 'it'], 'en'],
    [[], 'en'],
  ] as const)('takes from %j the language %s', (languages, expected) => {
    expect(preferredLanguage(languages)).toBe(expected);
  });
});
