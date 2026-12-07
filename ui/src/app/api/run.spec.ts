import { de } from '../i18n/de';
import { en } from '../i18n/en';
import { ru } from '../i18n/ru';
import { runMarkHint, runMarkWord } from './run';

const MARKS = en.shared.runMarks;

describe('the marks of a run', () => {
  it('are in words of the catalog', () => {
    expect([runMarkWord(MARKS, 'blocked'), runMarkHint(MARKS, 'blocked')]).toEqual([
      'Blocked by the site',
      'The source refused the requests.',
    ]);
  });

  it('name the stop by the site check in three languages', () => {
    expect(
      [en, ru, de].map((catalog) => runMarkWord(catalog.shared.runMarks, 'throttled')),
    ).toEqual([
      'Stopped by the site check',
      'Остановлен проверкой сайта',
      'Von der Prüfung der Seite gestoppt',
    ]);
  });

  it('spell out a mark the catalog does not know by its key, without a hint', () => {
    expect([runMarkWord(MARKS, 'new_mark'), runMarkHint(MARKS, 'new_mark')]).toEqual([
      'New mark',
      '',
    ]);
  });
});
