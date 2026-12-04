import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { I18n } from './i18n';

describe('I18n', () => {
  let i18n: I18n;

  beforeEach(() => {
    i18n = TestBed.inject(I18n);
  });

  afterEach(() => document.documentElement.setAttribute('lang', 'en'));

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
    ['when the server does not answer', () => Promise.reject(new HttpErrorResponse({ status: 0 }))],
    ['with a language it does not know', () => Promise.resolve({ language: 'fr' })],
  ])('starts in English %s', async (_case, settings) => {
    await i18n.follow(settings());

    expect(i18n.language()).toBe('en');
    expect(document.documentElement.lang).toBe('en');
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

  it('formats a moment as the app always did in English', () => {
    expect(i18n.formats().dateTime(new Date(2026, 10, 16, 6, 0))).toBe('16 Nov 2026, 06:00');
  });
});
