import { Schemas } from '../api/schemas';

/** A main language of the app: the interface, the server's messages and the agent's texts. */
export type Language = Schemas['MainLanguage'];

export const LANGUAGES: readonly Language[] = ['en', 'de', 'ru'];

export function isLanguage(value: unknown): value is Language {
  return (LANGUAGES as readonly unknown[]).includes(value);
}
