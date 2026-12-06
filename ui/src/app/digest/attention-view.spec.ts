import { attention } from '../pipeline/test-data';
import { attentionItems } from './attention-view';
import { en } from '../i18n/en';
import { Formats } from '../i18n/i18n';
import { ru } from '../i18n/ru';
import { Attention } from '../api/pipeline';

const F = new Formats('en-GB');

describe('attentionItems', () => {
  it('says what happened and where it is handled', () => {
    const items = attentionItems(en, F, [
      attention({ kind: 'budget_spent', source: 'jobsch', name: 'jobs.ch' }),
      attention({ kind: 'source_empty', source: 'linkedin', name: 'LinkedIn' }),
      attention({
        kind: 'run_failed',
        stage: 'collect',
        source: 'linkedin',
        error: 'answered 999',
      }),
      attention({ kind: 'run_failed', stage: 'rating', error: 'lease expired' }),
      attention({
        kind: 'closed_in_preparation',
        vacancyId: 'v1',
        company: 'Halden Pay',
        role: 'Tech Lead',
      }),
      attention({ kind: 'agent_queue', waiting: 9 }),
    ]);

    expect(items.map((item) => [item.status, item.text, item.link, item.queryParams])).toEqual([
      ['warn', 'jobs.ch spent its request budget for today.', '/collect/runs', undefined],
      [
        'warn',
        'LinkedIn found nothing where it used to find vacancies; the site may have changed.',
        '/collect/runs',
        undefined,
      ],
      ['fail', 'The run of linkedin failed: answered 999', '/collect/runs', undefined],
      ['fail', 'The rating step failed: lease expired', '/evaluate', { view: 'runs' }],
      ['fail', 'Halden Pay took down Tech Lead you are preparing.', '/vacancy/v1', undefined],
      [
        'idle',
        '9 vacancies wait for the agent. Run /jobs evaluate in Claude Code.',
        '/evaluate',
        { view: 'waiting' },
      ],
    ]);
  });

  it('names a blocked source with the time it refused', () => {
    const [item] = attentionItems(en, F, [
      attention({
        kind: 'source_blocked',
        name: 'LinkedIn',
        at: new Date(2026, 10, 16, 6, 5).toISOString(),
      }),
    ]);

    expect(item.text).toBe('LinkedIn refused the requests at 06:05.');
  });

  it('says how many blocks in a row and until when the source cools down', () => {
    const [item] = attentionItems(en, F, [
      attention({
        kind: 'source_blocked',
        name: 'LinkedIn',
        at: new Date(2026, 10, 21, 21, 5).toISOString(),
        blockedInARow: 2,
        coolingUntil: new Date(2026, 10, 22, 9, 10).toISOString(),
      }),
    ]);

    expect(item.text).toBe(
      'LinkedIn refused the requests at 21:05, 2 times in a row. Cooling down until 22 Nov, 09:10.',
    );
  });

  it('says how many places wait and sends to Settings → Places', () => {
    const [item] = attentionItems(en, F, [
      attention({ kind: 'places_waiting', unrecognisedPlaces: 3, duplicatePlaces: 1 }),
    ]);

    expect(item).toEqual({
      status: 'idle',
      text: '3 unrecognised places, 1 possible duplicate place.',
      linkLabel: 'Places',
      link: '/settings/places',
    });
  });

  it.each([
    [1, 0, '1 unrecognised place.'],
    [0, 2, '2 possible duplicate places.'],
  ])('names only the places that wait: %i and %i', (unrecognisedPlaces, duplicatePlaces, text) => {
    const [item] = attentionItems(en, F, [
      attention({ kind: 'places_waiting', unrecognisedPlaces, duplicatePlaces }),
    ]);

    expect(item.text).toBe(text);
  });

  it('sends possible duplicates to their list in Review', () => {
    const [item] = attentionItems(en, F, [attention({ kind: 'duplicates_waiting', waiting: 2 })]);

    expect(item).toEqual({
      status: 'idle',
      text: '2 possible duplicates wait for you to merge or keep apart.',
      linkLabel: 'Review',
      link: '/review',
      queryParams: { list: 'duplicates' },
    });
  });

  it('sends the proposals that wait to Settings', () => {
    const [item] = attentionItems(en, F, [attention({ kind: 'proposals_waiting', waiting: 2 })]);

    expect(item).toEqual({
      status: 'idle',
      text: '2 proposals to change the criteria and the title rules.',
      linkLabel: 'Proposals',
      link: '/settings/proposals',
    });
  });

  it('sends a missing CV to Your CV of Prepare', () => {
    const [item] = attentionItems(en, F, [attention({ kind: 'cv_missing' })]);

    expect(item).toEqual({
      status: 'idle',
      text: 'Vacancies wait in Prepare, and there is no CV to check against them.',
      linkLabel: 'Your CV',
      link: '/prepare',
      queryParams: { list: 'cv' },
    });
  });
});

describe('attentionItems in Russian', () => {
  const RU = new Formats('ru');

  it('counts the vacancies that wait for the agent in the form of their number', () => {
    const [item] = attentionItems(ru, RU, [attention({ kind: 'agent_queue', waiting: 5 })]);

    expect(item).toEqual({
      status: 'idle',
      text: 'Агента ждут 5 вакансий. Запустите /jobs evaluate в Claude Code.',
      linkLabel: 'Оценка',
      link: '/evaluate',
      queryParams: { view: 'waiting' },
    });
  });

  it('names a blocked source with the day and time it cools down until', () => {
    const [item] = attentionItems(ru, RU, [
      attention({
        kind: 'source_blocked',
        source: 'linkedin',
        name: 'LinkedIn',
        at: '2026-11-21T20:05:00Z',
        blockedInARow: 2,
        coolingUntil: '2026-11-22T08:10:00Z',
      }),
    ]);

    expect(item.text).toBe(
      `LinkedIn отклонил запросы в ${RU.time('2026-11-21T20:05:00Z')}, 2 раза подряд. ` +
        `Пауза до ${RU.dayTime('2026-11-22T08:10:00Z')}.`,
    );
  });

  it('shows a kind it does not know as the server names it', () => {
    const kind = 'board_moved' as Attention['kind'];

    expect(attentionItems(ru, RU, [attention({ kind })])).toEqual([
      { status: 'warn', text: 'board_moved', linkLabel: 'Сводка', link: '/digest' },
    ]);
  });

  it.each([
    [
      'key_rejected',
      'Built-in evaluation stopped: Anthropic did not accept the key. Replace it in Settings → AI.',
      '/settings/ai',
    ],
    [
      'billing',
      'Built-in evaluation stopped: Anthropic refused because of billing. Check the balance in the Anthropic console.',
      '/settings/ai',
    ],
    [
      'model_unavailable',
      'Built-in evaluation stopped: none of the models the server knows is available to this Anthropic key. Choose the models under Manual or update the server.',
      '/settings/ai',
    ],
    [
      'rate_limited',
      'Built-in evaluation stopped: Anthropic limited the rate of requests. Start it later.',
      '/evaluate',
    ],
    [
      'unavailable',
      'Built-in evaluation stopped: Anthropic is not available now. Start it later.',
      '/evaluate',
    ],
  ] as const)(
    'a built-in run that ended %s says why and where it is fixed',
    (reason, text, link) => {
      const [item] = attentionItems(en, F, [attention({ kind: 'evaluation_failed', reason })]);

      expect([item.status, item.text, item.link]).toEqual(['fail', text, link]);
    },
  );

  it('quotes the provider when it rejected the request of a built-in run', () => {
    const [item] = attentionItems(ru, F, [
      attention({ kind: 'evaluation_failed', reason: 'rejected_request', error: 'spend limit' }),
    ]);

    expect(item.text).toBe('Встроенная оценка остановлена: Anthropic отклонил запрос: spend limit');
    expect(item.queryParams).toEqual({ view: 'runs' });
  });
});
