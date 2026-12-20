import { blockedWords, pauseWords } from './cooldown-words';
import { at, pause, source } from './test-data';
import { de } from '../i18n/de';
import { en } from '../i18n/en';
import { Formats } from '../i18n/i18n';
import { ru } from '../i18n/ru';

describe('blockedWords', () => {
  it('counts the blocks in a row of a source cooling down', () => {
    expect(
      blockedWords(
        en.collect,
        source('linkedin', {
          nextRunAt: '2026-11-22T03:10:00Z',
          nextRunReason: 'blocked',
          blockedInARow: 2,
        }),
      ),
    ).toBe('blocked 2× in a row');
  });

  it('says nothing when the interval holds the next run', () => {
    expect(
      blockedWords(
        en.collect,
        source('jobsch', { nextRunAt: '2026-11-22T03:10:00Z', nextRunReason: 'interval' }),
      ),
    ).toBeNull();
  });

  it('says nothing when the source may run now', () => {
    expect(blockedWords(en.collect, source('jobsch'))).toBeNull();
  });
});

describe('pauseWords', () => {
  const NOON = new Date(at(12));
  const EN = { w: en.collect, f: new Formats('en-GB') };
  const INTERVAL = pause();
  const BLOCKED = pause({ reason: 'blocked', blockedInARow: 2 });

  it.each([
    [
      'en-GB',
      en,
      'The last run of LinkedIn was less than 6 hours ago. It can start again from 18:00.',
    ],
    [
      'ru',
      ru,
      'LinkedIn: последний запуск был меньше 6 часов назад. Снова запустить можно с 18:00.',
    ],
    [
      'de',
      de,
      'Der letzte Lauf von LinkedIn ist weniger als 6 Stunden her. Ein neuer Start ist ab 18:00 möglich.',
    ],
  ])('says how long ago a source last ran and from when it can start: %s', (locale, t, text) => {
    const words = { w: t.collect, f: new Formats(locale) };

    expect(pauseWords(words, 'LinkedIn', INTERVAL, NOON)).toBe(text);
  });

  it.each([
    ['en-GB', en, 'LinkedIn is paused until 18:00: the site blocked requests.'],
    ['ru', ru, 'LinkedIn на паузе до 18:00: сайт блокировал запросы.'],
    ['de', de, 'LinkedIn pausiert bis 18:00: Die Seite hat Anfragen blockiert.'],
  ])('says that the site blocked requests and until when: %s', (locale, t, text) => {
    const words = { w: t.collect, f: new Formats(locale) };

    expect(pauseWords(words, 'LinkedIn', BLOCKED, NOON)).toBe(text);
  });

  it.each([
    [60, 'less than 1 hour ago'],
    [90, 'less than 90 minutes ago'],
    [1, 'less than 1 minute ago'],
  ])('writes an interval of %i minutes in whole hours or minutes', (minIntervalMinutes, text) => {
    expect(pauseWords(EN, 'LinkedIn', pause({ minIntervalMinutes }), NOON)).toContain(text);
  });

  it('gives the day of a pause that ends on another day', () => {
    const tomorrow = pause({ allowedFrom: at(3, 0, 17) });

    expect(pauseWords(EN, 'LinkedIn', tomorrow, NOON)).toContain('from 17 Nov 2026, 03:00.');
  });
});
