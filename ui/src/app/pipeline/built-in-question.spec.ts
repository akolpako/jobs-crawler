import { de } from '../i18n/de';
import { en, type Catalog } from '../i18n/en';
import { ru } from '../i18n/ru';
import { SETTINGS } from '../settings/ai/ai-testing';
import { builtInQuestion } from './built-in-question';

const ONE_EACH = { filter: 1, rating: 1 };
const ONE_VACANCY_A_STEP = { ...SETTINGS, limits: { vacanciesPerStage: 1, costUsd: 0 } };

function textAtOne(catalog: Catalog): string {
  return builtInQuestion(catalog.pipeline.builtIn.question, ONE_VACANCY_A_STEP, ONE_EACH).text;
}

describe('builtInQuestion', () => {
  it.each([
    [
      'en',
      en,
      'Evaluate with Claude (Anthropic), vacancies a step: up to 1? No money limit is set. The texts of the vacancies and your criteria go to Anthropic. Waiting for the filter: 1, for the rating: 1.',
    ],
    [
      'de',
      de,
      'Mit Claude (Anthropic) bewerten, Stellen pro Schritt: bis zu 1? Kein Geldlimit gesetzt. Die Stellentexte und Ihre Kriterien gehen an Anthropic. Warten auf den Filter: 1, auf das Rating: 1.',
    ],
    [
      'ru',
      ru,
      'Оценить моделью Claude (Anthropic), вакансий на шаг: до 1? Лимит по деньгам не задан. Тексты вакансий и ваши критерии уйдут в Anthropic. Ждут фильтра: 1, рейтинга: 1.',
    ],
  ])(
    'says that no money limit is set and puts every count of 1 after a colon in %s',
    (_language, catalog, text) => {
      expect(textAtOne(catalog)).toBe(text);
    },
  );

  it.each([
    ['en', en, 'The run stops once it has spent $0.01; the last batch may go a little over.'],
    [
      'de',
      de,
      'Der Lauf stoppt, sobald er $0.01 ausgegeben hat; der letzte Stapel kann etwas darüber hinausgehen.',
    ],
    [
      'ru',
      ru,
      'Запуск остановится, когда потратит $0.01; последняя пачка может немного превысить эту сумму.',
    ],
  ])('says when a run with a limit by money stops, in %s', (_language, catalog, sentence) => {
    const withLimit = { ...SETTINGS, limits: { vacanciesPerStage: 1, costUsd: 0.01 } };

    const asked = builtInQuestion(catalog.pipeline.builtIn.question, withLimit, ONE_EACH).text;

    expect(asked).toContain(`1? ${sentence} `);
    expect(asked).not.toContain(catalog.pipeline.builtIn.question.noLimit);
  });

  it.each([
    [
      'en',
      en,
      'Evaluate with Claude (Anthropic), vacancies a step: up to 100? The texts of the vacancies and your criteria go to Anthropic. Waiting for the filter: 1, for the rating: 1.',
    ],
    [
      'de',
      de,
      'Mit Claude (Anthropic) bewerten, Stellen pro Schritt: bis zu 100? Die Stellentexte und Ihre Kriterien gehen an Anthropic. Warten auf den Filter: 1, auf das Rating: 1.',
    ],
    [
      'ru',
      ru,
      'Оценить моделью Claude (Anthropic), вакансий на шаг: до 100? Тексты вакансий и ваши критерии уйдут в Anthropic. Ждут фильтра: 1, рейтинга: 1.',
    ],
  ])(
    'says nothing of money when the settings could not be read, in %s',
    (_language, catalog, text) => {
      expect(builtInQuestion(catalog.pipeline.builtIn.question, null, ONE_EACH).text).toBe(text);
    },
  );
});
