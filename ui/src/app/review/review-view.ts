import { ReviewList, ReviewRow } from '../api/review';
import { VacancyAttrs } from '../api/vacancy';
import { TemplateRef } from '@angular/core';
import { VacancyLocation } from '../api/place';
import { Fact } from '../shared/fact-grid/fact-grid';
import { PillTone } from '../shared/pill/pill';
import type { Catalog } from '../i18n/en';
import { Formats } from '../i18n/i18n';

type ReviewWords = Catalog['review'];

/** `2026-11-13` reads as `13 Nov`; an empty string for none. */
export function shortDay(f: Formats, iso: string | null): string {
  return iso === null ? '' : f.dayMonth(iso);
}

/** How much of the shorter text the two postings of a possible duplicate share, as a pill: `74% contained`. */
export function duplicatePill(
  w: ReviewWords,
  similarity: number,
): { text: string; tone: PillTone } {
  return { text: w.contained(`${Math.round(similarity * 100)}%`), tone: 'neutral' };
}

/** `EUR 24–30k`, or `24–30k` when the posting does not name its currency; `null` when it gives no salary. */
export function salary(w: ReviewWords, attrs: VacancyAttrs): string | null {
  const k = (n: number) => `${Math.round(n / 1000)}k`;
  const { currency } = attrs;
  if (attrs.salaryFrom !== null && attrs.salaryTo !== null) {
    const range = `${Math.round(attrs.salaryFrom / 1000)}–${k(attrs.salaryTo)}`;
    return currency ? `${currency} ${range}` : range;
  }
  if (attrs.salaryFrom !== null) return w.salaryFrom(k(attrs.salaryFrom), currency);
  if (attrs.salaryTo !== null) return w.salaryTo(k(attrs.salaryTo), currency);
  return null;
}

const LEVELLED = /^([a-z]{2}):\s*(.+)$/;

/**
 * The languages a posting asks for in words: `de: Fluent, en: Basic knowledge` reads as
 * `German (fluent), English (basic knowledge)`. A part that is not a code and a level stays as the site wrote it.
 */
export function languageWords(f: Formats, language: string): string {
  return language
    .split(',')
    .map((part) => part.trim())
    .filter((part) => part !== '')
    .map((part) => {
      const levelled = LEVELLED.exec(part);
      if (!levelled) return part;
      const name = f.languageName(levelled[1]);
      return `${name} (${levelled[2].toLowerCase()})`;
    })
    .join(', ');
}

/** Names of sources by id, as their adapters declare them. */
export type SourceNames = (id: string) => string;

/** The text of a place fact; the page draws it with `app-place`. */
export function placeText(remote: string, location: VacancyLocation): string {
  if (location.places.length > 0) return location.places.map((place) => place.name).join(', ');
  return location.remoteSpelling ? remote : (location.city ?? '');
}

/** The facts of a vacancy; Location after Posted, drawn by `place` when the city is given. */
export function vacancyFacts(
  i18n: { readonly t: Catalog; readonly f: Formats },
  vacancy: Pick<ReviewRow, 'postedAt' | 'attrs' | 'sources'> & VacancyLocation,
  names: SourceNames,
  place?: TemplateRef<unknown>,
): Fact[] {
  const { t, f } = i18n;
  const w = t.review.facts;
  const facts: Fact[] = [];
  if (vacancy.postedAt) facts.push({ label: w.posted, value: shortDay(f, vacancy.postedAt) });
  if (vacancy.city) {
    facts.push({
      label: w.location,
      value: placeText(t.shared.place.remote, vacancy),
      template: place,
    });
  }
  const pay = salary(t.review, vacancy.attrs);
  if (pay) facts.push({ label: w.salary, value: pay });
  if (vacancy.attrs.language)
    facts.push({ label: w.language, value: languageWords(f, vacancy.attrs.language) });
  if (vacancy.attrs.workplace) facts.push({ label: w.office, value: vacancy.attrs.workplace });
  if (vacancy.attrs.employmentType) {
    facts.push({ label: w.employment, value: vacancy.attrs.employmentType });
  }
  vacancy.sources.forEach((source, i) =>
    facts.push({
      label: i === 0 ? w.source : w.alsoOn,
      value: names(source.source),
      href: source.url,
    }),
  );
  return facts;
}

/** A list with its name and rule from the catalog by key; the server's words for a key the catalog does not know. */
export function listNamed(w: ReviewWords, list: ReviewList): ReviewList {
  return { ...list, name: w.lists[list.key] ?? list.name, rule: w.rules[list.key] ?? list.rule };
}
