import { row } from './test-data';
import { ru } from '../i18n/ru';
import { Formats } from '../i18n/i18n';
import { languageWords, listNamed, vacancyFacts } from './review-view';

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
