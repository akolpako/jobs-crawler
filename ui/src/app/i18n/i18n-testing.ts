import { de } from './de';
import { Catalog, en } from './en';
import { Formats } from './formats';
import { Language, LOCALES } from './language';
import { ru } from './ru';

/** The catalogs of all languages, for tests that read a text without the service. */
export const CATALOGS: Readonly<Record<Language, Catalog>> = { en, ru, de };

/** The formats `I18n` gives in `language`. */
export function formatsIn(language: Language): Formats {
  return new Formats(LOCALES[language]);
}
