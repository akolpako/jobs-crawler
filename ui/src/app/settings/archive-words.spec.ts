import { CONFIG_PREVIEW, FULL_PREVIEW } from './archive-testing';
import { collectionName, configChange, importedWords, importQuestion } from './archive-words';
import { CATALOGS, formatsIn } from '../i18n/i18n-testing';

const WORDS = { w: CATALOGS.en.settings.archive, formats: formatsIn('en') };

describe('archive words', () => {
  it('names a collection in words and keeps the name of one it does not know', () => {
    expect(collectionName(WORDS, 'place_aliases')).toBe('Spellings of places');
    expect(collectionName(WORDS, 'new_things')).toBe('new_things');
  });

  it('says what a configuration import does to its criteria', () => {
    expect(configChange(WORDS, CONFIG_PREVIEW, CONFIG_PREVIEW.collections[2])).toBe(
      'saved as version 8; 86 evaluated vacancies are evaluated again',
    );
  });

  it('says that criteria of the same rules evaluate nothing again', () => {
    const same = { ...CONFIG_PREVIEW, reevaluation: 0 };

    expect(configChange(WORDS, same, same.collections[2])).toBe(
      'saved as version 8; nothing is evaluated again',
    );
  });

  it('asks before a whole database with what is deleted and what comes', () => {
    const question = importQuestion(WORDS, FULL_PREVIEW, 'jobs-full-2026-11-20.zip');

    expect(question.title).toBe('Replace the whole database?');
    expect(question.text).toContain(
      'The 1 311 vacancies, 330 companies, 236 runs and everything else stored now are deleted, and those of jobs-full-2026-11-20.zip (exported 20 Nov 2026',
    );
    expect(question.text).toContain(': 1 204 vacancies) take their place. This cannot be undone.');
    expect(question.confirm).toBe('Replace the database');
  });

  it('asks before a configuration with the version and the vacancies evaluated again', () => {
    expect(importQuestion(WORDS, CONFIG_PREVIEW, 'jobs-config.zip')).toEqual({
      title: 'Import the configuration?',
      text: 'The settings and the 3 sources of jobs-config.zip replace yours, its criteria become version 8 and 86 evaluated vacancies go back to the checks; companies you do not have yet are added. Vacancies stay.',
      confirm: 'Import the configuration',
    });
  });

  it('says what a configuration import wrote', () => {
    expect(
      importedWords(
        WORDS,
        {
          scope: 'config',
          schemaVersion: 4,
          written: { settings: 1, sources: 3, criteria: 1, companies: 2 },
        },
        CONFIG_PREVIEW,
      ),
    ).toBe(
      'Imported the configuration: the settings and 3 sources replaced, the criteria saved as version 8 (86 evaluated vacancies go back to the checks), 2 companies added.',
    );
  });

  it('says that the app reloads after a whole database', () => {
    expect(
      importedWords(
        WORDS,
        {
          scope: 'full',
          schemaVersion: 4,
          written: { vacancies: 1204, companies: 312, runs: 214 },
        },
        FULL_PREVIEW,
      ),
    ).toMatch(
      /^Imported\. The database is the one exported 20 Nov 2026, .*: 1 204 vacancies, 312 companies, 214 runs\. The app reloads to show it…$/,
    );
  });
});
