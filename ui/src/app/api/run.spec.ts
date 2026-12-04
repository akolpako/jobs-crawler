import { en } from '../i18n/en';
import { runMarkHint, runMarkWord } from './run';

const MARKS = en.shared.runMarks;

describe('the marks of a run', () => {
  it('are in words of the catalog', () => {
    expect([runMarkWord(MARKS, 'blocked'), runMarkHint(MARKS, 'blocked')]).toEqual([
      'Blocked by the site',
      'The source refused the requests.',
    ]);
  });

  it('spell out a mark the catalog does not know by its key, without a hint', () => {
    expect([runMarkWord(MARKS, 'new_mark'), runMarkHint(MARKS, 'new_mark')]).toEqual([
      'New mark',
      '',
    ]);
  });
});
