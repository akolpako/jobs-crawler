import { CollectionCount, ImportPreview, ImportResult } from '../api/archive';
import { Question } from '../shared/confirm/question';

const AT = new Intl.DateTimeFormat('en-GB', { dateStyle: 'medium', timeStyle: 'short' });

/** The collections of the export in words; one the UI does not know yet keeps its name. */
const NAMES: Readonly<Record<string, string>> = {
  vacancies: 'Vacancies',
  applications: 'Applications',
  duplicate_decisions: 'Duplicate decisions',
  runs: 'Runs',
  rule_proposals: 'Proposals',
  criteria: 'Criteria versions',
  settings: 'Settings',
  sources: 'Sources',
  companies: 'Companies',
  company_logos: 'Company logos',
  place_aliases: 'Spellings of places',
  places: 'Places',
  town_files: 'Town files',
  towns: 'Towns',
  request_budget: 'Request budget',
};

/** `1 204`: the thousands apart with a space, as everywhere in the app. */
export function count(value: number): string {
  return value.toLocaleString('en').replace(/,/g, ' ');
}

export function collectionName(collection: string): string {
  return NAMES[collection] ?? collection;
}

export function scopeName(preview: ImportPreview): string {
  return preview.scope === 'full' ? 'Whole database' : 'Configuration';
}

/** `exported 20 Nov 2026, 07:12`; empty when the manifest gives no time. */
export function exportedWords(preview: ImportPreview): string {
  return preview.exportedAt ? `exported ${AT.format(new Date(preview.exportedAt))}` : '';
}

function stored(preview: ImportPreview, collection: string): CollectionCount | undefined {
  return preview.collections.find((counted) => counted.collection === collection);
}

/** Criteria versions are numbered from 1 and never removed: the next one follows the count. */
function nextCriteriaVersion(preview: ImportPreview): number {
  return (stored(preview, 'criteria')?.stored ?? 0) + 1;
}

function vacanciesWords(n: number, verb: [string, string]): string {
  return `${count(n)} evaluated ${n === 1 ? 'vacancy' : 'vacancies'} ${n === 1 ? verb[0] : verb[1]}`;
}

/** What a configuration import does to one of its collections. */
export function configChange(preview: ImportPreview, counted: CollectionCount): string {
  switch (counted.collection) {
    case 'settings':
      return 'replaced by the file';
    case 'sources':
      return 'those of the file replace yours of the same name; others stay';
    case 'criteria':
      if (counted.archive === 0) return 'none in the file: the criteria stay';
      return preview.reevaluation === 0
        ? `saved as version ${nextCriteriaVersion(preview)}; nothing is evaluated again`
        : `saved as version ${nextCriteriaVersion(preview)}; ${vacanciesWords(preview.reevaluation, ['is', 'are'])} evaluated again`;
    case 'companies':
      return 'only those not known by name or alias are added';
    default:
      return '';
  }
}

function storedWords(
  preview: ImportPreview,
  collection: string,
  one: string,
  many: string,
): string {
  const n = stored(preview, collection)?.stored ?? 0;
  return `${count(n)} ${n === 1 ? one : many}`;
}

/** The question before the import, with the counts of the preview. */
export function importQuestion(preview: ImportPreview, file: string): Question {
  if (preview.scope === 'full') {
    const archived = stored(preview, 'vacancies')?.archive ?? 0;
    const exported = preview.exportedAt ? `${exportedWords(preview)}: ` : '';
    return {
      title: 'Replace the whole database?',
      text:
        `The ${storedWords(preview, 'vacancies', 'vacancy', 'vacancies')}, ` +
        `${storedWords(preview, 'companies', 'company', 'companies')}, ${storedWords(preview, 'runs', 'run', 'runs')} ` +
        `and everything else stored now are deleted, and those of ${file} ` +
        `(${exported}${count(archived)} ${archived === 1 ? 'vacancy' : 'vacancies'}) take their place. This cannot be undone.`,
      confirm: 'Replace the database',
    };
  }
  const sources = stored(preview, 'sources')?.archive ?? 0;
  const criteria = (stored(preview, 'criteria')?.archive ?? 0) > 0;
  const evaluated = criteria
    ? `, its criteria become version ${nextCriteriaVersion(preview)}` +
      (preview.reevaluation === 0
        ? ''
        : ` and ${vacanciesWords(preview.reevaluation, ['goes', 'go'])} back to the checks`)
    : '';
  return {
    title: 'Import the configuration?',
    text:
      `The settings and the ${sources === 1 ? 'source' : `${sources} sources`} of ${file} replace yours${evaluated}; ` +
      'companies you do not have yet are added. Vacancies stay.',
    confirm: 'Import the configuration',
  };
}

/** The line after the import, from what the server wrote. */
export function importedWords(result: ImportResult, preview: ImportPreview): string {
  const written = (collection: string) => result.written[collection] ?? 0;
  if (result.scope === 'full') {
    const exported = preview.exportedAt
      ? ` exported ${AT.format(new Date(preview.exportedAt))}`
      : ' of the file';
    return (
      `Imported. The database is the one${exported}: ${count(written('vacancies'))} vacancies, ` +
      `${count(written('companies'))} companies, ${count(written('runs'))} runs. The app reloads to show it…`
    );
  }
  const sources = written('sources');
  const companies = written('companies');
  const criteria =
    written('criteria') === 0
      ? ''
      : `, the criteria saved as version ${nextCriteriaVersion(preview)}` +
        (preview.reevaluation === 0
          ? ''
          : ` (${vacanciesWords(preview.reevaluation, ['goes', 'go'])} back to the checks)`);
  return (
    `Imported the configuration: the settings and ${sources === 1 ? '1 source' : `${sources} sources`} replaced${criteria}, ` +
    `${companies === 0 ? 'no companies' : companies === 1 ? '1 company' : `${count(companies)} companies`} added.`
  );
}
