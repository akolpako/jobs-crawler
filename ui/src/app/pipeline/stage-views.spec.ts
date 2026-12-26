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
    expect(collect.run).toEqual({ act: 'stop-collect', tip: 'Stop' });
    expect(collect.details).toEqual([
      '14 not loaded yet',
      'last collected 16 Nov 2026, 06:00',
      '187 filtered by title, 2 by a blocked company',
    ]);
  });

  it.each([
    [{ launchId: null }, { act: 'collect', tip: 'Collect now' }],
    [
      { stopping: true },
      {
        act: 'stopping',
        tip: 'Stopping… The request under way is finished; everything found so far stays.',
      },
    ],
  ] as const)('gives Collect the button of the launch: %o', (collect, button) => {
    const pipeline = { ...PIPELINE, collect: { ...PIPELINE.collect, ...collect } };

    expect(stageViews(pipeline, () => '')[0].run).toEqual(button);
  });

  it('counts what waits for evaluation and for the user', () => {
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
      catalog.pipeline.waitForEvaluation(1),
      catalog.pipeline.waitForEvaluation(2),
    ];

    expect(words(de)).toEqual(['1 wartet auf die Bewertung', '2 warten auf die Bewertung']);
    expect(words(en)).toEqual(['1 waits for evaluation', '2 wait for evaluation']);
    expect(words(ru)).toEqual(['1 ждёт оценки', '2 ждут оценки']);
  });

  it('gives Prepare one number of vacancies to apply to', () => {
    expect(views[3].details).toEqual(['4 to apply', '1 closed by the employer']);
  });

  it('spells out the groups of Review from the data', () => {
    expect(views[2].details[0]).toBe('6 new: A 2, B 3, C 1');
  });

  it('says no zero', () => {
    expect(views[1].details).toEqual(['9 wait for evaluation', '31 filtered']);
  });

  it('names the groups of Review in the language of the interface', () => {
    const pipeline = {
      ...PIPELINE,
      review: { ...PIPELINE.review, byGroup: { green: 12000, yellow: 2 } },
    };
    const fresh = (words: typeof ru.pipeline) =>
      stageViews(pipeline, () => '', words)[2].details[0];

    expect(fresh(ru.pipeline)).toMatch(/: зелёные 12\u00a0000, жёлтые 2$/);
    expect(fresh(de.pipeline)).toBe('6 neu: grün 12.000, gelb 2');
  });

  it('counts postings merged with an earlier one among those filtered at Collect', () => {
    const merged = stageViews(
      { ...PIPELINE, collect: { ...PIPELINE.collect, merged: 3 } },
      () => '',
    );

    expect(merged[0].details[2]).toBe(
      '187 filtered by title, 2 by a blocked company, 3 merged with an earlier posting',
    );
  });

  it('counts the possible duplicates apart from the new vacancies of Review', () => {
    const review = stageViews(
      { ...PIPELINE, review: { ...PIPELINE.review, waitingForUser: 8, duplicates: 2 } },
      () => '',
    )[2];

    expect(review.waitingForUser).toBe(8);
    expect(review.details.slice(0, 2)).toEqual(['6 new: A 2, B 3, C 1', '2 possible duplicates']);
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
      ['ready', READY, 'evaluate', 'Start the built-in evaluation'],
      [
        'nokey',
        { blockedBy: 'key_missing' },
        'settings',
        'Set an API key in Settings → AI, or run /jobs evaluate in Claude Code',
      ],
      ['by agent', { blockedBy: 'by_agent' }, 'off', 'Run /jobs evaluate in Claude Code'],
      [
        'no model for the hard rules',
        { blockedBy: 'task_without_model', taskWithoutModel: 'hard_rules' },
        'settings',
        'Choose a model for the task “Hard rules” in Settings → AI, or run /jobs evaluate in Claude Code',
      ],
      [
        'no model for the rating',
        { blockedBy: 'task_without_model', taskWithoutModel: 'rating' },
        'settings',
        'Choose a model for the task “Rating” in Settings → AI, or run /jobs evaluate in Claude Code',
      ],
      ['empty', { blockedBy: 'nothing_waits' }, 'off', 'Nothing to evaluate: the queues are empty'],
      [
        'price',
        { blockedBy: 'price_unknown', unpricedModel: 'claude-sonnet-5-7' },
        'off',
        'The price of claude-sonnet-5-7 is unknown, so the money limit cannot be kept: choose another model or clear the limit in Settings → AI',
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

    it('says how long the built-in evaluation skips the vacancies it refused and leads to To evaluate', () => {
      const stage = evaluate({ ...READY, skipped: 2 });

      expect(stage.state).toBe('2 skipped');
      expect(stage.stateTip).toBe(
        'The built-in evaluation skips 2 vacancies until a reset or for up to 7 days; the list and Evaluate again are under Evaluate → To evaluate',
      );
    });

    it('says nothing of skipped vacancies while Evaluate is left to the agent', () => {
      const stage = evaluate({ ...READY, blockedBy: 'by_agent', skipped: 2 });

      expect(stage.state).toBeNull();
      expect(stage.stateTip).toBeUndefined();
    });

    it('names the stage, the view and the reset as the interface does in its language', () => {
      const tip = (words: typeof ru) =>
        stageViews(withBuiltIn({ ...READY, skipped: 2 }), () => '', words.pipeline)[1].stateTip;

      expect(tip(ru)).toBe(
        'Встроенная оценка пропускает вакансии до сброса или до 7 дней: 2; список и «Оценить заново» на этапе «Оценка» → Ждут оценки',
      );
      expect(tip(de)).toBe(
        'Die eingebaute Bewertung überspringt Stellen bis zum Zurücksetzen oder bis zu 7 Tage: 2; Liste und „Neu bewerten“ unter Bewerten → Zu bewerten',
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
        'The price of the model is unknown, so the money limit cannot be kept',
        'Цена модели неизвестна, и лимит по деньгам соблюсти нельзя',
        'Der Preis des Modells ist unbekannt, das Geldlimit lässt sich so nicht einhalten',
      ]);
    });

    it('says nothing of skipped vacancies while none is skipped', () => {
      expect(evaluate(READY).stateTip).toBeUndefined();
    });

    it.each([
      ['key-error', 'key_rejected', 'The provider did not accept the key'],
      ['billing', 'billing', 'The provider refused because of billing'],
      ['model', 'model_unavailable', 'A task had no model it could use'],
      ['overloaded', 'unavailable', 'The provider was not available'],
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
