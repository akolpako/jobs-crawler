import { CONFIG_PREVIEW, FULL_PREVIEW, SITE_NAMES } from './archive-testing';
import {
  collectionName,
  configChange,
  importedWords,
  importQuestion,
  switchedOnWords,
} from './archive-words';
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

  it.each([
    [
      'en',
      ['jobsch'],
      true,
      'The import switches on jobs.ch. It will be collected on the schedule by itself.',
    ],
    [
      'en',
      ['jobsch', 'linkedin'],
      true,
      'The import switches on jobs.ch and LinkedIn. They will be collected on the schedule by themselves.',
    ],
    [
      'en',
      ['jobsch'],
      false,
      'The import switches on jobs.ch. It is collected only when you start a collection.',
    ],
    [
      'en',
      ['jobsch', 'linkedin'],
      false,
      'The import switches on jobs.ch and LinkedIn. They are collected only when you start a collection.',
    ],
    [
      'de',
      ['jobsch'],
      true,
      'Der Import schaltet jobs.ch ein. Von dieser Seite wird nach Zeitplan von selbst gesammelt.',
    ],
    [
      'de',
      ['jobsch', 'linkedin'],
      false,
      'Der Import schaltet jobs.ch und LinkedIn ein. Von diesen Seiten wird nur gesammelt, wenn Sie eine Sammlung starten.',
    ],
    [
      'ru',
      ['jobsch'],
      true,
      'Загрузка включит jobs.ch. Вакансии с него будут собираться сами по расписанию.',
    ],
    [
      'ru',
      ['jobsch', 'linkedin'],
      false,
      'Загрузка включит jobs.ch и LinkedIn. Вакансии с них собираются, только когда вы запускаете сбор.',
    ],
  ] as const)('names in %s the sites %j, on schedule %s', (language, sites, schedule, said) => {
    const words = { w: CATALOGS[language].settings.archive, formats: formatsIn(language) };
    const preview = {
      ...CONFIG_PREVIEW,
      switchedOnSources: [...sites],
      scheduleEnabled: schedule,
    };

    expect(switchedOnWords(words, preview, SITE_NAMES)).toBe(said);
  });

  it('keeps the id of a site without a name', () => {
    const preview = { ...CONFIG_PREVIEW, switchedOnSources: ['jobsch'] };

    expect(switchedOnWords(WORDS, preview, {})).toContain('switches on jobsch.');
  });

  it('says nothing of sites when the import switches on none', () => {
    const scheduled = { ...CONFIG_PREVIEW, scheduleEnabled: true };

    expect(switchedOnWords(WORDS, scheduled, SITE_NAMES)).toBe('');
    expect(importQuestion(WORDS, scheduled, 'jobs-config.zip', SITE_NAMES).text).toMatch(
      /Vacancies stay\.$/,
    );
  });

  it.each([CONFIG_PREVIEW, FULL_PREVIEW])(
    'adds the sites to the question before a $scope import',
    (preview) => {
      const switching = { ...preview, switchedOnSources: ['jobsch'], scheduleEnabled: true };

      expect(importQuestion(WORDS, switching, 'jobs.zip', SITE_NAMES).text).toBe(
        `${importQuestion(WORDS, preview, 'jobs.zip').text} The import switches on jobs.ch. It will be collected on the schedule by itself.`,
      );
    },
  );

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
