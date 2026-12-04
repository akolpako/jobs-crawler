import { Schemas } from '../api/schemas';

/** A main language of the app: the interface, the server's messages and the agent's texts. */
export type Language = Schemas['MainLanguage'];

export const LANGUAGES: readonly Language[] = ['en', 'de', 'ru'];

export function isLanguage(value: unknown): value is Language {
  return (LANGUAGES as readonly unknown[]).includes(value);
}

/** The locale of the formats of each language; English as `en-GB`: day before month, 24 hours. */
export const LOCALES: Readonly<Record<Language, string>> = { en: 'en-GB', ru: 'ru', de: 'de' };
