import { ModelOptions, ModelPlan, ProviderKind } from '../api/model';
import { de } from '../i18n/de';
import { en, type Catalog } from '../i18n/en';
import { ru } from '../i18n/ru';
import {
  ANTHROPIC,
  BALANCED,
  fixedTask,
  offChoice,
  OPTIONS,
  SONNET,
  withTasks,
} from '../settings/ai/plan-testing';
import { builtInQuestion } from './built-in-question';

const ONE_EACH = { filter: 1, rating: 1 };
const NO_LIMIT: ModelPlan = { ...BALANCED, limits: { vacanciesPerStage: 1, costUsd: 0 } };
const OTHER = 'openai' as ProviderKind;
const OPENAI = { ...ANTHROPIC, provider: OTHER, name: 'OpenAI' };
const TWO_PROVIDERS: ModelOptions = { ...OPTIONS, providers: [ANTHROPIC, OPENAI] };

function asked(catalog: Catalog, plan: ModelPlan | null, options: ModelOptions | null): string {
  return builtInQuestion(catalog, plan, options, ONE_EACH).text;
}

describe('builtInQuestion', () => {
  it.each([
    [
      'en',
      en,
      'Evaluate with Anthropic, vacancies a step: up to 1? No money limit is set. Anthropic gets vacancy texts, your criteria, company names. Waiting for the filter: 1, for the rating: 1.',
    ],
    [
      'de',
      de,
      'Mit Modellen von Anthropic bewerten, Stellen pro Schritt: bis zu 1? Kein Geldlimit gesetzt. Anthropic bekommt Stellentexte, Ihre Kriterien, Firmennamen. Warten auf den Filter: 1, auf das Rating: 1.',
    ],
    [
      'ru',
      ru,
      'Оценить моделями Anthropic, вакансий на шаг: до 1? Лимит по деньгам не задан. Anthropic получает тексты вакансий, ваши критерии, названия компаний. Ждут фильтра: 1, рейтинга: 1.',
    ],
  ])('names the provider and what goes to it in %s', (_language, catalog, text) => {
    expect(asked(catalog, NO_LIMIT, OPTIONS)).toBe(text);
  });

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
    const withLimit = { ...BALANCED, limits: { vacanciesPerStage: 1, costUsd: 0.01 } };

    const text = asked(catalog, withLimit, OPTIONS);

    expect(text).toContain(`1? ${sentence} `);
    expect(text).not.toContain(catalog.pipeline.builtIn.question.noLimit);
  });

  it('names each provider with only what its own tasks send', () => {
    const plan = withTasks(
      NO_LIMIT,
      fixedTask('company_briefs', SONNET.id, 'medium', OTHER),
      offChoice('rejection_check'),
    );

    const text = asked(en, plan, TWO_PROVIDERS);

    expect(text).toContain('Evaluate with Anthropic and OpenAI, ');
    expect(text).toContain('Anthropic gets vacancy texts, your criteria, company names.');
    expect(text).toContain('OpenAI gets company names.');
  });

  it('names no provider of a task which is off or of Prepare', () => {
    const plan = withTasks(
      NO_LIMIT,
      offChoice('company_briefs'),
      fixedTask('cv_review', SONNET.id, 'medium', OTHER),
    );

    expect(asked(en, plan, TWO_PROVIDERS)).not.toContain('OpenAI');
  });

  it.each([
    [
      'en',
      en,
      'Evaluate with your AI models, vacancies a step: up to 100? The texts of the vacancies and your criteria go to the providers of these models. Waiting for the filter: 1, for the rating: 1.',
    ],
    [
      'de',
      de,
      'Mit Modellen von Ihren Anbietern bewerten, Stellen pro Schritt: bis zu 100? Die Stellentexte und Ihre Kriterien gehen an die Anbieter dieser Modelle. Warten auf den Filter: 1, auf das Rating: 1.',
    ],
    [
      'ru',
      ru,
      'Оценить моделями ваших провайдеров ИИ, вакансий на шаг: до 100? Тексты вакансий и ваши критерии уйдут провайдерам этих моделей. Ждут фильтра: 1, рейтинга: 1.',
    ],
  ])(
    'says nothing of money or providers when the plan could not be read, in %s',
    (_language, catalog, text) => {
      expect(asked(catalog, null, OPTIONS)).toBe(text);
    },
  );

  it('keeps the limits and names no provider when the options could not be read', () => {
    expect(asked(en, NO_LIMIT, null)).toContain(
      'Evaluate with your AI models, vacancies a step: up to 1? No money limit is set.',
    );
  });
});
