import {
  HttpTestingController,
  provideHttpClientTesting,
  TestRequest,
} from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { PipelineStore } from './pipeline-store';
import { attention, PIPELINE, withBuiltIn } from './test-data';
import { BALANCED, OPTIONS } from '../settings/ai/plan-testing';
import { flushProblem } from '../api/problem-testing';
import { Pipeline } from '../api/pipeline';
import { expectOneRequestPerPress } from '../api/write-testing';
import { source } from '../collect/test-data';
import { I18n } from '../i18n/i18n';
import { Confirmation } from '../shared/confirm/confirmation';

describe('PipelineStore', () => {
  let store: PipelineStore;
  let http: HttpTestingController;
  let confirmation: Confirmation;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
    store = TestBed.inject(PipelineStore);
    confirmation = TestBed.inject(Confirmation);
    TestBed.tick();
    http.expectOne('/api/pipeline').flush(null, { status: 503, statusText: 'Unavailable' });
  });

  it('keeps the stages navigable before the pipeline is read', () => {
    expect(store.stages().map((stage) => stage.key)).toEqual([
      'collect',
      'evaluate',
      'review',
      'prepare',
      'applied',
    ]);
  });

  it('counts the places that wait for the user, none before the pipeline is read', async () => {
    const before = store.placesWaiting();
    store.reload();
    TestBed.tick();
    http.expectOne('/api/pipeline').flush({
      ...PIPELINE,
      attention: [attention({ kind: 'places_waiting', unrecognisedPlaces: 3, duplicatePlaces: 1 })],
    });

    await vi.waitFor(() => expect(store.placesWaiting()).toBe(4));
    expect(before).toBe(0);
  });

  async function askedToCollect(): Promise<string | undefined> {
    http.expectOne('/api/sources').flush([source('jobsch', { keywords: ['java'] })]);
    await vi.waitFor(() => expect(confirmation.question()).not.toBeNull());
    return confirmation.question()?.title;
  }

  async function readAgain(pipeline: Pipeline = PIPELINE): Promise<void> {
    await vi.waitFor(() => {
      TestBed.tick();
      http.expectOne('/api/pipeline').flush(pipeline);
    });
  }

  it('asks before it collects and collects nothing on Cancel', async () => {
    const done = store.start();

    expect(await askedToCollect()).toBe('Collect from jobsch, up to 230 requests?');
    confirmation.answer(false);
    await done;

    http.expectNone({ method: 'POST', url: '/api/runs' });
    expect(store.busyActs()).toEqual([]);
    expect(store.started()).toBe(0);
  });

  it('starts a collection of every enabled source and reads the pipeline again', async () => {
    const done = store.start();
    expect(store.busyActs()).toEqual(['collect']);
    await askedToCollect();
    confirmation.answer(true);

    const request = await vi.waitFor(() => http.expectOne({ method: 'POST', url: '/api/runs' }));
    expect(request.request.body).toEqual({ source: null, dryRun: false });
    request.flush({ runIds: ['r1'] });
    await readAgain();
    await done;

    expect(store.busyActs()).toEqual([]);
    expect(store.started()).toBe(1);
    expect(store.startError()).toBeNull();
  });

  it('forces the start the user agreed to while every source is paused', async () => {
    const tomorrow = new Date(Date.now() + 86_400_000).toISOString();
    const done = store.start();
    http
      .expectOne('/api/sources')
      .flush([source('jobsch', { nextRunAt: tomorrow, nextRunReason: 'interval' })]);
    await vi.waitFor(() => expect(confirmation.question()?.confirm).toBe('Start anyway'));
    confirmation.answer(true);

    const request = await vi.waitFor(() => http.expectOne({ method: 'POST', url: '/api/runs' }));
    expect(request.request.body).toEqual({ source: null, dryRun: false, force: true });
    request.flush({ runIds: ['r1'] });
    await readAgain();
    await done;
  });

  it('says when a collection is already running', async () => {
    const done = store.start();
    await askedToCollect();
    confirmation.answer(true);
    flushProblem(
      await vi.waitFor(() => http.expectOne({ method: 'POST', url: '/api/runs' })),
      409,
      'A collection is already running: runs r1',
      { runIds: ['r1'] },
    );
    await readAgain();
    await done;

    expect(store.startError()).toBe('A collection is already running.');
  });

  it('says why the start failed in the language chosen after it', async () => {
    const done = store.start();
    await askedToCollect();
    confirmation.answer(true);
    flushProblem(
      await vi.waitFor(() => http.expectOne({ method: 'POST', url: '/api/runs' })),
      409,
      'A collection is already running: runs r1',
      { runIds: ['r1'] },
    );
    await readAgain();
    await done;

    await TestBed.inject(I18n).use('ru');

    expect(store.startError()).toBe('Сбор уже идёт.');
  });

  describe('stop of a collection', () => {
    const STOP = { method: 'POST', url: '/api/runs/launches/l1/stop' };

    beforeEach(async () => {
      store.reload();
      TestBed.tick();
      http.expectOne('/api/pipeline').flush(PIPELINE);
      await vi.waitFor(() => expect(store.value()).not.toBeNull());
    });

    it('stops the launch that runs and reads the pipeline again', async () => {
      const done = store.act('stop-collect');
      expect(store.busyActs()).toEqual(['stop-collect']);

      http.expectOne(STOP).flush({});
      await readAgain();
      await done;

      expect(store.busyActs()).toEqual([]);
      expect(store.startError()).toBeNull();
    });

    it('says why the launch could not be stopped and reads the pipeline again', async () => {
      const done = store.act('stop-collect');
      flushProblem(http.expectOne(STOP), 409, 'This collection has already ended.');
      await readAgain();
      await done;

      expect(store.startError()).toBe(
        'The run could not be stopped: This collection has already ended.',
      );
    });
  });

  describe('built-in evaluation', () => {
    async function pipelineWith(builtIn: Parameters<typeof withBuiltIn>[0]): Promise<void> {
      store.reload();
      TestBed.tick();
      http.expectOne('/api/pipeline').flush(withBuiltIn(builtIn));
      await vi.waitFor(() => expect(store.value()).not.toBeNull());
    }

    async function askedToEvaluate(): Promise<string> {
      http.expectOne('/api/model/plan').flush({
        ...BALANCED,
        limits: { vacanciesPerStage: 50, costUsd: 1.5 },
      });
      http.expectOne('/api/model/options').flush(OPTIONS);
      await vi.waitFor(() => expect(confirmation.question()).not.toBeNull());
      return `${confirmation.question()?.title} ${confirmation.question()?.text}`;
    }

    it('asks with the limits, the provider and the queues, and starts nothing on Cancel', async () => {
      await pipelineWith({ blockedBy: null, canStart: true });
      const done = store.act('evaluate');

      expect(await askedToEvaluate()).toBe(
        'Start the built-in evaluation? Evaluate with Anthropic, vacancies a step: up to 50? The run stops once it has spent $1.50; the last batch may go a little over. Anthropic gets vacancy texts, your criteria, company names. Waiting for the filter: 6, for the rating: 3.',
      );
      expect(confirmation.question()?.link).toEqual({
        before: 'Limits and models are in ',
        text: 'Settings → AI',
        after: '.',
        path: '/settings/ai',
      });
      confirmation.answer(false);
      await done;

      http.expectNone({ method: 'POST', url: '/api/evaluation/runs' });
      expect(store.busyActs()).toEqual([]);
    });

    it('starts the built-in run and reads the pipeline again', async () => {
      await pipelineWith({ blockedBy: null, canStart: true });
      const done = store.act('evaluate');
      await askedToEvaluate();
      confirmation.answer(true);

      (
        await vi.waitFor(() => http.expectOne({ method: 'POST', url: '/api/evaluation/runs' }))
      ).flush({ runId: 'run-7' });
      await readAgain();
      await done;

      expect(store.startError()).toBeNull();
      expect(store.started()).toBe(0);
    });

    it('says the evaluation runs already when another tab started it', async () => {
      await pipelineWith({ blockedBy: null, canStart: true });
      const done = store.act('evaluate');
      await askedToEvaluate();
      confirmation.answer(true);
      flushProblem(
        await vi.waitFor(() => http.expectOne({ method: 'POST', url: '/api/evaluation/runs' })),
        409,
        'The evaluation is already running: run-7',
        { runIds: ['run-7'] },
      );
      await readAgain();
      await done;

      expect(store.startError()).toBe(
        'Evaluation is already running: it was started from another tab.',
      );
    });

    it('says the server sentence on any other refusal of the start', async () => {
      await pipelineWith({ blockedBy: null, canStart: true });
      const done = store.act('evaluate');
      await askedToEvaluate();
      confirmation.answer(true);
      flushProblem(
        await vi.waitFor(() => http.expectOne({ method: 'POST', url: '/api/evaluation/runs' })),
        409,
        'Nothing waits for the evaluation.',
      );
      await readAgain();
      await done;

      expect(store.startError()).toBe('Nothing waits for the evaluation.');
    });

    it('stops the run under way and shows its progress against the limit the run started with', async () => {
      await pipelineWith({
        state: 'running',
        runId: 'run-7',
        taken: 3,
        costUsd: 0.05,
        costLimitUsd: 1.5,
      });

      const done = store.act('stop');
      http.expectOne({ method: 'POST', url: '/api/evaluation/runs/run-7/stop' }).flush({});
      await readAgain(
        withBuiltIn({
          state: 'running',
          runId: 'run-7',
          taken: 3,
          costUsd: 0.05,
          costLimitUsd: 1.5,
        }),
      );
      await done;

      expect(store.stages()[1].state).toBe('evaluated 3 · $0.05 of $1.50');
    });
  });

  describe('one start or stop of a stage at a time', () => {
    const RUNNING = withBuiltIn({ state: 'running', runId: 'run-7' });

    async function startCollect(): Promise<TestRequest> {
      await askedToCollect();
      confirmation.answer(true);
      return vi.waitFor(() => http.expectOne({ method: 'POST', url: '/api/runs' }));
    }

    it('asks one question and sends one collection for two presses', async () => {
      const done = store.act('collect');
      void store.act('collect');

      (await startCollect()).flush({ runIds: ['r1'] });
      await readAgain();
      await done;

      http.expectNone('/api/sources');
      http.expectNone({ method: 'POST', url: '/api/runs' });
    });

    it('stays busy after the answer until the pipeline is read again', async () => {
      const done = store.act('collect');
      (await startCollect()).flush({ runIds: ['r1'] });
      await new Promise((resolve) => setTimeout(resolve));
      TestBed.tick();

      void store.act('collect');

      expect(store.busyActs()).toEqual(['collect']);
      http.expectNone('/api/sources');
      await readAgain();
      await done;
      expect(store.busyActs()).toEqual([]);
    });

    it('does not count a read asked before the answer', async () => {
      const done = store.act('collect');
      const post = await startCollect();
      store.reload();
      TestBed.tick();
      const before = http.expectOne('/api/pipeline');

      post.flush({ runIds: ['r1'] });
      await new Promise((resolve) => setTimeout(resolve));
      before.flush(PIPELINE);
      await new Promise((resolve) => setTimeout(resolve));
      TestBed.tick();

      expect(store.busyActs()).toEqual(['collect']);
      await readAgain();
      await done;
      expect(store.busyActs()).toEqual([]);
    });

    it('leaves the other stage free', async () => {
      const collecting = store.act('collect');
      await askedToCollect();

      void store.stopEvaluation('run-7');

      expect(store.busyActs()).toEqual(['collect', 'evaluate', 'stop']);
      http.expectOne({ method: 'POST', url: '/api/evaluation/runs/run-7/stop' }).flush({});
      await readAgain();
      await vi.waitFor(() => expect(store.busyActs()).toEqual(['collect']));
      confirmation.answer(false);
      await collecting;
    });

    it.each([409, 500, 0])('collects again after an answer of %i', async (status) => {
      const done = store.act('collect');
      const post = await startCollect();
      if (status === 0) post.error(new ProgressEvent('error'));
      else post.flush(null, { status, statusText: 'Refused' });
      await readAgain();
      await done;

      void store.act('collect');

      await askedToCollect();
      confirmation.answer(false);
    });

    it('sends one stop for two presses and stops again after a refusal', async () => {
      store.reload();
      TestBed.tick();
      http.expectOne('/api/pipeline').flush(RUNNING);
      await vi.waitFor(() => expect(store.value()).not.toBeNull());

      const last = await expectOneRequestPerPress({
        http,
        request: { method: 'POST', url: '/api/evaluation/runs/run-7/stop' },
        press: () => void store.act('stop'),
        settle: async () => {
          await readAgain(RUNNING);
          await vi.waitFor(() => expect(store.busyActs()).toEqual([]));
        },
      });

      last.flush({});
      await readAgain(RUNNING);
    });
  });
});
