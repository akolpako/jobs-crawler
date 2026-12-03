import { ReviewRow } from '../api/review';
import { VacancyAttrs } from '../api/vacancy';
import { TemplateRef } from '@angular/core';
import { VacancyLocation } from '../api/place';
import { Fact } from '../shared/fact-grid/fact-grid';
import { PillTone } from '../shared/pill/pill';

const DAY = new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short' });
const LONG_DAY = new Intl.DateTimeFormat('en-GB', {
  day: 'numeric',
  month: 'short',
  year: 'numeric',
});

/** `2026-11-13` reads as `13 Nov`; an empty string for none. */
export function shortDay(iso: string | null): string {
  return iso === null ? '' : DAY.format(new Date(iso + (iso.length === 10 ? 'T12:00' : '')));
}

/** `2027-01-31` reads as `31 Jan 2027`. */
export function longDay(iso: string): string {
  return LONG_DAY.format(new Date(iso + (iso.length === 10 ? 'T12:00' : '')));
}

/** How much of the shorter text the two postings of a possible duplicate share, as a pill: `74% contained`. */
export function duplicatePill(similarity: number): { text: string; tone: PillTone } {
  return { text: `${Math.round(similarity * 100)}% contained`, tone: 'neutral' };
}

/** `CHF 120–135k`; `null` when the posting gives no salary. */
export function salary(attrs: VacancyAttrs): string | null {
  const k = (n: number) => `${Math.round(n / 1000)}k`;
  if (attrs.salaryFrom !== null && attrs.salaryTo !== null) {
    return `CHF ${Math.round(attrs.salaryFrom / 1000)}–${k(attrs.salaryTo)}`;
  }
  if (attrs.salaryFrom !== null) return `CHF from ${k(attrs.salaryFrom)}`;
  if (attrs.salaryTo !== null) return `CHF up to ${k(attrs.salaryTo)}`;
  return null;
}

const LANGUAGES = new Intl.DisplayNames(['en'], { type: 'language' });
const LEVELLED = /^([a-z]{2}):\s*(.+)$/;

/**
 * The languages a posting asks for in words: `de: Fluent, en: Basic knowledge` reads as
 * `German (fluent), English (basic knowledge)`. A part that is not a code and a level stays as the site wrote it.
 */
export function languageWords(language: string): string {
  return language
    .split(',')
    .map((part) => part.trim())
    .filter((part) => part !== '')
    .map((part) => {
      const levelled = LEVELLED.exec(part);
      if (!levelled) return part;
      const name = LANGUAGES.of(levelled[1]) ?? levelled[1];
      return `${name} (${levelled[2].toLowerCase()})`;
    })
    .join(', ');
}

/** Names of sources by id, as their adapters declare them. */
export type SourceNames = (id: string) => string;

/** The facts of a vacancy: posted, salary, language, office, employment and one link per source. */
/** The text of a place fact; the page draws it with `app-place`. */
export function placeText(location: VacancyLocation): string {
  if (location.places.length > 0) return location.places.map((place) => place.name).join(', ');
  return location.remoteSpelling ? 'Remote' : (location.city ?? '');
}

/** The facts of a vacancy; Location after Posted, drawn by `place` when the city is given. */
export function vacancyFacts(
  vacancy: Pick<ReviewRow, 'postedAt' | 'attrs' | 'sources'> & VacancyLocation,
  names: SourceNames,
  place?: TemplateRef<unknown>,
): Fact[] {
  const facts: Fact[] = [];
  if (vacancy.postedAt) facts.push({ label: 'Posted', value: shortDay(vacancy.postedAt) });
  if (vacancy.city) facts.push({ label: 'Location', value: placeText(vacancy), template: place });
  const pay = salary(vacancy.attrs);
  if (pay) facts.push({ label: 'Salary', value: pay });
  if (vacancy.attrs.language)
    facts.push({ label: 'Language', value: languageWords(vacancy.attrs.language) });
  if (vacancy.attrs.workplace) facts.push({ label: 'Office', value: vacancy.attrs.workplace });
  if (vacancy.attrs.employmentType) {
    facts.push({ label: 'Employment', value: vacancy.attrs.employmentType });
  }
  vacancy.sources.forEach((source, i) =>
    facts.push({
      label: i === 0 ? 'Source' : 'Also on',
      value: names(source.source),
      href: source.url,
    }),
  );
  return facts;
}
