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
      'Evaluate with Claude (Anthropic), vacancies a step: up to 1? The texts of the vacancies and your criteria go to Anthropic. Waiting for the filter: 1, for the rating: 1.',
    ],
    [
      'de',
      de,
      'Mit Claude (Anthropic) bewerten, Stellen pro Schritt: bis zu 1? Die Stellentexte und Ihre Kriterien gehen an Anthropic. Warten auf den Filter: 1, auf das Rating: 1.',
    ],
    [
      'ru',
      ru,
      'Оценить моделью Claude (Anthropic), вакансий на шаг: до 1? Тексты вакансий и ваши критерии уйдут в Anthropic. Ждут фильтра: 1, рейтинга: 1.',
    ],
  ])('puts every count of 1 after a colon in %s', (_language, catalog, text) => {
    expect(textAtOne(catalog)).toBe(text);
  });
});
