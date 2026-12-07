import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { SkippedVacancy } from '../api/run';
import { flushProblem } from '../api/problem-testing';
import { Pipeline } from '../api/pipeline';
import { PIPELINE } from '../pipeline/test-data';
import { SkippedView } from './skipped-view';

const SKIPPED: SkippedVacancy[] = [
  {
    vacancyId: 'vacancy-1',
    title: 'Senior Java Engineer',
    company: 'Example Systems AG',
    stage: 'rating',
    reason: 'the rating stayed invalid after two corrections',
    runId: 'run-3',
    refusedAt: new Date(2026, 11, 5, 9, 12).toISOString(),
  },
  {
    vacancyId: 'vacancy-2',
    title: 'Platform Engineer',
    company: null,
    stage: 'filter',
    reason: 'no verdict for a hard rule',
    runId: 'run-2',
    refusedAt: new Date(2026, 11, 4, 9, 12).toISOString(),
  },
];

function pipelineWith(state: 'idle' | 'running', skipped: number): Pipeline {
  return {
    ...PIPELINE,
    evaluate: { ...PIPELINE.evaluate, builtIn: { ...PIPELINE.evaluate.builtIn, state, skipped } },
  };
}

describe('SkippedView', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<SkippedView>;
  let element: HTMLElement;

  async function show(list: SkippedVacancy[], state: 'idle' | 'running' = 'idle'): Promise<void> {
    create();
    http.expectOne('/api/evaluation/skipped').flush(list);
    http.expectOne('/api/pipeline').flush(pipelineWith(state, list.length));
    await settle();
  }

  function create(): void {
    TestBed.configureTestingModule({
      providers: [provideHttpClientTesting(), provideRouter([])],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(SkippedView);
    element = fixture.nativeElement as HTMLElement;
    TestBed.tick();
  }

  async function settle(): Promise<void> {
    await fixture.whenStable();
    fixture.detectChanges();
  }

  function resetButton(): HTMLButtonElement {
    return element.querySelector('.actions button') as HTMLButtonElement;
  }

  function rows(): string[] {
    return [...element.querySelectorAll('.skipped li')].map((li) =>
      [...li.querySelectorAll('.title, app-pill, .company, .reason, .meta')]
        .map((part) => part.textContent?.replace(/\s+/g, ' ').trim())
        .join(' | '),
    );
  }

  afterEach(() => {
    TestBed.tick();
    http.match('/api/pipeline');
    http.verify();
  });

  it('lists the skipped vacancies with their company, step, reason and run', async () => {
    await show(SKIPPED);

    expect(rows()).toEqual([
      'Senior Java Engineer | Rating | Example Systems AG | the rating stayed invalid after two corrections | refused 5 Dec 2026, 09:12 · the run',
      'Platform Engineer | Filter | Hidden employer | no verdict for a hard rule | refused 4 Dec 2026, 09:12 · the run',
    ]);
    const links = [...element.querySelectorAll('.skipped li:first-child a')].map((a) =>
      a.getAttribute('href'),
    );
    expect(links).toEqual(['/vacancy/vacancy-1', '/evaluate?view=runs&id=run-3']);
  });

  it('says nothing is skipped and offers no reset when the list is empty', async () => {
    await show([]);

    expect(element.querySelector('app-empty-state')?.textContent).toContain('Nothing is skipped');
    expect(element.querySelector('.actions')).toBeNull();
  });

  it('says why the list could not be read', async () => {
    create();
    http.expectOne('/api/evaluation/skipped').flush(null, { status: 503, statusText: 'Down' });
    http.expectOne('/api/pipeline').flush(pipelineWith('idle', 0));
    await settle();

    expect(element.querySelector('[role=alert]')?.textContent).toContain('server');
  });

  it('resets the skipped vacancies and reads the list and the counts again', async () => {
    await show(SKIPPED);

    resetButton().click();
    http.expectOne({ method: 'POST', url: '/api/evaluation/skipped/reset' }).flush(null);
    await vi.waitFor(() => {
      TestBed.tick();
      http.expectOne('/api/pipeline').flush(pipelineWith('idle', 0));
    });
    TestBed.tick();
    http.match('/api/evaluation/skipped').forEach((request) => request.flush([]));
    await settle();

    expect(element.querySelector('[role=status]')?.textContent).toContain(
      'The next built-in run takes these vacancies again.',
    );
    expect(rows()).toEqual([]);
  });

  it('says a run started meanwhile when the server refuses the reset with 409', async () => {
    await show(SKIPPED);

    resetButton().click();
    flushProblem(
      http.expectOne({ method: 'POST', url: '/api/evaluation/skipped/reset' }),
      409,
      'A built-in run goes',
    );
    await vi.waitFor(() => {
      TestBed.tick();
      http.expectOne('/api/evaluation/skipped').flush(SKIPPED);
    });
    http.expectOne('/api/pipeline').flush(pipelineWith('idle', 2));
    await settle();

    expect(element.querySelector('[role=alert]')?.textContent).toContain(
      'A built-in run started meanwhile; reset once it has ended.',
    );
    expect(rows()).toHaveLength(2);
  });

  it('keeps the reset inactive while a built-in run goes', async () => {
    await show(SKIPPED, 'running');

    expect(resetButton().disabled).toBe(true);
    expect(element.querySelector('.actions .note')?.textContent).toBe(
      'Available once the built-in run has ended.',
    );
  });
});
