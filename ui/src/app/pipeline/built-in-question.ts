import { ModelSettings } from '../api/model';
import { usd } from '../api/money';
import type { Catalog } from '../i18n/en';
import { Question } from '../shared/confirm/question';

/** How many vacancies wait for each step of the evaluation. */
export interface Queues {
  readonly filter: number;
  readonly rating: number;
}

/**
 * The question before a built-in run: up to how many vacancies a step and how much money, that the texts go to the
 * provider, and the queues. Without the settings (they could not be read) it names the server's default of 100
 * vacancies and says nothing of money: the user may have set a limit, or none.
 */
export function builtInQuestion(
  w: Catalog['pipeline']['builtIn']['question'],
  settings: ModelSettings | null,
  queues: Queues,
): Question {
  const vacancies = settings?.limits.vacanciesPerStage ?? DEFAULT_VACANCIES;
  const money = !settings
    ? null
    : settings.limits.costUsd > 0
      ? w.stops(usd(settings.limits.costUsd))
      : w.noLimit;
  return {
    title: w.title,
    text: `${w.text(vacancies, money)} ${w.queues(queues.filter, queues.rating)}`,
    link: { ...w.settings, path: '/settings/ai' },
    confirm: w.confirm,
  };
}

const DEFAULT_VACANCIES = 100;
