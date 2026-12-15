import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { DuplicateDecision, RelatedMember } from '../api/duplicate';
import { flushProblem } from '../api/problem-testing';
import { expectBusy } from '../api/write-testing';
import { detail } from '../review/test-data';
import { CompareHost } from './compare-host';
import {
  comparison,
  duplicateVacancy,
  relatedMember,
  systemDecision,
  userDecision,
} from './test-data';
import { Formats } from '../i18n/i18n';
import { en } from '../i18n/en';

const F = new Formats('en-GB');

const MERGED: RelatedMember[] = [
  relatedMember(duplicateVacancy({ id: 'v1' })),
  relatedMember(duplicateVacancy({ id: 'v2', status: 'merged' }), { mergedInto: 'v1' }),
];
const LINKED: RelatedMember[] = [
  relatedMember(duplicateVacancy({ id: 'v1' })),
  relatedMember(duplicateVacancy({ id: 'v2' }), {
    duplicateOf: { vacancyId: 'v1', similarity: 0.74, kind: 'doubtful' },
  }),
];

const COMPARE = '/api/vacancies/v2/compare/v1';

describe('CompareHost', () => {
  let fixture: ComponentFixture<CompareHost>;
  let http: HttpTestingController;
  let element: HTMLElement;
  let changed: number;

  async function open(
    members: RelatedMember[],
    journal: DuplicateDecision[],
    down: readonly string[] = [],
  ): Promise<void> {
    TestBed.configureTestingModule({ providers: [provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(CompareHost);
    fixture.componentRef.setInput('base', 'v2');
    fixture.componentRef.setInput('other', 'v1');
    changed = 0;
    fixture.componentInstance.changed.subscribe(() => changed++);
    TestBed.tick();
    const answer = (url: string, body: object) => {
      const request = http.expectOne(url);
      if (down.includes(url)) flushProblem(request, 503, 'Down');
      else request.flush(body);
    };
    answer(COMPARE, comparison());
    answer('/api/vacancies/v2/related', { id: 'v2', members });
    answer('/api/duplicates/decisions?vacancyId=v2&otherId=v1', journal);
    answer('/api/sources', [
      { id: 'jobsch', badge: { name: 'jobs.ch', letter: 'J', color: '#e30613' } },
    ]);
    await settle();
    element = fixture.nativeElement;
  }

  async function settle(): Promise<void> {
    for (let round = 0; round < 3; round++) {
      TestBed.tick();
      await new Promise((resolve) => setTimeout(resolve));
      http
        .match('/api/pipeline')
        .forEach((r) => r.flush(null, { status: 503, statusText: 'Down' }));
    }
    fixture.detectChanges();
  }

  afterEach(() => {
    http.match('/api/pipeline');
    http.verify();
  });

  const buttons = () =>
    [...element.querySelectorAll<HTMLButtonElement>('.cmp-actions button')].map((b) =>
      b.textContent?.trim(),
    );

  it('says who decided last with the numbers the server read', async () => {
    await open(MERGED, [systemDecision(), userDecision({ verdict: 'merged' })]);

    expect(element.querySelector('.cmp-sig')?.textContent).toBe(
      `Merged by you, ${F.dayMonth(userDecision().at)} · 95% contained · other site`,
    );
  });

  it('gives the containment of a pair never decided on', async () => {
    await open([], []);

    expect(element.querySelector('.cmp-sig')?.textContent).toBe(
      'Not decided on yet · 95% contained',
    );
    expect(buttons()).toEqual(['Merge']);
  });

  it('splits a merged pair and tells the page', async () => {
    await open(MERGED, [systemDecision()]);
    expect(buttons()).toEqual(['Split']);

    element.querySelector<HTMLButtonElement>('.cmp-actions button')!.click();
    http
      .expectOne({ method: 'POST', url: '/api/vacancies/v2/split' })
      .flush(detail({ id: 'v2', status: 'fetched' }));
    await vi.waitFor(() => expect(changed).toBe(1));
    http.match('/api/vacancies/v2/related').forEach((r) => r.flush({ id: 'v2', members: [] }));
    http.match((r) => r.url === '/api/duplicates/decisions').forEach((r) => r.flush([]));
    await settle();

    expect(element.querySelector('.cmp-done')?.textContent).toBe(
      'Split. The merged one waits for evaluation.',
    );
  });

  it('sends one merge for two presses and takes no other press while it runs', async () => {
    await open(LINKED, [systemDecision({ verdict: 'doubtful' })]);
    const [merge, apart] = [...element.querySelectorAll<HTMLButtonElement>('.cmp-actions button')];
    merge.click();
    merge.click();
    const request = http.expectOne({ method: 'POST', url: '/api/vacancies/v2/merge' });
    apart.click();
    TestBed.tick();

    expectBusy(merge, apart);
    http.expectNone({ method: 'DELETE', url: '/api/vacancies/v2/duplicate' });
    request.flush(detail({ id: 'v1' }));
    await vi.waitFor(() => expect(changed).toBe(1));
    http.match('/api/vacancies/v2/related').forEach((r) => r.flush({ id: 'v2', members: [] }));
    http.match((r) => r.url === '/api/duplicates/decisions').forEach((r) => r.flush([]));
  });

  it('merges the later one of a linked pair into the earlier one', async () => {
    await open(LINKED, [systemDecision({ verdict: 'doubtful' })]);
    expect(buttons()).toEqual(['Merge', 'Not a duplicate']);

    element.querySelector<HTMLButtonElement>('.cmp-actions button')!.click();
    const merge = http.expectOne({ method: 'POST', url: '/api/vacancies/v2/merge' });

    expect(merge.request.body).toEqual({ into: 'v1' });
    merge.flush(detail({ id: 'v1' }));
    await vi.waitFor(() => expect(changed).toBe(1));
    http.match('/api/vacancies/v2/related').forEach((r) => r.flush({ id: 'v2', members: [] }));
    http.match((r) => r.url === '/api/duplicates/decisions').forEach((r) => r.flush([]));
  });

  it('says why an action was refused', async () => {
    await open(LINKED, []);

    element.querySelectorAll<HTMLButtonElement>('.cmp-actions button')[1].click();
    flushProblem(
      http.expectOne({ method: 'DELETE', url: '/api/vacancies/v2/duplicate' }),
      409,
      'Vacancy v2 has no link',
    );
    await vi.waitFor(() =>
      expect(element.querySelector('.cmp-done')?.textContent).toBe(
        'Not done: Vacancy v2 has no link',
      ),
    );
    expect(changed).toBe(0);
  });

  const problem = () => element.querySelector('app-load-problem .text')?.textContent;

  const retry = () => {
    element.querySelector<HTMLButtonElement>('app-load-problem button')!.click();
    TestBed.tick();
  };

  it('says why the texts could not be read, and Retry reads only them', async () => {
    await open(LINKED, [], [COMPARE]);
    expect(problem()).toBe(en.problem.serverFailed);

    retry();
    http.expectOne(COMPARE).flush(comparison());
    await settle();

    expect(problem()).toBeUndefined();
    expect(buttons()).toEqual(['Merge', 'Not a duplicate']);
  });

  it('offers nothing without the group, and Retry reads it', async () => {
    await open(MERGED, [], ['/api/vacancies/v2/related']);
    expect(problem()).toBe(en.problem.serverFailed);
    expect(buttons()).toEqual([]);

    retry();
    http.expectOne('/api/vacancies/v2/related').flush({ id: 'v2', members: MERGED });
    await settle();

    expect(buttons()).toEqual(['Split']);
  });

  it('claims nothing about earlier decisions without the journal', async () => {
    await open(LINKED, [], ['/api/duplicates/decisions?vacancyId=v2&otherId=v1']);

    expect(problem()).toBe(en.problem.serverFailed);
    expect(element.querySelector('.cmp-sig')).toBeNull();
  });
});
