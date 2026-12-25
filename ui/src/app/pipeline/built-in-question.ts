import { ModelOptions, ModelPlan } from '../api/model';
import { usd } from '../api/money';
import type { Catalog } from '../i18n/en';
import { toDraft } from '../settings/ai/plan-draft';
import { chosenModel, isLeftToAgent, isReady, sentTo } from '../settings/ai/task-models';
import { Question } from '../shared/confirm/question';

/** How many vacancies wait for each step of the evaluation. */
export interface Queues {
  readonly filter: number;
  readonly rating: number;
}

/**
 * The question before a built-in run: the providers of the models the run will use and what goes to each, up to how
 * many vacancies a step and how much money, and the queues. Without the plan (it could not be read) it names the
 * server's default of 100 vacancies and says nothing of money: the user may have set a limit, or none. Without the
 * plan or the options it names no provider.
 */
export function builtInQuestion(
  t: Catalog,
  plan: ModelPlan | null,
  options: ModelOptions | null,
  queues: Queues,
): Question {
  const w = t.pipeline.builtIn.question;
  const vacancies = plan?.limits.vacanciesPerStage ?? DEFAULT_VACANCIES;
  const money = !plan
    ? null
    : plan.limits.costUsd > 0
      ? w.stops(usd(plan.limits.costUsd))
      : w.noLimit;
  const receivers = plan && options ? receiversOf(plan, options) : [];
  const names = receivers.length > 0 ? w.and(receivers.map((receiver) => receiver.name)) : null;
  const gets =
    receivers.length > 0
      ? receivers.map(({ name, sent }) =>
          w.gets(name, sent.map((kind) => t.settings.aiPlan.sent[kind]).join(', ')),
        )
      : [w.unknownGets];
  return {
    title: w.title,
    text: [w.text(names, vacancies, money), ...gets, w.queues(queues.filter, queues.rating)].join(
      ' ',
    ),
    link: { ...w.settings, path: '/settings/ai' },
    confirm: w.confirm,
  };
}

/** The providers a run of Evaluate asks: those of the tasks which have a model now, with a key they can use. */
function receiversOf(plan: ModelPlan, options: ModelOptions) {
  const draft = toDraft(plan);
  const asked = new Set(
    options.tasks
      .filter((task) => task.stage === 'evaluate' && !isLeftToAgent(draft, task))
      .map((task) => chosenModel(options, task.task, draft.choices[task.task])?.provider),
  );
  return options.providers
    .filter((provider) => asked.has(provider.provider) && isReady(provider))
    .map((provider) => ({
      name: provider.name,
      sent: sentTo(options, draft, provider.provider, 'evaluate'),
    }));
}

const DEFAULT_VACANCIES = 100;
