import { attention, PIPELINE, withBuiltIn } from '../pipeline/test-data';
import { attentionItems } from './attention-view';
import { de } from '../i18n/de';
import { en } from '../i18n/en';
import { ru } from '../i18n/ru';
import { Attention, Pipeline } from '../api/pipeline';

const only = (...items: Attention[]): Pipeline => ({ ...PIPELINE, attention: items });

describe('attentionItems', () => {
  it('says what happened in one sentence and names the button after the fix', () => {
    const items = attentionItems(
      en,
      only(
        attention({ kind: 'budget_spent', source: 'jobsch', name: 'jobs.ch' }),
        attention({ kind: 'source_empty', source: 'linkedin', name: 'LinkedIn' }),
        attention({
          kind: 'closed_in_preparation',
          vacancyId: 'v1',
          company: 'Halden Pay',
          role: 'Tech Lead',
        }),
        attention({ kind: 'agent_queue', waiting: 9 }),
      ),
    );

    expect(items.map((item) => [item.status, item.text, item.fix, item.link])).toEqual([
      ['warn', 'jobs.ch used all its requests for today.', 'Source settings', '/settings/sources'],
      ['warn', 'LinkedIn found nothing: the site may have changed.', 'See runs', '/collect/runs'],
      ['fail', 'Halden Pay closed Tech Lead you are preparing.', 'Open', '/vacancy/v1'],
      ['idle', '9 vacancies wait for evaluation.', 'Evaluate', '/evaluate'],
    ]);
    expect(items[3].queryParams).toEqual({ view: 'waiting' });
  });

  it('puts the error the server sends in brackets at the end', () => {
    const items = attentionItems(
      en,
      only(
        attention({
          kind: 'run_failed',
          stage: 'collect',
          source: 'linkedin',
          error: 'answered 999',
        }),
        attention({ kind: 'run_failed', stage: 'rating', error: 'lease expired' }),
      ),
    );

    expect(items.map((item) => [item.text, item.link, item.queryParams])).toEqual([
      ['The rating step failed (lease expired).', '/evaluate', { view: 'runs' }],
      ['linkedin failed (answered 999).', '/collect/runs', undefined],
    ]);
  });

  it('says a source stopped, its word on the icon, and leads to its settings', () => {
    const [item] = attentionItems(
      en,
      only(attention({ kind: 'source_blocked', name: 'LinkedIn', blockedInARow: 2 })),
    );

    expect(item).toEqual({
      status: 'warn',
      label: 'Blocked',
      text: 'LinkedIn stopped: the site blocked the search.',
      fix: 'Source settings',
      link: '/settings/sources',
    });
  });

  it('keeps the four most urgent rows: a stopped evaluation, a stopped source, skipped, the queue', () => {
    const items = attentionItems(en, {
      ...withBuiltIn({ skipped: 2 }),
      attention: [
        attention({ kind: 'proposals_waiting', waiting: 2 }),
        attention({ kind: 'agent_queue', waiting: 2 }),
        attention({ kind: 'source_blocked', name: 'LinkedIn' }),
        attention({ kind: 'evaluation_failed', reason: 'key_rejected' }),
      ],
      evaluate: { ...withBuiltIn({ skipped: 2 }).evaluate, problem: false },
    });

    expect(items.map((item) => item.fix)).toEqual([
      'Replace key',
      'Source settings',
      'Evaluate again',
      'Evaluate',
    ]);
  });

  it('offers the vacancies the built-in evaluation skipped, while nothing stopped it', () => {
    const [item] = attentionItems(en, { ...withBuiltIn({ skipped: 2 }), attention: [] });

    expect(item).toEqual({
      status: 'info',
      label: 'Skipped',
      text: '2 vacancies were skipped by the built-in evaluation.',
      fix: 'Evaluate again',
      link: '/evaluate',
      queryParams: { view: 'waiting' },
    });
  });

  it('promises no built-in evaluation while Evaluate is left to the agent', () => {
    const pipeline = withBuiltIn({ blockedBy: 'by_agent', skipped: 2 });
    const stopped = attention({ kind: 'evaluation_failed', reason: 'unavailable' });

    const items = attentionItems(en, {
      ...pipeline,
      attention: [stopped],
      evaluate: { ...pipeline.evaluate, problem: false },
    });

    expect(items.map((item) => [item.fix, item.act, item.link])).toEqual([
      ['See runs', undefined, '/evaluate'],
    ]);
  });

  it('says how many places wait and sends to Settings → Places', () => {
    const [item] = attentionItems(
      en,
      only(attention({ kind: 'places_waiting', unrecognisedPlaces: 3, duplicatePlaces: 1 })),
    );

    expect(item).toEqual({
      status: 'idle',
      label: 'Waiting',
      text: '3 unrecognised places, 1 possible duplicate place.',
      fix: 'Check places',
      link: '/settings/places',
    });
  });

  it.each([
    [1, 0, '1 unrecognised place.'],
    [0, 2, '2 possible duplicate places.'],
  ])('names only the places that wait: %i and %i', (unrecognisedPlaces, duplicatePlaces, text) => {
    const [item] = attentionItems(
      en,
      only(attention({ kind: 'places_waiting', unrecognisedPlaces, duplicatePlaces })),
    );

    expect(item.text).toBe(text);
  });

  it.each([
    ['duplicates_waiting', '2 possible duplicates wait for you.', 'Compare', '/review'],
    [
      'proposals_waiting',
      '2 proposals to change the criteria.',
      'See proposals',
      '/settings/proposals',
    ],
    [
      'cv_missing',
      'There is no CV to check the vacancies of Prepare against.',
      'Add CV',
      '/prepare',
    ],
  ] as const)('sends %s to where it is handled', (kind, text, fix, link) => {
    const [item] = attentionItems(en, only(attention({ kind, waiting: 2 })));

    expect([item.text, item.fix, item.link]).toEqual([text, fix, link]);
  });

  it.each([
    ['key_rejected', 'Evaluation stopped: the provider rejected the API key.', 'Replace key'],
    ['billing', 'Evaluation stopped: the provider refused because of billing.', 'Check billing'],
    ['model_unavailable', 'Evaluation stopped: a task had no model it could use.', 'Choose model'],
  ] as const)('a built-in run that ended %s leads to Settings → AI', (reason, text, fix) => {
    const [item] = attentionItems(en, only(attention({ kind: 'evaluation_failed', reason })));

    expect(item).toEqual({ status: 'fail', text, fix, link: '/settings/ai' });
  });

  const stopped = (reason: string, failedTask: Attention['failedTask'], t = en) =>
    attentionItems(
      t,
      only(attention({ kind: 'evaluation_failed', reason, failedTask } as Partial<Attention>)),
    )[0].text;

  it('names the provider of the task that failed', () => {
    const failed = { task: 'rating', provider: 'anthropic', model: 'Claude Opus 5.5' } as const;

    expect(stopped('key_rejected', failed)).toBe(
      'Evaluation stopped: Anthropic rejected the API key.',
    );
  });

  it.each([
    [en, 'Evaluation stopped: the task “Rating” could not use Opus 5.5 (Anthropic).'],
    [de, 'Bewertung angehalten: Die Aufgabe „Rating“ konnte Opus 5.5 (Anthropic) nicht verwenden.'],
    [ru, 'Оценка остановлена: задача «Рейтинг» не смогла использовать Opus 5.5 (Anthropic).'],
  ])('names the task and the model which were not available, %#', (t, text) => {
    const failed = { task: 'rating', provider: 'anthropic', model: 'Claude Opus 5.5' } as const;

    expect(stopped('model_unavailable', failed, t)).toBe(text);
  });

  it('names the task alone where its tier had no model', () => {
    const failed = { task: 'rating', provider: 'anthropic', model: null } as const;

    expect(stopped('model_unavailable', failed)).toBe(
      'Evaluation stopped: there was no model for the task “Rating” (Anthropic).',
    );
  });

  it.each(['rate_limited', 'unavailable', 'interrupted'] as const)(
    'a built-in run that ended %s offers to start it again',
    (reason) => {
      const [item] = attentionItems(en, only(attention({ kind: 'evaluation_failed', reason })));

      expect([item.fix, item.act, item.link]).toEqual(['Try again', 'evaluate', undefined]);
    },
  );

  const fault = (error: string | null, t = en) =>
    attentionItems(t, only(attention({ kind: 'evaluation_failed', reason: 'fault', error })))[0]
      .text;

  it.each([
    [
      'Fault of the server: java.lang.IllegalStateException: No rules',
      'Evaluation stopped by a server error (java.lang.IllegalStateException: No rules).',
    ],
    [
      'The executor did not take the run: java.util.concurrent.RejectedExecutionException',
      'Evaluation stopped by a server error (The executor did not take the run: java.util.concurrent.RejectedExecutionException).',
    ],
    [null, 'Evaluation stopped by a server error.'],
  ])('gives the cause of a built-in run that ended on a fault: %s', (error, text) => {
    expect(fault(error)).toBe(text);
  });

  it.each([
    [de, 'Bewertung durch einen Serverfehler angehalten (java.io.IOException).'],
    [ru, 'Оценка остановлена ошибкой сервера (java.io.IOException).'],
  ])('keeps the cause of a fault in the words of the server', (t, text) => {
    expect(fault('Fault of the server: java.io.IOException', t)).toBe(text);
  });

  it('says nothing before the pipeline is read', () => {
    expect(attentionItems(en, undefined)).toEqual([]);
  });
});

describe('attentionItems in Russian', () => {
  it('counts the vacancies that wait for evaluation in the form of their number', () => {
    const [item] = attentionItems(ru, only(attention({ kind: 'agent_queue', waiting: 5 })));

    expect([item.text, item.fix]).toEqual(['Оценки ждут 5 вакансий.', 'Оценить']);
  });

  it('shows a kind it does not know as the server names it', () => {
    const kind = 'board_moved' as Attention['kind'];

    expect(attentionItems(ru, only(attention({ kind })))).toEqual([
      { status: 'warn', text: 'board_moved', fix: 'Сводка', link: '/digest' },
    ]);
  });

  it('quotes the provider in brackets when it rejected the request of a built-in run', () => {
    const [item] = attentionItems(
      ru,
      only(
        attention({ kind: 'evaluation_failed', reason: 'rejected_request', error: 'spend limit' }),
      ),
    );

    expect(item.text).toBe('Оценка остановлена: провайдер отклонил запрос (spend limit).');
    expect(item.queryParams).toEqual({ view: 'runs' });
  });
});
