import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Attention, Pipeline } from '../../api/pipeline';
import { PipelineStore } from '../../pipeline/pipeline-store';
import { attention, PIPELINE } from '../../pipeline/test-data';
import { ProblemStage } from '../attention-view';
import { StageProblems } from './stage-problems';

describe('StageProblems', () => {
  function render(
    stage: ProblemStage,
    items: Partial<Attention>[],
    { skipped = 0, sayingSkipped = true, onRuns = false } = {},
  ): HTMLElement {
    const pipeline: Pipeline = {
      ...PIPELINE,
      evaluate: { ...PIPELINE.evaluate, builtIn: { ...PIPELINE.evaluate.builtIn, skipped } },
      attention: items.map(attention),
    };
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        {
          provide: PipelineStore,
          useValue: { value: signal(pipeline), busyActs: signal([]), act: () => undefined },
        },
      ],
    });
    const fixture = TestBed.createComponent(StageProblems);
    fixture.componentRef.setInput('stage', stage);
    fixture.componentRef.setInput('skipped', sayingSkipped);
    fixture.componentRef.setInput('onRuns', onRuns);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  const texts = (element: HTMLElement) =>
    [...element.querySelectorAll('.text')].map((text) => text.textContent);

  it.each<[Partial<Attention>, string]>([
    [{ kind: 'source_blocked', name: 'jobs.ch' }, 'jobs.ch stopped: the site blocked the search.'],
    [
      { kind: 'source_empty', name: 'jobs.ch' },
      'jobs.ch found nothing: the site may have changed.',
    ],
    [{ kind: 'budget_spent', name: 'jobs.ch' }, 'jobs.ch used all its requests for today.'],
    [{ kind: 'run_failed', stage: 'collect', name: 'jobs.ch' }, 'jobs.ch failed.'],
  ])('says at Collect what is wrong: %o', (item, sentence) => {
    expect(texts(render('collect', [item]))).toEqual([sentence]);
  });

  it.each<[Partial<Attention>, string]>([
    [{ reason: 'key_rejected' }, 'Evaluation stopped: the provider rejected the API key.'],
    [{ reason: 'billing' }, 'Evaluation stopped: the provider refused because of billing.'],
    [
      { reason: 'model_unavailable' },
      'Evaluation stopped: no known model is available to the API key.',
    ],
    [
      { reason: 'rejected_request', error: '400' },
      'Evaluation stopped: the provider rejected the request (400).',
    ],
    [{ reason: 'rate_limited' }, 'Evaluation stopped: the provider limited the requests.'],
    [{ reason: 'unavailable' }, 'Evaluation stopped: the provider was not available.'],
    [{ reason: 'interrupted' }, 'Evaluation stopped: the server stopped during the run.'],
    [{ reason: 'fault' }, 'Evaluation stopped by a server error.'],
    [{}, 'Evaluation failed.'],
  ])('says at Evaluate why the built-in run failed: %o', (item, sentence) => {
    const element = render('evaluate', [{ kind: 'evaluation_failed', ...item }]);

    expect(texts(element)).toEqual([sentence]);
  });

  it('says at Evaluate that a step of another run failed', () => {
    const element = render('evaluate', [{ kind: 'run_failed', stage: 'rating', error: 'timeout' }]);

    expect(texts(element)).toEqual(['The rating step failed (timeout).']);
  });

  it('says at Evaluate that vacancies are skipped', () => {
    const element = render('evaluate', [], { skipped: 2 });

    expect(texts(element)).toEqual(['2 vacancies were skipped by the built-in evaluation.']);
  });

  it('leaves the skipped vacancies to a screen that says them itself', () => {
    expect(render('evaluate', [], { skipped: 2, sayingSkipped: false }).textContent).toBe('');
  });

  const buttons = (element: HTMLElement) =>
    [...element.querySelectorAll('.btn')].map((button) => button.textContent?.trim());

  it.each<[ProblemStage, Partial<Attention>]>([
    ['collect', { kind: 'source_empty' }],
    ['collect', { kind: 'run_failed', stage: 'collect' }],
    ['evaluate', { kind: 'run_failed', stage: 'rating' }],
    ['evaluate', { kind: 'evaluation_failed', reason: 'fault' }],
  ])('has no button on the runs of %s that would only open them: %o', (stage, item) => {
    expect(buttons(render(stage, [item], { onRuns: true }))).toEqual([]);
  });

  it('leads to the runs from the other screens of a stage', () => {
    expect(buttons(render('collect', [{ kind: 'source_empty' }]))).toEqual(['See runs']);
  });

  it('keeps on the runs the buttons that lead elsewhere', () => {
    const element = render('collect', [{ kind: 'source_blocked' }], { onRuns: true });

    expect(buttons(element)).toEqual(['Source settings']);
  });

  it('keeps each stage to its own problems, and says nothing without one', () => {
    const element = render(
      'collect',
      [
        { kind: 'evaluation_failed' },
        { kind: 'run_failed', stage: 'filter' },
        { kind: 'cv_missing' },
      ],
      { skipped: 2 },
    );

    expect(element.textContent).toBe('');
  });
});
