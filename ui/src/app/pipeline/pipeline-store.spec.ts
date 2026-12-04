import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { PipelineStore } from './pipeline-store';
import { attention, PIPELINE } from './test-data';
import { flushProblem } from '../api/problem-testing';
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

  it('asks before it collects and collects nothing on Cancel', async () => {
    const done = store.start();

    expect(await askedToCollect()).toBe('Collect from jobsch, up to 230 requests?');
    confirmation.answer(false);
    await done;

    http.expectNone({ method: 'POST', url: '/api/runs' });
    expect(store.starting()).toBe(false);
    expect(store.started()).toBe(0);
  });

  it('starts a collection of every enabled source and reads the pipeline again', async () => {
    const done = store.start();
    expect(store.starting()).toBe(true);
    await askedToCollect();
    confirmation.answer(true);

    const request = await vi.waitFor(() => http.expectOne({ method: 'POST', url: '/api/runs' }));
    expect(request.request.body).toEqual({ source: null, dryRun: false });
    request.flush({ runIds: ['r1'] });
    await done;
    TestBed.tick();

    http.expectOne('/api/pipeline');
    expect(store.starting()).toBe(false);
    expect(store.started()).toBe(1);
    expect(store.startError()).toBeNull();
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
    await done;

    await TestBed.inject(I18n).use('ru');

    expect(store.startError()).toBe('Сбор уже идёт.');
  });
});
