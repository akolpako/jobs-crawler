import { expectBusy } from '../api/write-testing';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router, withComponentInputBinding } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { DuplicatePage, DuplicatePair, RelatedMember } from '../api/duplicate';
import { detail } from '../review/test-data';
import {
  duplicatePair,
  duplicateVacancy,
  relatedMember,
  systemDecision,
  userDecision,
} from '../duplicates/test-data';
import { DuplicatesPage, segmentCount, segmentVerdicts } from './duplicates-page';
import { Formats } from '../i18n/i18n';
import { attention, PIPELINE } from '../pipeline/test-data';

const F = new Formats('en-GB');

const MERGED = duplicatePair();
const KEPT_APART = duplicatePair({
  decision: userDecision({ vacancyId: 'v3', otherId: 'v4', verdict: 'not_duplicate' }),
  checked: systemDecision({ vacancyId: 'v3', otherId: 'v4', verdict: 'doubtful' }),
  vacancy: duplicateVacancy({ id: 'v3', role: 'Senior Java Engineer' }),
  other: duplicateVacancy({ id: 'v4', role: 'Senior Java Engineer, Client Data' }),
});
const GROUP: RelatedMember[] = [
  relatedMember(duplicateVacancy({ id: 'v1' })),
  relatedMember(MERGED.vacancy!, { mergedInto: 'v1' }),
];

const NO_COUNTS: DuplicatePage['counts'] = {
  merged: 0,
  merged_hidden: 0,
  parallel: 0,
  reposted: 0,
  doubtful: 0,
  none: 0,
  not_duplicate: 0,
  split: 0,
};

const COUNTS: DuplicatePage['counts'] = {
  merged: 4,
  merged_hidden: 1,
  parallel: 2,
  reposted: 0,
  doubtful: 3,
  none: 7,
  not_duplicate: 1,
  split: 0,
};

function page(items: DuplicatePair[], counts = COUNTS): DuplicatePage {
  return { items, page: 0, size: 50, total: items.length, counts };
}

describe('segmentVerdicts', () => {
  it('lists every verdict but no duplicate, unless asked to', () => {
    expect(segmentVerdicts('all', false)).not.toContain('none');
    expect(segmentVerdicts('all', true)).toEqual([]);
  });

  it('counts a hidden merge as a merge', () => {
    expect(segmentVerdicts('merged', false)).toEqual(['merged', 'merged_hidden']);
    expect(segmentVerdicts('doubtful', true)).toEqual(['doubtful']);
  });
});

describe('segmentCount', () => {
  it('adds a hidden merge to the merges', () => {
    expect(segmentCount(COUNTS, 'merged', false)).toBe(5);
  });

  it('counts every verdict in All, the pairs found different only while shown', () => {
    expect(segmentCount(COUNTS, 'all', false)).toBe(11);
    expect(segmentCount(COUNTS, 'all', true)).toBe(18);
  });
});

describe('DuplicatesPage', () => {
  let http: HttpTestingController;
  let harness: RouterTestingHarness;
  let element: HTMLElement;

  async function open(
    url = '/collect/duplicates',
    pairs = [MERGED, KEPT_APART],
    counts = COUNTS,
    sourcesDown = false,
  ): Promise<void> {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClientTesting(),
        provideRouter(
          [
            { path: 'collect/duplicates', component: DuplicatesPage },
            { path: 'vacancy/:id', children: [] },
          ],
          withComponentInputBinding(),
        ),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    harness = await RouterTestingHarness.create();
    void harness.navigateByUrl(url);
    await vi.waitFor(() => listRequest().flush(page(pairs, counts)));
    const sources = http.expectOne('/api/sources');
    if (sourcesDown) sources.flush(null, { status: 503, statusText: 'Down' });
    else
      sources.flush([
        { id: 'linkedin', badge: { name: 'LinkedIn', letter: 'in', color: '#0a66c2' } },
      ]);
    await settle();
    element = harness.routeNativeElement as HTMLElement;
  }

  function listRequest() {
    return http.expectOne((r) => r.url === '/api/duplicates');
  }

  const segments = () =>
    [...element.querySelectorAll('app-toolbar .seg button')].map((b) =>
      b.textContent?.replace(/\s+/g, ' ').trim(),
    );
  const options = () =>
    [...element.querySelectorAll('app-toolbar select option')].map((o) => o.textContent?.trim());
  const showDifferent = () => element.querySelector('.show-none')?.textContent?.trim();

  async function settle(): Promise<void> {
    for (let round = 0; round < 6; round++) {
      TestBed.tick();
      await new Promise((resolve) => setTimeout(resolve));
      http
        .match((r) => r.url.endsWith('/related'))
        .forEach((r) => r.flush({ id: r.request.url.split('/')[3], members: GROUP }));
      http
        .match((r) => r.url === '/api/duplicates/decisions')
        .forEach((r) =>
          r.flush([
            userDecision({ verdict: 'not_duplicate', at: '2026-11-11T06:00:00Z' }),
            systemDecision({ verdict: 'doubtful', at: '2026-11-12T06:00:00Z' }),
            MERGED.decision,
          ]),
        );
      http
        .match('/api/pipeline')
        .forEach((r) => r.flush(null, { status: 503, statusText: 'Down' }));
    }
    harness.detectChanges();
  }

  afterEach(() => {
    http.match('/api/pipeline');
    http.verify();
  });

  it('draws nothing of the list before the pipeline, then the problem with the list', async () => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClientTesting(),
        provideRouter([{ path: 'collect/duplicates', component: DuplicatesPage }]),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    harness = await RouterTestingHarness.create();
    void harness.navigateByUrl('/collect/duplicates');
    await vi.waitFor(() => listRequest().flush(page([])));
    http.expectOne('/api/sources').flush([]);
    const pipeline = await vi.waitFor(() => http.expectOne('/api/pipeline'));
    await new Promise((resolve) => setTimeout(resolve));
    harness.detectChanges();
    element = harness.routeNativeElement as HTMLElement;

    expect(element.querySelector('app-toolbar')).toBeNull();

    pipeline.flush({
      ...PIPELINE,
      attention: [attention({ kind: 'source_empty', name: 'jobs.ch' })],
    });
    await settle();

    expect(element.querySelector('app-stage-problems .text')?.textContent).toContain('jobs.ch');
    expect(element.querySelector('app-toolbar')).not.toBeNull();
  });

  it('asks for every verdict but no duplicate', async () => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClientTesting(),
        provideRouter([{ path: 'collect/duplicates', component: DuplicatesPage }]),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    harness = await RouterTestingHarness.create();
    void harness.navigateByUrl('/collect/duplicates');

    const request = await vi.waitFor(() => listRequest());

    expect(request.request.params.getAll('verdict')).toEqual([
      'merged',
      'merged_hidden',
      'parallel',
      'reposted',
      'doubtful',
      'not_duplicate',
      'split',
    ]);
    request.flush(page([]));
    http.match('/api/sources').forEach((r) => r.flush([]));
  });

  it('draws the pairs without the sources, and Retry reads only them', async () => {
    await open('/collect/duplicates', [MERGED, KEPT_APART], COUNTS, true);
    expect(element.querySelectorAll('app-duplicate-list li')).toHaveLength(2);
    expect(element.querySelector('app-load-problem .text')).not.toBeNull();

    element.querySelector<HTMLButtonElement>('app-load-problem button')!.click();
    TestBed.tick();
    http.expectOne('/api/sources').flush([]);
    http.expectNone((request) => request.url === '/api/duplicates');
    await settle();

    expect(element.querySelector('app-load-problem')).toBeNull();
  });

  it('lists the pairs with the first one selected', async () => {
    await open();

    const rows = element.querySelectorAll('app-duplicate-list li');
    expect(rows).toHaveLength(2);
    expect(rows[0].classList).toContain('is-current');
    expect(rows[0].querySelector('.first b')?.textContent).toBe('Tech Lead Payments');
    expect(rows[0].querySelector('.and')?.textContent).toBe('and Tech Lead, Payments Platform');
    expect(rows[1].querySelector('.nums')?.textContent?.replace(/\s+/g, ' ')).toBe(
      `95% · you, ${F.dayMonth(KEPT_APART.decision.at)}`,
    );
    expect(rows[1].querySelector('.share')?.getAttribute('aria-description')).toBe(
      '95% of its text is in the other posting',
    );
  });

  it('shows the pair: its title, the verdict, the two postings earlier first and the decisions newest first', async () => {
    await open();

    expect(element.querySelector('[pane] h2')?.textContent).toBe('Tech Lead Payments');
    expect(element.querySelector('[pane] .screen-head app-pill')?.textContent?.trim()).toBe(
      'Merged',
    );
    expect(
      [...element.querySelectorAll('app-posting-box .head')].map((h) => h.textContent?.trim()),
    ).toEqual([
      'jobschjobsch, 13 Nov · earlier',
      'LinkedInLinkedIn, 13 Nov · merged into the earlier',
    ]);
    const log = [...element.querySelectorAll('app-timeline li')].map((li) =>
      li.textContent?.replace(/\s+/g, ' ').trim(),
    );
    expect(log[0]).toContain('System: merged. Text 95% contained, from 90% it merges.');
    expect(log[1]).toContain('System: possible duplicate.');
  });

  it('writes the decision of the user once', async () => {
    await open();

    const log = [...element.querySelectorAll('app-timeline li')].map((li) =>
      li.textContent?.replace(/\s+/g, ' ').trim(),
    );
    expect(log[2]).toContain('You: not a duplicate.');
    expect(log[2]?.match(/not a duplicate/g)).toHaveLength(1);
  });

  it('offers Split on a merged pair and sends it for the merged one', async () => {
    await open();
    const actions = [...element.querySelectorAll<HTMLButtonElement>('[pane] .actions button')];
    expect(actions.map((b) => b.textContent?.trim())).toEqual(['Compare…', 'Split']);
    expect(actions.filter((b) => b.classList.contains('primary'))).toEqual([]);

    actions[1].click();
    http
      .expectOne({ method: 'POST', url: '/api/vacancies/v2/split' })
      .flush(detail({ id: 'v2', status: 'fetched' }));
    await vi.waitFor(() => listRequest().flush(page([MERGED, KEPT_APART])));
    await settle();

    expect(element.querySelector('[pane] .notice-ok')?.textContent).toBe(
      'Split. The merged one waits for evaluation.',
    );
  });

  it('sends one split for two presses, busy and focused while it runs', async () => {
    await open();
    const split = () => element.querySelectorAll<HTMLButtonElement>('[pane] .actions button')[1];
    split().focus();

    split().click();
    split().click();
    const request = http.expectOne({ method: 'POST', url: '/api/vacancies/v2/split' });
    TestBed.tick();

    expectBusy(split());
    expect(document.activeElement).toBe(split());
    request.flush(detail({ id: 'v2', status: 'fetched' }));
    await vi.waitFor(() => listRequest().flush(page([MERGED, KEPT_APART])));
    await settle();
  });

  it('opens Compare with the other vacancy of the pair in the query', async () => {
    await open();
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);

    element.querySelector<HTMLButtonElement>('[pane] .actions button')!.click();

    expect(navigate).toHaveBeenCalledWith([], {
      queryParams: { compare: 'v1' },
      queryParamsHandling: 'merge',
    });
  });

  it('shows the checks that found no duplicate when asked', async () => {
    await open();

    element.querySelector<HTMLInputElement>('.show-none input')!.click();
    const request = await vi.waitFor(() => listRequest());

    expect(request.request.params.getAll('verdict')).toBeNull();
    request.flush(page([]));
    await settle();
  });

  it('counts the pairs of every segment, not only of the one shown', async () => {
    await open();

    expect(segments()).toEqual(['All 11', 'Merged 5', 'Possible duplicate 3']);
    expect(showDifferent()).toBe('Show pairs found different (7)');
  });

  it('keeps the counts while another filter loads, and adds the pairs found different to All', async () => {
    await open();

    element.querySelector<HTMLInputElement>('.show-none input')!.click();
    const request = await vi.waitFor(() => listRequest());
    harness.detectChanges();
    expect(segments()).toEqual(['All 18', 'Merged 5', 'Possible duplicate 3']);

    request.flush(page([]));
    await settle();
  });

  it('prints no zero count', async () => {
    await open('/collect/duplicates', [], NO_COUNTS);

    expect(segments()).toEqual(['All', 'Merged', 'Possible duplicate']);
    expect(options()).toEqual([
      'Other verdicts',
      'Parallel',
      'Reposted',
      'Not a duplicate',
      'Split',
    ]);
    expect(showDifferent()).toBe('Show pairs found different');
    expect(element.querySelector('app-empty-state')?.textContent).toContain('No pairs here');
  });

  it('narrows the list by a verdict', async () => {
    await open();

    element.querySelectorAll<HTMLButtonElement>('app-toolbar .seg button')[2].click();
    const request = await vi.waitFor(() => listRequest());

    expect(request.request.params.getAll('verdict')).toEqual(['doubtful']);
    request.flush(page([]));
    await settle();
    expect(element.querySelector('app-empty-state')?.textContent).toContain('No pairs here');
  });

  it('keeps the other verdicts in a select, and Different among them only while shown', async () => {
    await open();
    expect(options()).toEqual([
      'Other verdicts',
      'Parallel (2)',
      'Reposted',
      'Not a duplicate (1)',
      'Split',
    ]);

    element.querySelector<HTMLInputElement>('.show-none input')!.click();
    (await vi.waitFor(() => listRequest())).flush(page([]));
    await settle();
    expect(options()).toContain('Different (7)');

    const select = element.querySelector<HTMLSelectElement>('app-toolbar select')!;
    select.value = 'none';
    select.dispatchEvent(new Event('change'));
    const request = await vi.waitFor(() => listRequest());

    expect(request.request.params.getAll('verdict')).toEqual(['none']);
    request.flush(page([]));
    await settle();
  });
});
