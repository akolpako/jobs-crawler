import { row } from './test-data';
import { en } from '../i18n/en';
import { ru } from '../i18n/ru';
import { Formats } from '../i18n/i18n';
import { languageWords, listNamed, salary, vacancyFacts } from './review-view';

describe('languageWords', () => {
  it.each([
    ['de: Fluent', 'German (fluent)'],
    ['de: Fluent, en: Basic knowledge', 'German (fluent), English (basic knowledge)'],
    ['fr: Native language', 'French (native language)'],
    ['English', 'English'],
    ['English, German a plus', 'English, German a plus'],
  ])('reads %j as %j', (language, words) => {
    expect(languageWords(new Formats('en-GB'), language)).toBe(words);
  });
});

describe('in Russian', () => {
  it("names a list by its key, the server's name for a key the catalog lacks", () => {
    const band = { key: 'green', name: 'Green', rule: 'Score 80 to 100', count: 0, rows: [] };
    const old = { key: 'A', name: 'Group A', rule: '', count: 0, rows: [] };

    expect([listNamed(ru.review, band), listNamed(ru.review, old)]).toEqual([
      { ...band, name: 'Зелёные', rule: 'Балл от 80 до 100' },
      old,
    ]);
  });

  it('labels the facts of a vacancy', () => {
    const facts = vacancyFacts({ t: ru, f: new Formats('ru') }, row(), (id) => id);

    expect(facts.map((fact) => [fact.label, fact.value])).toContainEqual([
      'Опубликована',
      new Formats('ru').dayMonth(row().postedAt!),
    ]);
  });
});

describe('salary', () => {
  const attrs = { ...row().attrs, salaryFrom: null, salaryTo: null, currency: null };

  it.each([
    [{ salaryFrom: 24000, salaryTo: 30000, currency: 'EUR' }, 'EUR 24–30k'],
    [{ salaryFrom: 24000, salaryTo: null, currency: 'EUR' }, 'EUR from 24k'],
    [{ salaryFrom: null, salaryTo: 135000, currency: 'CHF' }, 'CHF up to 135k'],
    [{ salaryFrom: 120000, salaryTo: 135000, currency: null }, '120–135k'],
    [{ salaryFrom: 120000, salaryTo: null, currency: null }, 'from 120k'],
  ])('writes %j as %j', (pay, text) => {
    expect(salary(en.review, { ...attrs, ...pay })).toBe(text);
  });

  it('is absent without a salary', () => {
    expect(salary(en.review, attrs)).toBeNull();
  });

  it('puts the currency before the words of the catalog in Russian', () => {
    expect(salary(ru.review, { ...attrs, salaryFrom: 24000, currency: 'EUR' })).toBe('EUR от 24k');
  });
});
