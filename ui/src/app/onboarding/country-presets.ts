import type { OnboardingCountry } from '../api/onboarding';
import type { SourceConfig } from '../api/source';
import { holds } from './words';

/** What a country brings to Onboarding: its words, languages and currency (`GET /api/onboarding/countries`). */
export type CountryPreset = OnboardingCountry;

/** The presets of the chosen countries as one: lists joined in the order of the countries, each word once. */
export interface MergedPreset {
  readonly searchWords: readonly string[];
  readonly passWords: readonly string[];
  readonly levelFailWords: readonly string[];
  readonly firstFail: readonly string[];
  /** ISO 639-1 codes. */
  readonly languages: readonly string[];
  /** The first language of every chosen country: chosen from the start. */
  readonly firstLanguages: readonly string[];
  /** ISO 4217 codes, each once. */
  readonly currencies: readonly string[];
}

/** Joins lists, dropping a repeat in any case and keeping the first spelling. */
function union(lists: readonly (readonly string[])[]): string[] {
  const out: string[] = [];
  for (const word of lists.flat()) if (!holds(out, word)) out.push(word);
  return out;
}

/** The chosen presets, by code, as {@link mergePresets} takes them. */
function chosen(presets: readonly CountryPreset[], codes: readonly string[]): CountryPreset[] {
  return [...presets]
    .filter((p) => codes.includes(p.code))
    .sort((a, b) => (a.code < b.code ? -1 : 1));
}

/** The presets of `codes` merged; a code without a preset adds nothing. */
export function mergePresets(
  presets: readonly CountryPreset[],
  codes: readonly string[],
): MergedPreset {
  const list = chosen(presets, codes);
  return {
    searchWords: union(list.map((p) => p.searchWords)),
    passWords: union(list.map((p) => p.passWords)),
    levelFailWords: union(list.map((p) => p.levelFailWords)),
    firstFail: union(list.map((p) => p.firstFail)),
    languages: union(list.map((p) => p.languages)),
    firstLanguages: union(list.map((p) => p.languages.slice(0, 1))),
    currencies: union(list.map((p) => [p.currency])),
  };
}

/** The codes in the order of the tiles and of the body: by code. */
export function byCode(codes: readonly string[]): string[] {
  return [...codes].sort();
}

/** The country chosen first: the region of the browser's language when it has a preset, the first preset otherwise. */
export function initialCountry(
  presets: readonly CountryPreset[],
  browser: readonly string[],
): string | null {
  const codes = presets.map((p) => p.code);
  const region = browser
    .map((tag) => regionOf(tag))
    .find((code): code is string => !!code && codes.includes(code));
  return region ?? byCode(codes)[0] ?? null;
}

function regionOf(tag: string): string | null {
  try {
    return new Intl.Locale(tag).region ?? null;
  } catch {
    return null;
  }
}

/** A language of work by its own name with a capital, as the sites write it: `Deutsch`, `Español`. */
export function workLanguage(code: string): string {
  const name = new Intl.DisplayNames([code], { type: 'language' }).of(code) ?? code;
  return name.charAt(0).toLocaleUpperCase(code) + name.slice(1);
}

/** A country by its name in the language of the interface. */
export function countryName(code: string, language: string): string {
  return new Intl.DisplayNames([language], { type: 'region' }).of(code) ?? code;
}

/** A language by its name in the language of the interface. */
export function languageName(code: string, language: string): string {
  return new Intl.DisplayNames([language], { type: 'language' }).of(code) ?? code;
}

/** "a, b and c" in the language of the interface. */
export function andList(items: readonly string[], language: string): string {
  return new Intl.ListFormat(language, { type: 'conjunction' }).format(items);
}

/** "a, b or c" in the language of the interface. */
export function orList(items: readonly string[], language: string): string {
  return new Intl.ListFormat(language, { type: 'disjunction' }).format(items);
}

/** A source Onboarding shows: one of the whole world or of a chosen country. */
export function covers(source: Pick<SourceConfig, 'countries'>, codes: readonly string[]): boolean {
  return !source.countries.length || source.countries.some((c) => codes.includes(c));
}

/** The searches of one word in a collection: a site of the whole world searches once per chosen country. */
export function searchesPerWord(
  sources: readonly Pick<SourceConfig, 'countries'>[],
  codes: readonly string[],
): number {
  return sources.reduce((sum, s) => sum + (s.countries.length ? 1 : Math.max(codes.length, 1)), 0);
}

/** Whether a source asks for an application key; a server without the field asks for none. */
export function needsKey(source: object): boolean {
  const key = (source as { key?: { needed?: unknown } }).key;
  return key?.needed === true;
}
