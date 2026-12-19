import { CollectionCount, ImportPreview, ImportResult } from '../api/archive';
import type { Catalog } from '../i18n/en';
import type { Formats } from '../i18n/formats';
import { Question } from '../shared/confirm/question';

/** The texts and formats of the language of the interface for Export / import. */
export interface ArchiveWords {
  readonly w: Catalog['settings']['archive'];
  readonly formats: Formats;
}

/** The collection in words; one the UI does not know yet keeps its name. */
export function collectionName({ w }: ArchiveWords, collection: string): string {
  return w.collections[collection as keyof typeof w.collections] ?? collection;
}

export function scopeName({ w }: ArchiveWords, preview: ImportPreview): string {
  return preview.scope === 'full' ? w.scopes.full : w.scopes.config;
}

/** `exported 20 Nov 2026, 07:12`; empty when the manifest gives no time. */
export function exportedWords({ w, formats }: ArchiveWords, preview: ImportPreview): string {
  return preview.exportedAt ? w.exported(formats.dateTime(preview.exportedAt)) : '';
}

function stored(preview: ImportPreview, collection: string): CollectionCount | undefined {
  return preview.collections.find((counted) => counted.collection === collection);
}

/** Criteria versions are numbered from 1 and never removed: the next one follows the count. */
function nextCriteriaVersion(preview: ImportPreview): number {
  return (stored(preview, 'criteria')?.stored ?? 0) + 1;
}

/** What a configuration import does to one of its collections. */
export function configChange(
  { w }: ArchiveWords,
  preview: ImportPreview,
  counted: CollectionCount,
): string {
  switch (counted.collection) {
    case 'settings':
      return w.change.settings;
    case 'sources':
      return w.change.sources;
    case 'criteria':
      if (counted.archive === 0) return w.change.noCriteria;
      return w.change.criteria(nextCriteriaVersion(preview), preview.reevaluation);
    case 'companies':
      return w.change.companies;
    default:
      return '';
  }
}

/**
 * The sites the import switches on, by their names, and when they are collected then; empty when it switches on
 * none. A site without a name keeps its id.
 */
export function switchedOnWords(
  { w, formats }: ArchiveWords,
  preview: ImportPreview,
  sourceNames: Readonly<Record<string, string>>,
): string {
  const sites = preview.switchedOnSources.map((id) => sourceNames[id] ?? id);
  if (sites.length === 0) return '';
  return w.switchedOn({
    sites: formats.list(sites),
    count: sites.length,
    schedule: preview.scheduleEnabled,
  });
}

/** The question before the import, with the counts of the preview and the sites it switches on. */
export function importQuestion(
  words: ArchiveWords,
  preview: ImportPreview,
  file: string,
  sourceNames: Readonly<Record<string, string>> = {},
): Question {
  const question = replacedQuestion(words, preview, file);
  const switchedOn = switchedOnWords(words, preview, sourceNames);
  return switchedOn ? { ...question, text: `${question.text} ${switchedOn}` } : question;
}

/** The question about what the import replaces. */
function replacedQuestion(words: ArchiveWords, preview: ImportPreview, file: string): Question {
  const { w } = words;
  if (preview.scope === 'full') {
    const exported = preview.exportedAt ? exportedWords(words, preview) : '';
    return {
      title: w.question.fullTitle,
      text: w.question.fullText({
        vacancies: stored(preview, 'vacancies')?.stored ?? 0,
        companies: stored(preview, 'companies')?.stored ?? 0,
        runs: stored(preview, 'runs')?.stored ?? 0,
        file,
        exported,
        archived: stored(preview, 'vacancies')?.archive ?? 0,
      }),
      confirm: w.question.fullConfirm,
    };
  }
  const criteria = (stored(preview, 'criteria')?.archive ?? 0) > 0;
  return {
    title: w.question.configTitle,
    text: w.question.configText({
      sources: stored(preview, 'sources')?.archive ?? 0,
      file,
      version: criteria ? nextCriteriaVersion(preview) : null,
      reevaluation: preview.reevaluation,
    }),
    confirm: w.question.configConfirm,
  };
}

/** The line after the import, from what the server wrote. */
export function importedWords(
  { w, formats }: ArchiveWords,
  result: ImportResult,
  preview: ImportPreview,
): string {
  const written = (collection: string) => result.written[collection] ?? 0;
  if (result.scope === 'full') {
    return w.imported.full({
      exported: preview.exportedAt ? formats.dateTime(preview.exportedAt) : null,
      vacancies: written('vacancies'),
      companies: written('companies'),
      runs: written('runs'),
    });
  }
  return w.imported.config({
    sources: written('sources'),
    companies: written('companies'),
    version: written('criteria') === 0 ? null : nextCriteriaVersion(preview),
    reevaluation: preview.reevaluation,
  });
}
