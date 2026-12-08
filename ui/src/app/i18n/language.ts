import { Schemas } from '../api/schemas';

/** A main language of the app: the interface, the server's messages and the agent's texts. */
export type Language = Schemas['MainLanguage'];

export const LANGUAGES: readonly Language[] = ['en', 'de', 'ru'];

export function isLanguage(value: unknown): value is Language {
  return (LANGUAGES as readonly unknown[]).includes(value);
}

/** The locale of the formats of each language; English as `en-GB`: day before month, 24 hours. */
export const LOCALES: Readonly<Record<Language, string>> = { en: 'en-GB', ru: 'ru', de: 'de' };

/** Each language by its own name, the same in every interface. */
export const OWN_NAMES: Readonly<Record<Language, string>> = {
  en: 'English',
  de: 'Deutsch',
  ru: 'Русский',
};

/**
 * The first of the browser's languages the app has, by its main part (`de-CH` is German); English when none is.
 */
export function preferredLanguage(languages: readonly string[]): Language {
  for (const tag of languages) {
    const main = tag.split('-')[0].toLowerCase();
    if (isLanguage(main)) return main;
  }
  return 'en';
}
