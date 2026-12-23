import { Run } from '../api/run';
import { Formats } from '../i18n/i18n';
import { CATALOGS, formatsIn } from '../i18n/i18n-testing';
import { en } from '../i18n/en';
import { sourceToday } from './source-today';
import { at, run, source } from './test-data';

const NINE = new Date(at(9));
const WORDS = { t: en, f: new Formats('en-GB') };

const WAITING = source('linkedin', { nextRunAt: at(12) });
const FREE = source('linkedin');

function blocked(searchPage: number | null): Run {
  return run({
    source: 'linkedin',
    marks: ['blocked'],
    refusal: { request: 5, secondsFromStart: 40, headers: [], searchPage, status: 429 },
  });
}

const note = (last: Run, held = WAITING) => sourceToday(WORDS, held, last, NINE).note;

describe('sourceToday', () => {
  it('names the search page of a block and when the source may run again', () => {
    expect(note(blocked(2))).toBe('blocked on page 2 · retry after 12:00');
    expect(note(blocked(2), FREE)).toBe('blocked on page 2');
  });

  it('says only when to retry for a block the server gives no page for', () => {
    expect(note(blocked(null))).toBe('retry after 12:00');
    expect(note(run({ source: 'linkedin', marks: ['blocked'] }))).toBe('retry after 12:00');
    expect(note(blocked(null), FREE)).toBe('blocked');
  });

  it('keeps the word of a run that stopped for another reason', () => {
    const throttled = { ...blocked(2), marks: ['throttled' as const] };

    expect(note(throttled)).toBe('stopped · retry after 12:00');
  });

  it('says that the user stopped the last run, and keeps a block over it', () => {
    const stopped = run({ source: 'linkedin', marks: ['stopped'] });

    expect(note(stopped)).toBe('Stopped by you');
    expect(note({ ...blocked(2), marks: ['blocked', 'stopped'] })).toBe(
      'blocked on page 2 · retry after 12:00',
    );
  });

  it.each([
    ['ru', 'заблокирован на странице 2 · повтор после 12:00', 'повтор после 12:00'],
    ['de', 'gesperrt auf Seite 2 · erneut nach 12:00', 'erneut nach 12:00'],
  ] as const)('speaks %s', (language, paged, unpaged) => {
    const words = { t: CATALOGS[language], f: formatsIn(language) };

    expect(sourceToday(words, WAITING, blocked(2), NINE).note).toBe(paged);
    expect(sourceToday(words, WAITING, blocked(null), NINE).note).toBe(unpaged);
  });
});
