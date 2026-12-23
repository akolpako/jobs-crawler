import {
  HttpTestingController,
  provideHttpClientTesting,
  TestRequest,
} from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router, withComponentInputBinding } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { DuplicateOriginal, Review } from '../api/review';
import { source } from '../collect/test-data';
import { ReviewPage } from './review-page';
import { FOLLOW_UP_MS } from '../shared/follow-up-clicks';
import { DuplicateDecision, RelatedMember } from '../api/duplicate';
import { duplicateVacancy, relatedMember, systemDecision } from '../duplicates/test-data';
import { company, detail, list, review, row } from './test-data';
import { flushProblem } from '../api/problem-testing';
import { expectOneRequestPerPress } from '../api/write-testing';
import { en } from '../i18n/en';

const REASONS = [
  { key: 'minus_2', label: 'Consulting' },
  { key: 'other', label: 'Other' },
];

const REJECTED_BEFORE = {
  reason: 'minus_2',
  label: 'Consulting',
  at: '2026-11-20T09:00:00Z',
  prepared: false,
};

const REVIEW = review([
  list('A', [row(), row({ id: 'v2', role: 'Staff Engineer', companyId: null })]),
  list('B', [row({ id: 'v3', role: 'Senior Engineer', group: 'B', companyId: null })]),
  list('watch', [
    row({
      id: 'v4',
      role: 'Infra Engineer',
      companyId: null,
      watched: true,
      companyWatched: true,
    }),
  ]),
]);

const THREE_IN_A = review([list('A', [row(), row({ id: 'v2' }), row({ id: 'v9' })])]);

describe('ReviewPage', () => {
  let http: HttpTestingController;
  let harness: RouterTestingHarness;
  let element: HTMLElement;
  /** The group and the journal the server answers. */
  let group: RelatedMember[] = [];
  let journal: DuplicateDecision[] = [];
  /** The addresses the server fails to read. */
  let down: string[] = [];
  /** What `performance.now()` gives the page: a step of the test is one press, `settle` lets the press end. */
  let now = 0;

  beforeEach(() => {
    vi.spyOn(performance, 'now').mockImplementation(() => now);
  });

  async function open(url = '/review', answer: Review = REVIEW): Promise<void> {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClientTesting(),
        provideRouter(
          [
            { path: 'review', component: ReviewPage },
            { path: 'vacancy/:id', children: [] },
            { path: 'settings/places', children: [] },
          ],
          withComponentInputBinding(),
        ),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    harness = await RouterTestingHarness.create();
    void harness.navigateByUrl(url);
    await vi.waitFor(() => http.expectOne('/api/review').flush(answer));
    respond(http.expectOne('/api/reject-reasons'), REASONS);
    respond(http.expectOne('/api/sources'), [
      source('jobsch', { badge: { name: 'jobs.ch', letter: 'J', color: '#e30613' } }),
    ]);
    await settle();
    element = harness.routeNativeElement as HTMLElement;
  }

  function respond(request: TestRequest, body: object): void {
    if (down.includes(request.request.url)) flushProblem(request, 503, 'Down');
    else request.flush(body);
  }

  /** Answers what the pane and the strip read until nothing more is asked, then lets the page render. */
  async function settle(): Promise<void> {
    now += FOLLOW_UP_MS;
    for (let round = 0; round < 10; round++) {
      TestBed.tick();
      await new Promise((resolve) => setTimeout(resolve));
      const reads = http.match((r) => r.method === 'GET' && r.url !== '/api/review');
      for (const read of reads.filter((r) => !r.cancelled)) {
        const url = read.request.url;
        if (down.includes(url)) flushProblem(read, 503, 'Down');
        else if (url.endsWith('/related')) read.flush({ id: url.split('/')[3], members: group });
        else if (url === '/api/duplicates/decisions') read.flush(journal);
        else if (url.startsWith('/api/vacancies/'))
          read.flush(detail({ id: url.split('/').at(-1) }));
        else if (url.startsWith('/api/companies/')) read.flush(company());
        else read.flush(null, { status: 503, statusText: 'Down' });
      }
      if (reads.length === 0 && round > 0) break;
    }
    harness.detectChanges();
  }

  async function press(key: string, target: EventTarget = document.body): Promise<void> {
    target.dispatchEvent(new KeyboardEvent('keydown', { key, bubbles: true, cancelable: true }));
    await settle();
  }

  /** A decision leaves its request open, which `whenStable` would wait for; the test answers it. */
  function decide(key: string): void {
    document.body.dispatchEvent(
      new KeyboardEvent('keydown', { key, bubbles: true, cancelable: true }),
    );
    TestBed.tick();
  }

  function patch(id: string) {
    return vi.waitFor(() =>
      http.expectOne({ method: 'PATCH', url: `/api/vacancies/${id}/status` }),
    );
  }

  afterEach(() => {
    http.match('/api/pipeline');
    http.verify();
    group = [];
    journal = [];
    down = [];
    vi.restoreAllMocks();
  });

  const currentId = () =>
    (element.querySelector('li.is-current') as HTMLElement | null)?.dataset['id'];
  const title = () => element.querySelector('.page-head h2')?.textContent;
  const counts = () =>
    [...element.querySelectorAll('app-list-nav [role=tab] .n')].map((n) => n.textContent?.trim());

  it('opens the first list with its first row in the pane', async () => {
    await open();

    expect(title()).toBe('Group A');
    expect(element.querySelector('.page-head .rule')).toBeNull();
    expect(element.querySelector('app-list-nav [role=tab]')?.getAttribute('aria-description')).toBe(
      'Scores of A',
    );
    expect(counts()).toEqual(['2', '1', '1']);
    expect(currentId()).toBe('v1');
    expect(element.querySelector('app-vacancy-preview h3')?.textContent).toBe('Tech Lead Payments');
    expect(element.querySelector('app-company-card')?.textContent).toContain('Card acquirer');
    expect(
      element.querySelector('app-review-progress')?.textContent?.replace(/\s+/g, ' ').trim(),
    ).toBe('3 left');
  });

  it('opens the list named in the query', async () => {
    await open('/review?list=watch');

    expect(title()).toBe('Watch list');
    expect(currentId()).toBe('v4');
  });

  it('moves between the rows with j and k', async () => {
    await open();

    await press('j');
    expect(currentId()).toBe('v2');
    await press('j');
    expect(currentId()).toBe('v2');
    await press('k');
    expect(currentId()).toBe('v1');
  });

  it('is one stop of Tab, the current row, and moves with the arrows from a focused row', async () => {
    await open();
    const row = (id: string) => element.querySelector<HTMLElement>(`li[data-id="${id}"]`)!;

    expect([row('v1').tabIndex, row('v2').tabIndex]).toEqual([0, -1]);
    await press('ArrowDown', row('v1'));
    expect(currentId()).toBe('v2');
    expect([row('v1').tabIndex, row('v2').tabIndex]).toEqual([-1, 0]);
    await press('ArrowUp', row('v2'));
    expect(currentId()).toBe('v1');
  });

  it('leaves the arrows to the page outside a row', async () => {
    await open();

    await press('ArrowDown');

    expect(currentId()).toBe('v1');
  });

  it('shortlists with s: the row stays dimmed with the outcome and the cursor moves on', async () => {
    await open();

    decide('s');
    const request = await patch('v1');
    expect(request.request.body).toEqual({ status: 'shortlisted' });
    request.flush(detail({ status: 'shortlisted' }));
    await settle();

    const decided = element.querySelector('li[data-id=v1]');
    expect(decided?.classList).toContain('is-decided');
    expect(decided?.querySelector('.outcome .text')?.textContent).toBe(
      'Shortlisted. Prepare it with /jobs prepare.',
    );
    expect(currentId()).toBe('v2');
    expect(counts()).toEqual(['1', '1', '1']);
    expect(element.querySelector('app-review-progress')?.textContent).toContain('2');
  });

  it('rejects with x and a reason number, ignoring the list keys while the picker is open', async () => {
    await open();

    await press('x');
    expect(element.querySelector('app-reason-picker')).not.toBeNull();
    decide('1');

    const request = await patch('v1');
    expect(request.request.body).toEqual({ status: 'rejected', reason: 'minus_2' });
    request.flush(detail({ status: 'rejected' }));
    await settle();
    expect(title()).toBe('Group A');
    expect(element.querySelector('li[data-id=v1] .outcome .text')?.textContent).toBe(
      'Rejected: consulting.',
    );
    expect(element.querySelector('app-reason-picker')).toBeNull();
  });

  it('closes the reason picker with Esc', async () => {
    await open();

    await press('x');
    await press('Escape');

    expect(element.querySelector('app-reason-picker')).toBeNull();
    expect(element.querySelector('app-vacancy-preview .actions')).not.toBeNull();
  });

  it('closes the reason picker with an Esc typed before the picker is drawn', async () => {
    await open();

    for (const key of ['x', 'Escape']) {
      document.body.dispatchEvent(
        new KeyboardEvent('keydown', { key, bubbles: true, cancelable: true }),
      );
    }
    await settle();

    expect(element.querySelector('app-reason-picker')).toBeNull();
    expect(element.querySelector('app-vacancy-preview .actions')).not.toBeNull();
  });

  it('rolls a decision back with a notice when the server refuses it', async () => {
    await open();

    decide('s');
    flushProblem(await patch('v1'), 409, 'Status new does not allow it');
    await settle();

    expect(element.querySelector('li[data-id=v1]')?.classList).not.toContain('is-decided');
    expect(currentId()).toBe('v1');
    expect(counts()).toEqual(['2', '1', '1']);
    expect(element.querySelector('[role=alert]')?.textContent).toContain(
      'Tech Lead Payments: Status new does not allow it',
    );
  });

  it('shows a cleared list with a way to the next list that has rows, also with l', async () => {
    await open('/review?list=B');

    decide('s');
    (await patch('v3')).flush(detail());
    await settle();

    expect(element.querySelector('app-empty-state h3')?.textContent).toBe('Group B is clear');
    expect(element.querySelector('app-empty-state button')?.textContent).toBe(
      'Go to Watch list (1)',
    );

    await press('l');
    expect(TestBed.inject(Router).url).toBe('/review?list=watch');
  });

  it('switches lists with h, l and numbers, and drops the decided rows of a list left', async () => {
    await open();
    decide('s');
    (await patch('v1')).flush(detail());
    await settle();

    await press('l');
    expect(title()).toBe('Group B');
    await press('3');
    expect(title()).toBe('Watch list');
    await press('1');
    expect(title()).toBe('Group A');
    expect(element.querySelector('li[data-id=v1]')).toBeNull();
    await press('h');
    expect(TestBed.inject(Router).url).toBe('/review?list=A');
  });

  it('opens the vacancy with o', async () => {
    await open();

    await press('o');

    expect(TestBed.inject(Router).url).toBe('/vacancy/v1');
  });

  it('opens the place of the Location fact in Settings → Places', async () => {
    await open();

    element.querySelector<HTMLAnchorElement>('app-fact-grid app-place a')!.click();

    await vi.waitFor(() =>
      expect(TestBed.inject(Router).url).toBe('/settings/places?place=zurich'),
    );
  });

  it('ignores keys inside inputs and with modifiers', async () => {
    await open();
    const input = document.createElement('input');
    document.body.append(input);

    await press('j', input);
    document.body.dispatchEvent(new KeyboardEvent('keydown', { key: 'j', metaKey: true }));
    await settle();

    expect(currentId()).toBe('v1');
    input.remove();
  });

  it('says when there is nothing to review', async () => {
    await open('/review', review([]));

    expect(element.querySelector('app-empty-state h3')?.textContent).toBe('Nothing to review');
  });

  it('opens the first list with rows to decide, and says a list empty from the start has nothing yet', async () => {
    await open(
      '/review',
      review([list('A', []), list('B', [row({ id: 'v3', group: 'B', companyId: null })])]),
    );

    expect(title()).toBe('Group B');
    await press('h');
    expect(element.querySelector('app-empty-state h3')?.textContent).toBe('Nothing here yet');
    expect(element.querySelector('app-empty-state p')?.textContent).toContain(
      'Vacancies come here once the next collection is evaluated.',
    );
  });

  it('takes a shortlisting back with u on the selected decided row', async () => {
    await open();
    decide('s');
    (await patch('v1')).flush(detail({ status: 'shortlisted' }));
    await settle();

    (element.querySelector('li[data-id=v1] .head') as HTMLElement).click();
    await settle();
    expect(element.querySelector('app-vacancy-preview .decided')?.textContent).toContain(
      'Shortlisted.',
    );
    decide('u');
    const request = await patch('v1');
    expect(request.request.body).toEqual({ status: 'new' });
    request.flush(detail());
    await settle();

    expect(element.querySelector('li[data-id=v1]')?.classList).not.toContain('is-decided');
    expect(currentId()).toBe('v1');
    expect(counts()).toEqual(['2', '1', '1']);
  });

  it('takes a rejection back with u right after it and returns to its row', async () => {
    await open();
    await press('x');
    decide('1');
    (await patch('v1')).flush(detail({ status: 'rejected' }));
    await settle();
    expect(currentId()).toBe('v2');

    decide('u');
    const request = await patch('v1');
    expect(request.request.body).toEqual({ status: 'new' });
    request.flush(detail());
    await settle();

    expect(element.querySelector('li[data-id=v1]')?.classList).not.toContain('is-decided');
    expect(currentId()).toBe('v1');
    expect(counts()).toEqual(['2', '1', '1']);
  });

  it('takes the last decision back with u while an older decided row is selected', async () => {
    await open('/review', THREE_IN_A);
    decide('s');
    (await patch('v1')).flush(detail({ status: 'shortlisted' }));
    await settle();
    decide('s');
    (await patch('v2')).flush(detail({ id: 'v2', status: 'shortlisted' }));
    await settle();
    (element.querySelector('li[data-id=v1] .head') as HTMLElement).click();
    await settle();

    decide('u');
    (await patch('v2')).flush(detail({ id: 'v2' }));
    await settle();

    expect(element.querySelector('li[data-id=v1]')?.classList).toContain('is-decided');
    expect(element.querySelector('li[data-id=v2]')?.classList).not.toContain('is-decided');
    expect(currentId()).toBe('v2');
  });

  it('marks with u only the Undo button of the decision u takes back', async () => {
    await open('/review', THREE_IN_A);
    decide('s');
    (await patch('v1')).flush(detail({ status: 'shortlisted' }));
    await settle();
    decide('s');
    (await patch('v2')).flush(detail({ id: 'v2', status: 'shortlisted' }));
    await settle();
    const undoText = (selector: string) =>
      element.querySelector(selector)?.textContent?.replace(/\s+/g, ' ').trim();
    (element.querySelector('li[data-id=v1] .head') as HTMLElement).click();
    await settle();

    expect(undoText('li[data-id=v1] .outcome button')).toBe('Undo');
    expect(undoText('li[data-id=v2] .outcome button')).toBe('Undo u');

    element.querySelector<HTMLButtonElement>('li[data-id=v2] .outcome button')!.click();
    TestBed.tick();
    (await patch('v2')).flush(detail({ id: 'v2' }));
    await settle();

    expect(undoText('li[data-id=v1] .outcome button')).toBe('Undo u');
  });

  it('takes a rejection back with Undo in its row', async () => {
    await open();
    await press('x');
    decide('1');
    (await patch('v1')).flush(detail({ status: 'rejected' }));
    await settle();

    element.querySelector<HTMLButtonElement>('li[data-id=v1] .outcome button')!.click();
    TestBed.tick();
    const request = await patch('v1');
    expect(request.request.body).toEqual({ status: 'new' });
    request.flush(detail());
    await settle();

    expect(element.querySelector('li[data-id=v1]')?.classList).not.toContain('is-decided');
    expect(currentId()).toBe('v1');
  });

  it('takes the last rejection back from the cleared list', async () => {
    await open('/review?list=B');
    await press('x');
    decide('1');
    (await patch('v3')).flush(detail({ status: 'rejected' }));
    await settle();
    expect(element.querySelector('app-empty-state h3')?.textContent).toBe('Group B is clear');

    element.querySelector<HTMLButtonElement>('app-empty-state button.secondary')!.click();
    TestBed.tick();
    const request = await patch('v3');
    expect(request.request.body).toEqual({ status: 'new' });
    request.flush(detail({ id: 'v3' }));
    await settle();

    expect(element.querySelector('app-empty-state')).toBeNull();
    expect(currentId()).toBe('v3');
  });

  it('decides again with a notice when the server refuses to take a decision back', async () => {
    await open();
    decide('s');
    (await patch('v1')).flush(detail({ status: 'shortlisted' }));
    await settle();
    (element.querySelector('li[data-id=v1] .head') as HTMLElement).click();
    await settle();

    decide('u');
    flushProblem(await patch('v1'), 409, 'Vacancy v1 is PREPARING');
    await settle();

    expect(element.querySelector('li[data-id=v1]')?.classList).toContain('is-decided');
    expect(element.querySelector('[role=alert]')?.textContent).toContain('Vacancy v1 is PREPARING');
  });

  describe('watch list', () => {
    const ids = () =>
      [...element.querySelectorAll('li[app-vacancy-row]')].map(
        (li) => (li as HTMLElement).dataset['id'],
      );

    function watchRequest(id: string, method: 'PUT' | 'DELETE') {
      return vi.waitFor(() => http.expectOne({ method, url: `/api/vacancies/${id}/watch` }));
    }

    it('watches a row of a band with w and shows it in the watch list once the band is left', async () => {
      await open();

      decide('w');
      (await watchRequest('v1', 'PUT')).flush(detail({ watched: true }));
      await settle();
      expect(element.querySelector('li[data-id=v1] .outcome .text')?.textContent).toBe(
        'Watched. It moves to the Watch list.',
      );
      await press('3');

      expect(ids()).toEqual(['v4', 'v1']);
    });

    it('takes a watch back with u', async () => {
      await open();
      decide('w');
      (await watchRequest('v1', 'PUT')).flush(detail({ watched: true }));
      await settle();
      (element.querySelector('li[data-id=v1] .head') as HTMLElement).click();
      await settle();

      decide('u');
      (await watchRequest('v1', 'DELETE')).flush(detail());
      await settle();

      expect(element.querySelector('li[data-id=v1]')?.classList).not.toContain('is-decided');
    });

    it('unwatches a row the user watches and shows it in its band once the watch list is left', async () => {
      await open(
        '/review?list=watch',
        review([
          list('A', []),
          list('watch', [
            row({ id: 'v5', group: 'A', watched: true }),
            row({ id: 'v6', watched: true, companyWatched: true }),
          ]),
        ]),
      );

      decide('w');
      (await watchRequest('v5', 'DELETE')).flush(detail({ id: 'v5' }));
      await settle();
      expect(element.querySelector('li[data-id=v5] .outcome .text')?.textContent).toBe(
        'Unwatched. Back in Group A.',
      );
      await press('1');

      expect(ids()).toEqual(['v5']);
    });

    it('unwatches a row of a watched company and says the company stays watched', async () => {
      await open(
        '/review?list=watch',
        review([
          list('A', [], { name: 'Group A' }),
          list('watch', [
            row({ id: 'v6', group: 'A', watched: true, companyWatched: true }),
            row({ id: 'v7', watched: true }),
          ]),
        ]),
      );

      decide('w');
      (await watchRequest('v6', 'DELETE')).flush(detail({ id: 'v6' }));
      await settle();
      expect(element.querySelector('li[data-id=v6] .outcome .text')?.textContent).toBe(
        'Unwatched. Back in Group A; Halden Pay AG stays watched.',
      );
      await press('1');

      expect(ids()).toEqual(['v6']);
    });

    it('sends a row watched in this visit and then rejected back to the watch list', async () => {
      await open(
        '/review',
        review([
          list('A', [row({ id: 'v1', group: 'A' })], { name: 'Group A' }),
          list('watch', [], { name: 'Watch list' }),
          list('rejected', [row({ id: 'v9', group: 'A', rejection: REJECTED_BEFORE })], {
            name: 'Rejected',
          }),
        ]),
      );
      decide('w');
      (await watchRequest('v1', 'PUT')).flush(detail({ watched: true }));
      await settle();
      await press('2');
      await press('x');
      decide('1');
      (await patch('v1')).flush(detail({ status: 'rejected', watched: true }));
      await settle();
      await press('3');

      decide('u');
      (await patch('v1')).flush(detail({ watched: true }));
      await settle();
      await press('2');

      expect(ids()).toEqual(['v1']);
    });

    it('offers Watch on a row of a band whose company is watched', async () => {
      await open(
        '/review?list=A',
        review([
          list('A', [row({ id: 'v6', companyWatched: true }), row({ id: 'v7' })]),
          list('watch', []),
        ]),
      );

      decide('w');
      (await watchRequest('v6', 'PUT')).flush(detail({ id: 'v6', watched: true }));
      await settle();

      expect(element.querySelector('li[data-id=v6] .outcome .text')?.textContent).toBe(
        'Watched. It moves to the Watch list.',
      );
    });

    it('explains a row of the watch list by the band of its score', async () => {
      await open(
        '/review?list=watch',
        review([
          list('A', [], { name: 'Group A' }),
          list('watch', [row({ id: 'v6', group: 'A', watched: true })], { name: 'Watch list' }),
        ]),
      );

      expect(element.querySelector('app-vacancy-preview h4')?.textContent).toContain('Why Group A');
    });
  });

  describe('rejected lately', () => {
    const REJECTION = {
      reason: 'minus_2',
      label: 'Consulting',
      at: '2026-11-21T09:00:00Z',
      prepared: false,
    };
    const WITH_REJECTED = review([
      list('A', [row()]),
      list('B', []),
      list(
        'rejected',
        [row({ id: 'v7', role: 'Lead Java Developer', group: 'B', rejection: REJECTION })],
        {
          name: 'Rejected',
        },
      ),
    ]);

    it('lists them with a grey count that is no work left, and does not open them first', async () => {
      await open('/review', WITH_REJECTED);

      expect(title()).toBe('Group A');
      expect(
        element.querySelector('app-review-progress')?.textContent?.replace(/\s+/g, ' ').trim(),
      ).toBe('1 left');
      await press('3');
      expect(title()).toBe('Rejected');
      expect(element.querySelector('app-review-progress')).toBeNull();
      expect(element.querySelector('li.is-current app-pill')?.textContent).toContain('Consulting');
      expect(element.querySelector('app-vacancy-preview h4')?.textContent).toContain('Why Group B');
    });

    it('sends one back to its band with u', async () => {
      await open('/review?list=rejected', WITH_REJECTED);

      decide('u');
      const request = await patch('v7');
      expect(request.request.body).toEqual({ status: 'new' });
      request.flush(detail({ id: 'v7' }));
      await settle();
      expect(element.querySelector('app-empty-state button.secondary')?.textContent?.trim()).toBe(
        'Undo: Lead Java Developer',
      );

      await press('2');
      expect(currentId()).toBe('v7');
      expect(
        element.querySelector('app-review-progress')?.textContent?.replace(/\s+/g, ' ').trim(),
      ).toBe('2 left');
    });

    it('rejects one again with u right after sending it back', async () => {
      await open(
        '/review?list=rejected',
        review([
          list('A', []),
          list(
            'rejected',
            [
              row({ id: 'v7', group: 'A', rejection: REJECTION }),
              row({ id: 'v8', group: 'A', rejection: REJECTION }),
            ],
            { name: 'Rejected' },
          ),
        ]),
      );
      decide('u');
      (await patch('v7')).flush(detail({ id: 'v7' }));
      await settle();
      expect(currentId()).toBe('v8');
      expect(element.querySelector('app-vacancy-preview .actions button.primary kbd')).toBeNull();

      decide('u');
      const request = await patch('v7');
      expect(request.request.body).toEqual({ status: 'rejected', reason: 'minus_2' });
      request.flush(detail({ id: 'v7', status: 'rejected' }));
      await settle();

      expect(element.querySelector('li[data-id=v7]')?.classList).not.toContain('is-decided');
      expect(currentId()).toBe('v7');
    });

    it('shows a vacancy rejected in this visit on top of Rejected, once its list is left', async () => {
      await open('/review', WITH_REJECTED);
      await press('x');
      decide('1');
      (await patch('v1')).flush(detail({ status: 'rejected' }));
      await settle();

      await press('3');

      expect(
        [...element.querySelectorAll('li[app-vacancy-row]')].map(
          (li) => (li as HTMLElement).dataset['id'],
        ),
      ).toEqual(['v1', 'v7']);
      expect(currentId()).toBe('v1');
    });

    it('says a rejected row of a watched company is back in the watch list', async () => {
      await open(
        '/review?list=rejected',
        review([
          list('A', []),
          list('watch', [], { name: 'Watch list' }),
          list(
            'rejected',
            [
              row({
                id: 'v8',
                rejection: REJECTION,
                watched: true,
                companyWatched: true,
              }),
              row({ id: 'v7', group: 'B', rejection: REJECTION }),
            ],
            { name: 'Rejected' },
          ),
        ]),
      );

      decide('u');
      (await patch('v8')).flush(detail({ id: 'v8' }));
      await settle();

      expect(element.querySelector('li[data-id="v8"] .outcome .text')?.textContent).toBe(
        'Back in Watch list.',
      );
    });

    it('keeps one rejected after its preparation out of Review', async () => {
      await open(
        '/review?list=rejected',
        review([
          list('rejected', [row({ id: 'v7', rejection: { ...REJECTION, prepared: true } })], {
            name: 'Rejected',
          }),
        ]),
      );

      await press('u');

      http.expectNone({ method: 'PATCH' });
      expect(element.querySelector('app-vacancy-preview .actions')?.textContent).not.toContain(
        'Back to Review',
      );
    });
  });

  describe('similar postings', () => {
    function inGroup(): void {
      group = [
        relatedMember(duplicateVacancy({ id: 'v1' })),
        relatedMember(duplicateVacancy({ id: 'v9', role: 'Tech Lead, Payments' }), {
          mergedInto: 'v1',
          decision: systemDecision({ vacancyId: 'v9', otherId: 'v1' }),
        }),
      ];
    }

    it('offers them in the head of the pane', async () => {
      inGroup();
      await open('/review?list=A');

      expect(element.querySelector('app-vacancy-preview .rel-btn')?.textContent).toContain(
        '1 similar',
      );
      expect(element.querySelector('[aria-label="Similar postings"]')?.textContent).toContain(
        'Text 95% contained, same title',
      );
    });

    it('shows no menu without similar postings', async () => {
      await open('/review?list=A');

      expect(element.querySelector('app-vacancy-preview .rel-btn')).toBeNull();
    });
  });

  describe('possible duplicates', () => {
    const ORIGINAL: DuplicateOriginal = {
      id: 'v1',
      role: 'Tech Lead Payments',
      company: 'Halden Pay AG',
      city: 'Zurich',
      places: row().places,
      remoteSpelling: null,
      noPlaceSpelling: null,
      status: 'new',
      postedAt: '2026-11-11',
      sources: row().sources,
      similarity: 0.74,
    };
    const WITH_PAIR = review([
      list('A', [row()]),
      list(
        'duplicates',
        [
          row({ id: 'v5', companyId: null, group: null, duplicate: ORIGINAL }),
          row({ id: 'v6', companyId: null, group: null, duplicate: ORIGINAL }),
        ],
        { name: 'Possible duplicates' },
      ),
    ]);

    it('shows the pair with its similarity in the pane and on the row', async () => {
      await open('/review?list=duplicates', WITH_PAIR);

      expect(element.querySelector('app-duplicate-preview .pair')).not.toBeNull();
      expect(element.querySelector('app-vacancy-preview')).toBeNull();
      expect(element.querySelector('li.is-current app-pill')?.textContent?.trim()).toBe(
        '74% contained',
      );
    });

    const primary = () =>
      element.querySelector<HTMLButtonElement>('app-duplicate-preview .actions .btn.primary')!;

    it('merges the pair at once, without a question, and offers Split on the row', async () => {
      await open('/review?list=duplicates', WITH_PAIR);

      primary().click();
      TestBed.tick();
      http.expectOne({ method: 'POST', url: '/api/vacancies/v5/merge' }).flush(detail());
      await settle();

      const decided = element.querySelector('li[data-id="v5"]');
      expect(decided?.textContent).toContain('Merged into one vacancy.');
      expect(decided?.querySelector('.outcome button')?.textContent?.trim()).toBe('Split');
    });

    it('takes a merge back with Split, leaving the row decided as split', async () => {
      await open('/review?list=duplicates', WITH_PAIR);
      primary().click();
      TestBed.tick();
      http.expectOne({ method: 'POST', url: '/api/vacancies/v5/merge' }).flush(detail());
      await settle();

      element.querySelector<HTMLButtonElement>('li[data-id="v5"] .outcome button')!.click();
      TestBed.tick();
      http
        .expectOne({ method: 'POST', url: '/api/vacancies/v5/split' })
        .flush(detail({ id: 'v5', status: 'fetched' }));
      await settle();

      const split = element.querySelector('li[data-id="v5"]');
      expect(split?.textContent).toContain('Split: two vacancies again, no link left.');
      expect(split?.querySelector('.outcome button')).toBeNull();
    });

    it('splits the merge just made with u and returns to its row', async () => {
      await open('/review?list=duplicates', WITH_PAIR);
      primary().click();
      TestBed.tick();
      http.expectOne({ method: 'POST', url: '/api/vacancies/v5/merge' }).flush(detail());
      await settle();

      expect(currentId()).toBe('v6');

      decide('u');
      http
        .expectOne({ method: 'POST', url: '/api/vacancies/v5/split' })
        .flush(detail({ id: 'v5', status: 'fetched' }));
      await settle();

      expect(element.querySelector('li[data-id="v5"]')?.textContent).toContain(
        'Split: two vacancies again, no link left.',
      );
      expect(currentId()).toBe('v5');
    });

    it('says why the server found the pair alike and links to its decisions', async () => {
      journal = [systemDecision({ vacancyId: 'v5', otherId: 'v1', verdict: 'doubtful' })];
      await open('/review?list=duplicates', WITH_PAIR);

      const why = element.querySelector('app-duplicate-pair .why-line');
      expect(why?.textContent).toContain('Text 95% contained');
      expect(why?.querySelector('a')?.getAttribute('href')).toBe(
        '/collect/duplicates?pair=v1%3Av5',
      );
    });

    it('says a link made before the log by its similarity, with no link to an empty journal', async () => {
      await open('/review?list=duplicates', WITH_PAIR);

      const why = element.querySelector('app-duplicate-pair .why-line');
      expect(why?.textContent?.trim()).toBe('Decided before the log: 74% similar.');
      expect(why?.querySelector('a')).toBeNull();
    });

    it('opens Compare with the earlier posting in the query', async () => {
      await open('/review?list=duplicates', WITH_PAIR);
      const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);

      [...element.querySelectorAll<HTMLButtonElement>('app-duplicate-preview .actions .btn')]
        .at(-1)!
        .click();

      expect(navigate).toHaveBeenCalledWith([], {
        queryParams: { compare: 'v1' },
        queryParamsHandling: 'merge',
      });
    });

    it('keeps the two apart with Not a duplicate', async () => {
      await open('/review?list=duplicates', WITH_PAIR);

      element.querySelectorAll<HTMLButtonElement>('app-duplicate-preview .actions .btn')[1].click();
      TestBed.tick();
      const unlink = await vi.waitFor(() =>
        http.expectOne({ method: 'DELETE', url: '/api/vacancies/v5/duplicate' }),
      );
      unlink.flush(detail({ id: 'v5' }));
      await settle();

      expect(element.querySelector('li[data-id="v5"]')?.textContent).toContain(
        'Kept as two vacancies.',
      );
    });

    it('ignores s and x: duplicates have buttons only', async () => {
      await open('/review?list=duplicates', WITH_PAIR);

      await press('s');
      await press('x');

      http.expectNone({ method: 'PATCH' });
      expect(element.querySelector('app-reason-picker')).toBeNull();
    });

    it('does not count the pairs in the progress of the bands', async () => {
      await open('/review', WITH_PAIR);

      expect(
        element.querySelector('app-review-progress')?.textContent?.replace(/\s+/g, ' ').trim(),
      ).toBe('1 left');
    });
  });

  describe('a failed read', () => {
    const problems = () =>
      [...element.querySelectorAll('app-load-problem .text')].map((line) => line.textContent);

    async function retry(): Promise<void> {
      down = [];
      element.querySelector<HTMLButtonElement>('app-load-problem button')!.click();
      await settle();
    }

    it('says why the company card is missing, and Retry reads the company', async () => {
      down = ['/api/companies/c1'];
      await open();
      expect(problems()).toEqual([en.problem.serverFailed]);
      expect(element.querySelector('app-company-card')).toBeNull();

      await retry();

      expect(problems()).toEqual([]);
      expect(element.querySelector('app-company-card')).not.toBeNull();
    });

    it('says why the text of the current vacancy is missing, and Retry reads it', async () => {
      down = ['/api/vacancies/v1'];
      await open();
      const pane = element.querySelector('app-vacancy-preview')!;
      expect(pane.querySelector('app-load-problem .text')?.textContent).toBe(
        en.problem.serverFailed,
      );
      expect(pane.textContent).not.toContain('Loading');

      await retry();

      expect(problems()).toEqual([]);
      expect(element.querySelector('app-vacancy-preview app-vacancy-text')).not.toBeNull();
    });

    it('keeps the lists and the pane without the sources, and Retry reads only them', async () => {
      down = ['/api/sources'];
      await open();
      expect(problems()).toEqual([en.problem.serverFailed]);
      expect(currentId()).toBe('v1');
      expect(element.querySelector('app-vacancy-preview h3')?.textContent).toBe(
        'Tech Lead Payments',
      );

      element.querySelector<HTMLButtonElement>('app-load-problem button')!.click();
      TestBed.tick();

      http.expectOne('/api/sources').flush([]);
      http.expectNone('/api/review');
      http.expectNone('/api/reject-reasons');
      await settle();
      expect(problems()).toEqual([]);
    });
  });

  describe('a repeated press', () => {
    const TWO_REJECTED = review([
      list('A', []),
      list(
        'rejected',
        [
          row({ id: 'v7', group: 'A', rejection: REJECTED_BEFORE }),
          row({ id: 'v8', group: 'A', rejection: REJECTED_BEFORE }),
        ],
        { name: 'Rejected' },
      ),
    ]);
    const PAIRS = review([
      list(
        'duplicates',
        [
          row({ id: 'v5', group: null, duplicate: { ...duplicateOf(), id: 'v1' } }),
          row({ id: 'v6', group: null, duplicate: { ...duplicateOf(), id: 'v1' } }),
        ],
        { name: 'Possible duplicates' },
      ),
    ]);
    const STATUS = (id: string) => ({ method: 'PATCH', url: `/api/vacancies/${id}/status` });

    function duplicateOf(): DuplicateOriginal {
      const original = row();
      return {
        id: original.id,
        role: original.role,
        company: original.company,
        city: original.city,
        places: original.places,
        remoteSpelling: null,
        noPlaceSpelling: null,
        status: 'new',
        postedAt: original.postedAt,
        sources: original.sources,
        similarity: 0.74,
      };
    }

    /** The two clicks of a double click on what is at the place of the control then; the second may find nothing. */
    function doubleClick(find: () => HTMLElement | null | undefined): () => void {
      let detail = 2;
      return () => {
        detail = detail === 1 ? 2 : 1;
        click(find(), detail);
      };
    }

    function click(control: HTMLElement | null | undefined, detail: number, clientX = 0): void {
      control?.dispatchEvent(
        new MouseEvent('click', { detail, clientX, bubbles: true, cancelable: true }),
      );
    }

    /** A key held down: the first keydown, then one that repeats. */
    function held(key: string): () => void {
      let repeat = true;
      return () => {
        repeat = !repeat;
        keydown(key, repeat);
      };
    }

    function keydown(key: string, repeat: boolean): void {
      document.body.dispatchEvent(
        new KeyboardEvent('keydown', { key, repeat, bubbles: true, cancelable: true }),
      );
    }

    function button(
      text: string,
      scope = 'app-vacancy-preview .actions',
    ): HTMLButtonElement | undefined {
      return [...element.querySelectorAll<HTMLButtonElement>(`${scope} button`)].find((b) =>
        b.textContent?.trim().startsWith(text),
      );
    }

    async function decided(key: string, id: string): Promise<void> {
      decide(key);
      (await patch(id)).flush(detail({ id }));
      await settle();
    }

    const pane = () => element.querySelector<HTMLButtonElement>('app-vacancy-preview .btn.primary');
    const rowUndo = (id: string) =>
      element.querySelector<HTMLButtonElement>(`li[data-id="${id}"] .outcome button`);
    const isDecided = (id: string) =>
      element.querySelector(`li[data-id="${id}"]`)?.classList.contains('is-decided');

    it('shortlists one vacancy for a double click on Shortlist, and again after a refusal', async () => {
      await open('/review', THREE_IN_A);

      const request = await expectOneRequestPerPress({
        http,
        request: STATUS('v1'),
        press: doubleClick(pane),
        settle,
      });
      request.flush(detail());
      await settle();

      expect([isDecided('v1'), isDecided('v2')]).toEqual([true, false]);
      expect(element.querySelectorAll('[role=alert]')).toHaveLength(0);
    });

    it('shortlists one vacancy for a held s', async () => {
      await open('/review', THREE_IN_A);

      (
        await expectOneRequestPerPress({ http, request: STATUS('v1'), press: held('s'), settle })
      ).flush(detail());
      await settle();

      expect([isDecided('v1'), isDecided('v2')]).toEqual([true, false]);
    });

    it('watches one vacancy for a double click on Watch', async () => {
      await open('/review', THREE_IN_A);
      const watch = { method: 'PUT', url: '/api/vacancies/v1/watch' };

      (
        await expectOneRequestPerPress({
          http,
          request: watch,
          press: doubleClick(() => button('Watch')),
          settle,
        })
      ).flush(detail({ watched: true }));
      await settle();
      expect([isDecided('v1'), isDecided('v2')]).toEqual([true, false]);
    });

    it('watches one vacancy for a held w', async () => {
      await open('/review', THREE_IN_A);
      const watch = { method: 'PUT', url: '/api/vacancies/v1/watch' };

      (await expectOneRequestPerPress({ http, request: watch, press: held('w'), settle })).flush(
        detail({ watched: true }),
      );
      await settle();

      expect(isDecided('v2')).toBe(false);
    });

    it('unwatches one vacancy for a double click on Unwatch', async () => {
      await open('/review?list=watch');
      const unwatch = { method: 'DELETE', url: '/api/vacancies/v4/watch' };

      (
        await expectOneRequestPerPress({
          http,
          request: unwatch,
          press: doubleClick(() => button('Unwatch')),
          settle,
        })
      ).flush(detail({ id: 'v4' }));
      await settle();

      expect(element.querySelector('app-empty-state h3')?.textContent).toBe('Watch list is clear');
    });

    it('rejects one vacancy for a double click on a reason, the second click landing on the next row', async () => {
      await open('/review', THREE_IN_A);
      await press('x');

      click(button('1', 'app-reason-picker'), 1);
      TestBed.tick();
      click(pane(), 2);
      flushProblem(await patch('v1'), 409, 'Changed meanwhile.');
      await settle();
      await press('x');
      button('1', 'app-reason-picker')!.click();
      (await patch('v1')).flush(detail({ status: 'rejected' }));
      await settle();

      expect([isDecided('v1'), isDecided('v2')]).toEqual([true, false]);
    });

    it('merges one pair for a double click on Merge, and keeps one apart for Not a duplicate', async () => {
      await open('/review?list=duplicates', PAIRS);
      const merge = { method: 'POST', url: '/api/vacancies/v5/merge' };

      (
        await expectOneRequestPerPress({
          http,
          request: merge,
          press: doubleClick(() => button('Merge', 'app-duplicate-preview .actions')),
          settle,
        })
      ).flush(detail({ id: 'v5' }));
      await settle();
      expect(element.querySelector('li[data-id="v6"]')?.classList).not.toContain('is-decided');
      const unlink = { method: 'DELETE', url: '/api/vacancies/v6/duplicate' };
      (
        await expectOneRequestPerPress({
          http,
          request: unlink,
          press: doubleClick(() => button('Not a duplicate', 'app-duplicate-preview .actions')),
          settle,
        })
      ).flush(detail({ id: 'v6' }));
      await settle();

      expect(element.querySelector('app-empty-state h3')?.textContent).toBe(
        'Possible duplicates is clear',
      );
    });

    it('takes one decision back for a double click on Undo in its row', async () => {
      await open('/review', THREE_IN_A);
      await decided('s', 'v1');

      (
        await expectOneRequestPerPress({
          http,
          request: STATUS('v1'),
          press: doubleClick(() => rowUndo('v1')),
          settle,
        })
      ).flush(detail());
      await settle();

      expect(isDecided('v1')).toBe(false);
      expect(currentId()).toBe('v1');
    });

    it('takes one decision back for a double click on Undo in the pane, the second click landing on Shortlist', async () => {
      await open('/review', THREE_IN_A);
      await decided('s', 'v1');
      (element.querySelector('li[data-id=v1] .head') as HTMLElement).click();
      await settle();

      const request = await expectOneRequestPerPress({
        http,
        request: STATUS('v1'),
        press: doubleClick(pane),
        settle,
      });
      expect(request.request.body).toEqual({ status: 'new' });
      request.flush(detail());
      await settle();

      expect(isDecided('v1')).toBe(false);
    });

    it('takes one decision back for a held u', async () => {
      await open('/review', THREE_IN_A);
      await decided('s', 'v1');
      await decided('s', 'v2');

      (
        await expectOneRequestPerPress({ http, request: STATUS('v2'), press: held('u'), settle })
      ).flush(detail({ id: 'v2' }));
      await settle();

      expect([isDecided('v1'), isDecided('v2')]).toEqual([true, false]);
    });

    it('sends one rejected vacancy back for a double click on Back to Review', async () => {
      await open('/review?list=rejected', TWO_REJECTED);

      (
        await expectOneRequestPerPress({
          http,
          request: STATUS('v7'),
          press: doubleClick(pane),
          settle,
        })
      ).flush(detail({ id: 'v7' }));
      await settle();

      expect([isDecided('v7'), isDecided('v8')]).toEqual([true, false]);
    });

    it('keeps moving with a held j', async () => {
      await open('/review', THREE_IN_A);

      keydown('j', false);
      keydown('j', true);
      await settle();

      expect(currentId()).toBe('v9');
    });

    it('decides the next vacancy while the decision of the last one is in flight', async () => {
      await open('/review', THREE_IN_A);

      decide('s');
      decide('s');

      http.expectOne(STATUS('v1')).flush(detail());
      http.expectOne(STATUS('v2')).flush(detail({ id: 'v2' }));
      await settle();
      expect([isDecided('v1'), isDecided('v2')]).toEqual([true, true]);
    });

    describe('a click right after a write, on what the redraw put under the pointer', () => {
      const url = () => TestBed.inject(Router).url;
      const placeLink = () => element.querySelector<HTMLElement>('app-fact-grid app-place a');

      it('opens no reasons of the next vacancy after a reason', async () => {
        await open('/review', THREE_IN_A);
        await press('x');

        click(button('1', 'app-reason-picker'), 1);
        TestBed.tick();
        click(button('Reject'), 1);
        (await patch('v1')).flush(detail({ status: 'rejected' }));
        await settle();

        expect(element.querySelector('app-reason-picker')).toBeNull();
        expect(currentId()).toBe('v2');
      });

      it('stays on Review for Open after Undo in a row', async () => {
        await open('/review', THREE_IN_A);
        await decided('s', 'v1');

        click(rowUndo('v1'), 1);
        TestBed.tick();
        click(button('Open'), 1);
        (await patch('v1')).flush(detail());
        await settle();

        expect(url()).toBe('/review');
        expect(isDecided('v1')).toBe(false);
      });

      it('stays on Review for the place link after Watch', async () => {
        await open('/review', THREE_IN_A);

        click(button('Watch'), 1);
        TestBed.tick();
        click(placeLink(), 1);
        http.expectOne({ method: 'PUT', url: '/api/vacancies/v1/watch' }).flush(detail());
        await settle();

        expect(url()).toBe('/review');
      });

      it('takes a click elsewhere right after a write', async () => {
        await open('/review', THREE_IN_A);

        click(button('Shortlist'), 1);
        TestBed.tick();
        click(button('Reject'), 1, 200);
        (await patch('v1')).flush(detail());
        await settle();

        expect(element.querySelector('app-reason-picker')).not.toBeNull();
        expect(currentId()).toBe('v2');
      });

      it('takes a click once the press has ended', async () => {
        await open('/review', THREE_IN_A);
        await decided('s', 'v1');

        click(button('Reject'), 1);
        await settle();

        expect(element.querySelector('app-reason-picker')).not.toBeNull();
      });
    });

    describe('Undo of a decision in flight', () => {
      it('sends nothing until the decision is answered, then takes it back', async () => {
        await open('/review', THREE_IN_A);
        decide('s');
        const decision = await patch('v1');
        await settle();

        expect(rowUndo('v1')?.getAttribute('aria-busy')).toBe('true');
        rowUndo('v1')!.click();
        decide('u');
        expect(http.match(STATUS('v1'))).toEqual([]);
        decision.flush(detail({ status: 'shortlisted' }));
        await settle();
        expect(rowUndo('v1')?.hasAttribute('aria-busy')).toBe(false);
        decide('u');
        (await patch('v1')).flush(detail());
        await settle();

        expect(isDecided('v1')).toBe(false);
      });

      it('sends no undo after the decision failed', async () => {
        await open('/review', THREE_IN_A);
        decide('s');
        const decision = await patch('v1');
        decide('u');

        flushProblem(decision, 409, 'Changed meanwhile.');
        await settle();

        expect(isDecided('v1')).toBe(false);
        expect(element.querySelector('[role=alert]')?.textContent).toContain('Changed meanwhile.');
      });

      it('marks the Undo of a cleared list busy until the decision is answered', async () => {
        await open('/review?list=B');
        decide('s');
        const decision = await patch('v3');
        await settle();
        const undo = () =>
          element.querySelector<HTMLButtonElement>('app-empty-state button.secondary')!;

        expect(undo().getAttribute('aria-disabled')).toBe('true');
        undo().click();
        decision.flush(detail({ id: 'v3' }));
        await settle();
        expect(undo().hasAttribute('aria-disabled')).toBe(false);
        undo().click();
        (await patch('v3')).flush(detail({ id: 'v3' }));
        await settle();

        expect(currentId()).toBe('v3');
      });
    });
  });
});
