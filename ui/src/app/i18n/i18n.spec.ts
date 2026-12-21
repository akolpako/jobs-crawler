import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { Formats, I18n } from './i18n';
import { CATALOGS } from './i18n-testing';

describe('I18n', () => {
  let i18n: I18n;

  beforeEach(() => {
    i18n = TestBed.inject(I18n);
  });

  afterEach(() => {
    document.documentElement.setAttribute('lang', 'en');
    localStorage.clear();
  });

  function noAnswer(): Promise<never> {
    return Promise.reject(new HttpErrorResponse({ status: 0 }));
  }

  function notFound(): Promise<never> {
    return Promise.reject(new HttpErrorResponse({ status: 404, statusText: 'Not Found' }));
  }

  it('is English before anything is read', () => {
    expect(i18n.language()).toBe('en');
    expect(i18n.t().screens.review).toBe('Review');
  });

  it('starts in the language of the settings', async () => {
    await i18n.follow(Promise.resolve({ language: 'ru' }));

    expect(i18n.language()).toBe('ru');
    expect(i18n.t().screens.review).toBe('Просмотр');
    expect(document.documentElement.lang).toBe('ru');
  });

  it.each([
    ['without settings', notFound],
    ['when the server does not answer and no language was read before', noAnswer],
    ['with a language it does not know', () => Promise.resolve({ language: 'fr' })],
  ])('starts in English %s', async (_case, settings) => {
    await i18n.follow(settings());

    expect(i18n.language()).toBe('en');
    expect(document.documentElement.lang).toBe('en');
  });

  it('keeps the language last read when the server does not answer', async () => {
    await i18n.follow(Promise.resolve({ language: 'ru' }));
    const reloaded = TestBed.resetTestingModule().inject(I18n);

    await reloaded.follow(noAnswer());

    expect(reloaded.language()).toBe('ru');
  });

  it('starts in English without settings even after another language was read', async () => {
    await i18n.use('de');

    await i18n.follow(notFound());

    expect(i18n.language()).toBe('en');
  });

  it('switches the texts, the formats and the language of the page', async () => {
    await i18n.use('de');

    expect(i18n.t().settings.parts.language).toBe('Sprache');
    expect(i18n.formats().languageName('en')).toBe('Englisch');
    expect(document.documentElement.lang).toBe('de');
  });

  it('names languages capitalised in the language of the interface', async () => {
    expect(i18n.formats().languageName('de')).toBe('German');

    await i18n.use('ru');

    expect(i18n.formats().languageName('en')).toBe('Английский');
    expect(i18n.formats().languageName('??')).toBe('??');
  });

  it('names countries by their code in the language of the interface', async () => {
    expect(i18n.formats().countryName('ES', 'Spain')).toBe('Spain');

    await i18n.use('ru');
    expect(i18n.formats().countryName('ES', 'Spain')).toBe('Испания');

    await i18n.use('de');
    expect(i18n.formats().countryName('ES', 'Spain')).toBe('Spanien');
    expect(i18n.formats().countryName('es', 'Spain')).toBe('Spanien');
  });

  it('keeps the name it was given for a code that is no country', () => {
    expect(i18n.formats().countryName('??', 'Nowhere')).toBe('Nowhere');
    expect(i18n.formats().countryName('XX', 'Nowhere')).toBe('Nowhere');
  });

  it('formats a moment as the app always did in English', () => {
    expect(i18n.formats().dateTime(new Date(2026, 10, 16, 6, 0))).toBe('16 Nov 2026, 06:00');
  });

  it('formats days the way the app always did in English', () => {
    const at = new Date(2026, 10, 16, 6, 0);

    expect(i18n.formats().dayMonth(at)).toBe('16 Nov');
    expect(i18n.formats().dayTime(at)).toBe('16 Nov, 06:00');
    expect(i18n.formats().longDay(at)).toBe('Monday 16 November');
  });

  it('formats days in Russian', async () => {
    await i18n.use('ru');

    expect(i18n.formats().longDay(new Date(2026, 10, 16, 6, 0))).toBe('понедельник, 16 ноября');
  });

  it('joins a list with a last "and" in the language of the interface', async () => {
    const list = (formats: Formats) =>
      [['a'], ['a', 'b'], ['a', 'b', 'c']].map((names) => formats.list(names));

    expect(list(i18n.formats())).toEqual(['a', 'a and b', 'a, b and c']);
    await i18n.use('ru');
    expect(list(i18n.formats())).toEqual(['a', 'a и b', 'a, b и c']);
  });
});

describe('the counts of the catalogs', () => {
  it.each([
    ['en', 'Show all 12 000'],
    ['ru', 'Показать все: 12\u00a0000'],
    ['de', 'Alle 12.000 zeigen'],
  ] as const)('are written by the formats of %s', (language, text) => {
    expect(CATALOGS[language].settings.titleAudit.showAll(12000)).toBe(text);
  });

  it.each([
    [21, '21 час'],
    [1200, '1\u00a0200 часов'],
  ])('take the Russian form of %i', (count, text) => {
    expect(CATALOGS.ru.settings.schedule.hours(count)).toBe(text);
  });
});

describe('a date at the end of a sentence', () => {
  it.each([
    ['ru', CATALOGS.ru.prepare.pane.shortlistedOn('21 нояб.'), 'В шорт-листе с 21 нояб.'],
    ['ru', CATALOGS.ru.review.rejectedOn('дубль', '4 дек.'), 'Отклонена: дубль, 4 дек.'],
    [
      'ru',
      CATALOGS.ru.applied.register.storedText('A', 'B', '4 дек.'),
      'Уже записан: A, B, отправлен 4 дек.',
    ],
    ['de', CATALOGS.de.prepare.pane.shortlistedOn('21. Nov.'), 'Ausgewählt 21. Nov.'],
    ['ru', CATALOGS.ru.prepare.pane.shortlistedOn('21 мая'), 'В шорт-листе с 21 мая.'],
    ['de', CATALOGS.de.prepare.pane.closedOn('3. Dez.'), 'Geschlossen 3. Dez.'],
  ])('ends with one dot in %s: %s', (_language, text, expected) => {
    expect(text).toBe(expected);
  });
});

describe('the badges of the bands', () => {
  it.each(['en', 'ru', 'de'] as const)(
    'differ without colour and read as no digit in %s',
    (language) => {
      const marks = Object.values(CATALOGS[language].review.bandMarks);

      expect(new Set(marks).size).toBe(3);
      expect(marks.filter((mark) => /^[ЗзОо0-9]$/.test(mark))).toEqual([]);
    },
  );
});

function texts(value: unknown): string[] {
  if (typeof value === 'string') return [value];
  if (typeof value === 'function') return [String(value)];
  if (value && typeof value === 'object') return Object.values(value).flatMap(texts);
  return [];
}

describe('the Russian catalog', () => {
  const ru = texts(CATALOGS.ru);

  it('names the title filter one way', () => {
    expect(ru.filter((text) => /фильтр\S* заголовк/i.test(text))).toEqual([]);
  });

  it('names a merge one way', () => {
    expect(ru.filter((text) => /слит|слить|слия/i.test(text))).toEqual([]);
  });
});

describe('the German catalog', () => {
  it('names the CV one way', () => {
    expect(texts(CATALOGS.de).filter((text) => /\bCVs?\b/.test(text))).toEqual([]);
  });
});
