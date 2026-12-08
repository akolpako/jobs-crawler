import { attention, PIPELINE, withBuiltIn } from './test-data';
import { stageViews } from './stage-views';
import { ru } from '../i18n/ru';
import { de } from '../i18n/de';
import { en } from '../i18n/en';

describe('stageViews', () => {
  const views = stageViews(PIPELINE, () => '16 Nov 2026, 06:00');

  it('keeps the pipeline order with names and links', () => {
    expect(views.map((view) => [view.name, view.link])).toEqual([
      ['Collect', '/collect'],
      ['Evaluate', '/evaluate'],
      ['Review', '/review'],
      ['Prepare', '/prepare'],
      ['Applied', '/applied'],
    ]);
  });

  it('says what went wrong at Collect and which source it collects from', () => {
    const collect = views[0];

    expect(collect.problem).toBe('LinkedIn blocked, swissdevjobs failed, jobs.ch found nothing');
    expect(collect.source).toEqual({ letter: 'J', color: '#e30613' });
    expect(collect.run).toEqual({ act: 'collect', tip: 'Collect now' });
    expect(collect.facts).toEqual([
      { count: 14, text: 'waiting for text' },
      { text: 'last run 16 Nov 2026, 06:00' },
    ]);
    expect(collect.drop).toBe('187 dropped by title, 2 by a blocked company');
  });

  it('counts what waits for the agent and for the user', () => {
    expect(views.map((view) => [view.waitingForAgent, view.waitingForUser])).toEqual([
      [null, 0],
      [9, 0],
      [null, 6],
      [null, 4],
      [null, 0],
    ]);
  });

  it('agrees the waiting words with a count of one and of many', () => {
    const words = (catalog: typeof en) => [
      catalog.pipeline.waitingForAgent(1),
      catalog.pipeline.waitingForAgent(2),
      catalog.pipeline.waitingForText(1),
      catalog.pipeline.waitingForText(2),
      catalog.shell.waitForAgent(1),
      catalog.shell.waitForAgent(2),
    ];

    expect(words(de)).toEqual([
      'wartet auf den Agenten',
      'warten auf den Agenten',
      'wartet auf den Text',
      'warten auf den Text',
      '1 wartet auf den Agenten',
      '2 warten auf den Agenten',
    ]);
    expect(words(en)).toEqual([
      'waiting for the agent',
      'waiting for the agent',
      'waiting for text',
      'waiting for text',
      '1 waits for the agent',
      '2 wait for the agent',
    ]);
    expect(words(ru).slice(0, 2)).toEqual(['ждёт агента', 'ждут агента']);
  });

  it('gives Prepare one number of vacancies to apply to', () => {
    expect(views[3].facts).toEqual([{ count: 4, text: 'to apply' }]);
    expect(views[3].drop).toBe('1 closed by the employer');
  });

  it('spells out the groups of Review from the data', () => {
    expect(views[2].facts[0]).toEqual({ count: 6, text: 'new: A 2, B 3, C 1' });
  });

  it('names the groups of Review in the language of the interface', () => {
    const pipeline = {
      ...PIPELINE,
      review: { ...PIPELINE.review, byGroup: { green: 12000, yellow: 2 } },
    };
    const fresh = (words: typeof ru.pipeline) =>
      stageViews(pipeline, () => '', words)[2].facts[0].text;

    expect(fresh(ru.pipeline)).toBe('новые: зелёные 12\u00a0000, жёлтые 2');
    expect(fresh(de.pipeline)).toBe('neu: grün 12.000, gelb 2');
  });

  it('counts postings merged with an earlier one among those dropped at Collect', () => {
    const merged = stageViews(
      { ...PIPELINE, collect: { ...PIPELINE.collect, merged: 3 } },
      () => '',
    );

    expect(merged[0].drop).toBe(
      '187 dropped by title, 2 by a blocked company, 3 merged with an earlier posting',
    );
  });

  it('counts the possible duplicates apart from the new vacancies of Review', () => {
    const review = stageViews(
      { ...PIPELINE, review: { ...PIPELINE.review, waitingForUser: 8, duplicates: 2 } },
      () => '',
    )[2];

    expect(review.waitingForUser).toBe(8);
    expect(review.facts.slice(0, 2)).toEqual([
      { count: 6, text: 'new: A 2, B 3, C 1' },
      { count: 2, text: 'possible duplicates' },
    ]);
  });

  it('has no problem and no source at rest', () => {
    const rest = stageViews(
      { ...PIPELINE, collect: { ...PIPELINE.collect, running: false, problem: false } },
      () => '',
    )[0];

    expect(rest.problem).toBeNull();
    expect(rest.source).toBeNull();
  });

  describe('built-in evaluation', () => {
    const READY = { blockedBy: null, canStart: true } as const;
    const RUNNING = {
      ...READY,
      state: 'running',
      runId: 'run-7',
      taken: 24,
      costUsd: 0.31,
      costLimitUsd: 2,
    } as const;
    const evaluate = (
      builtIn: Parameters<typeof withBuiltIn>[0],
      extra: Parameters<typeof withBuiltIn>[1] = [],
    ) => stageViews(withBuiltIn(builtIn, extra), () => '', undefined)[1];

    it.each([
      ['ready', READY, 'evaluate', 'Evaluate with Claude now'],
      [
        'nokey',
        { blockedBy: 'key_missing' },
        'settings',
        'Set an API key in Settings → AI to evaluate here',
      ],
      ['empty', { blockedBy: 'nothing_waits' }, 'off', 'Nothing to evaluate: the queues are empty'],
      [
        'price',
        { blockedBy: 'price_unknown', unpricedModel: 'claude-sonnet-5-7' },
        'off',
        'The price of claude-sonnet-5-7, chosen under Manual, is unknown: choose another model or a tier, or set the money limit to 0 in Settings → AI',
      ],
      ['running', RUNNING, 'stop', 'Stop the evaluation: evaluated 24 · $0.31 of $2.00'],
      [
        'stopping',
        { ...RUNNING, state: 'stopping' },
        'stopping',
        'stopping… evaluated 24 · $0.31 of $2.00',
      ],
    ] as const)('%s: the button is %s', (_state, builtIn, act, tip) => {
      expect(evaluate(builtIn).run).toEqual({ act: act, tip });
    });

    it('says the progress under the tile while running and moves the stage', () => {
      const stage = evaluate(RUNNING);

      expect(stage.state).toBe('evaluated 24 · $0.31 of $2.00');
      expect(stage.running).toBe(true);
      expect(stage.problem).toBeNull();
    });

    it('leaves the limit out when the run has none and the cost while the server cannot price it', () => {
      expect(evaluate({ ...RUNNING, costUsd: null, costLimitUsd: null }).state).toBe(
        'evaluated 24 · —',
      );
    });

    it('says how long the built-in evaluation skips the vacancies it refused and leads to their list', () => {
      const stage = evaluate({ ...READY, skipped: 2 });

      expect(stage.state).toBe('2 skipped');
      expect(stage.stateTip).toBe(
        'The built-in evaluation skips 2 vacancies until a reset or for up to 7 days; the list and Evaluate again are under Evaluate → Skipped by the built-in run',
      );
      expect(stage.stateQuery).toEqual({ view: 'skipped' });
    });

    it('names the stage, the view and the reset as the interface does in its language', () => {
      const tip = (words: typeof ru) =>
        stageViews(withBuiltIn({ ...READY, skipped: 2 }), () => '', words.pipeline)[1].stateTip;

      expect(tip(ru)).toBe(
        'Встроенная оценка пропускает вакансии до сброса или до 7 дней: 2; список и «Оценить заново» на этапе «Оценка» → Пропущены встроенной оценкой',
      );
      expect(tip(de)).toBe(
        'Die eingebaute Bewertung überspringt Stellen bis zum Zurücksetzen oder bis zu 7 Tage: 2; Liste und „Neu bewerten“ unter Bewerten → Von der eingebauten Bewertung übersprungen',
      );
    });

    it('keeps the line short in every language', () => {
      const line = (words: typeof ru) =>
        stageViews(withBuiltIn({ ...READY, skipped: 2 }), () => '', words.pipeline)[1].state;

      expect([line(ru), line(de)]).toEqual(['Пропущено: 2', 'Übersprungen: 2']);
    });

    const DONE_TODAY = {
      runId: 'run-8',
      finishedAt: '2026-12-07T08:18:00Z',
      evaluated: 17,
      costUsd: 0.38,
      stopReason: 'done',
    } as const;
    const atToday = (at: string) => (at === DONE_TODAY.finishedAt ? '09:18' : null);
    type LastEnded = NonNullable<Parameters<typeof withBuiltIn>[0]['lastEnded']>;
    const ended = (lastEnded: LastEnded, words = en.pipeline) =>
      stageViews(withBuiltIn({ ...READY, lastEnded }), () => '', words, atToday)[1].state;

    it('says under the tile how the last run of today ended', () => {
      expect(ended(DONE_TODAY)).toBe('built-in run done 09:18: 17 vacancies evaluated · $0.38');
    });

    it('names why a run of today ended when it did not empty the queues', () => {
      expect(ended({ ...DONE_TODAY, stopReason: 'limit_cost' })).toBe(
        'built-in run ended 09:18 (Limit of money reached): 17 vacancies evaluated · $0.38',
      );
    });

    it('says nothing of a run that ended before today', () => {
      expect(ended({ ...DONE_TODAY, finishedAt: '2026-12-01T08:18:00Z' })).toBeNull();
    });

    it('says how the last run ended in every language', () => {
      expect([ended(DONE_TODAY, ru.pipeline), ended(DONE_TODAY, de.pipeline)]).toEqual([
        'встроенный запуск закончен в 09:18: оценено 17 вакансий · $0.38',
        'eingebauter Lauf fertig 09:18: 17 Stellen bewertet · $0.38',
      ]);
    });

    it('says one vacancy evaluated in the singular in every language', () => {
      const one = { ...DONE_TODAY, evaluated: 1 };

      expect([ended(one), ended(one, ru.pipeline), ended(one, de.pipeline)]).toEqual([
        'built-in run done 09:18: 1 vacancy evaluated · $0.38',
        'встроенный запуск закончен в 09:18: оценена 1 вакансия · $0.38',
        'eingebauter Lauf fertig 09:18: 1 Stelle bewertet · $0.38',
      ]);
    });

    it('names the model without a price in every language', () => {
      const tip = (words: typeof ru) =>
        stageViews(
          withBuiltIn({ blockedBy: 'price_unknown', unpricedModel: 'claude-sonnet-5-7' }),
          () => '',
          words.pipeline,
        )[1].run?.tip;

      expect(tip(ru)).toContain('claude-sonnet-5-7');
      expect(tip(de)).toContain('claude-sonnet-5-7');
    });

    it('leaves out the name of a model without a price that the server did not give', () => {
      const tip = (words: typeof ru) =>
        stageViews(
          withBuiltIn({ blockedBy: 'price_unknown', unpricedModel: null }),
          () => '',
          words.pipeline,
        )[1].run?.tip;

      expect([tip(en), tip(ru), tip(de)].map((text) => text?.split(':')[0])).toEqual([
        'The price of the model, chosen under Manual, is unknown',
        'Цена модели, выбранной вручную, неизвестна',
        'Der Preis des manuell gewählten Modells ist unbekannt',
      ]);
    });

    it('leads nowhere while nothing is skipped', () => {
      expect(evaluate(READY).stateQuery).toBeUndefined();
    });

    it.each([
      ['key-error', 'key_rejected', 'Anthropic did not accept the key'],
      ['billing', 'billing', 'Anthropic refused because of billing'],
      ['model', 'model_unavailable', 'No model available to the key'],
      ['overloaded', 'unavailable', 'Anthropic was not available'],
    ] as const)(
      '%s: an amber problem with the reason and play stays',
      (_state, reason, problem) => {
        const stage = evaluate(READY, [attention({ kind: 'evaluation_failed', reason })]);

        expect(stage.problem).toBe(problem);
        expect(stage.run?.act).toBe('evaluate');
      },
    );

    it('has no problem after a run that ended at its limit', () => {
      expect(evaluate(READY).problem).toBeNull();
    });

    it('speaks the language of the interface', () => {
      const stage = stageViews(withBuiltIn(RUNNING), () => '', ru.pipeline)[1];

      expect(stage.run?.tip).toBe('Остановить оценку: оценено 24 · $0.31 из $2.00');
    });
  });
});
