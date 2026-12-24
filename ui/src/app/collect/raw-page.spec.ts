import { TREE, vacancyPlace } from '../api/place-testing';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { VacancyPage, VacancySummary } from '../api/vacancy';
import { pageOf, pageWithin, RawPage, SEARCH_DEBOUNCE_MS } from './raw-page';
import { source } from './test-data';
import { PIPELINE } from '../pipeline/test-data';

function vacancy(overrides: Partial<VacancySummary> = {}): VacancySummary {
  return {
    id: 'v1',
    company: 'Alpenblick Software AG',
    role: 'Senior Java Engineer',
    city: 'Bern',
    places: [vacancyPlace('bern', 'Bern', 'Bern')],
    remoteSpelling: null,
    noPlaceSpelling: null,
    status: 'title_rejected',
    sources: [
      {
        source: 'jobsch',
        externalId: 'a1',
        url: 'https://www.jobs.ch/en/vacancies/detail/a1/',
        postedAt: '2026-11-13',
        lastSeenAt: '2026-11-14T08:00:00Z',
      },
    ],
    attrs: {
      salaryFrom: null,
      salaryTo: null,
      currency: null,
      language: null,
      workplace: null,
      employmentType: null,
    },
    companyId: 'c1',
    postedAt: '2026-11-13',
    group: null,
    score: null,
    breakdown: null,
    rules: [],
    rulesFound: {},
    titleMatch: 'praktik*',
    watched: false,
    closedAt: null,
    plus: [],
    minus: [],
    marks: [],
    shortlistedAt: null,
    ...overrides,
  };
}

function page(items: VacancySummary[], total = items.length): VacancyPage {
  return { items, page: 0, size: 50, total };
}

describe('RawPage', () => {
  let fixture: ComponentFixture<RawPage>;
  let http: HttpTestingController;
  let element: HTMLElement;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClientTesting(), provideRouter([])] });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(RawPage);
    element = fixture.nativeElement;
  });

  afterEach(() => {
    http.match('/api/pipeline');
    http.verify();
  });

  /** The strip's store reads the pipeline too; `whenStable` waits for that request. */
  function answerPipeline(): void {
    http
      .match('/api/pipeline')
      .forEach((request) => request.flush(null, { status: 503, statusText: 'Down' }));
  }

  async function start(run?: string): Promise<void> {
    if (run) fixture.componentRef.setInput('run', run);
    TestBed.tick();
    http
      .expectOne('/api/sources')
      .flush([source('jobsch', { badge: { name: 'jobs.ch', letter: 'J', color: '#000' } })]);
    http.expectOne('/api/places').flush({ places: TREE });
  }

  async function answer(result: VacancyPage, url = '/api/vacancies?page=0'): Promise<void> {
    await vi.waitFor(() => {
      TestBed.tick();
      http.expectOne(url).flush(result);
    });
    answerPipeline();
    await fixture.whenStable();
  }

  /** Answers a page past the end; the page asks for another at once, so this does not wait for it to settle. */
  async function answerPastTheEnd(result: VacancyPage, url: string): Promise<void> {
    await vi.waitFor(() => {
      TestBed.tick();
      http.expectOne(url).flush(result);
    });
  }

  function cells(): (string | undefined)[] {
    return [...element.querySelectorAll('tbody td')].map((cell) =>
      cell.textContent?.replace(/\s+/g, ' ').trim(),
    );
  }

  it('shows a card with its site, the day it was posted, its status and the matched word after it', async () => {
    await start();
    await answer(page([vacancy()]));

    expect(cells().slice(0, 4)).toEqual([
      'ASSenior Java EngineerAlpenblick Software AG, Bern · 13 Nov',
      'Bern',
      'jobs.ch',
      '13 Nov',
    ]);
    expect(element.querySelector('tbody .status app-pill')?.textContent?.trim()).toBe('Filtered');
    const chip = element.querySelector('tbody .status app-chip .chip');
    expect(chip?.classList).toContain('minus');
    expect(chip?.textContent).toContain('praktik*');
    expect(chip?.getAttribute('aria-description')).toBe('Fail word of the title rules: praktik*');
    expect(element.querySelector('tbody app-site-badge .badge')?.getAttribute('data-letter')).toBe(
      'J',
    );
    expect(element.querySelector('tbody a')?.getAttribute('href')).toBe(
      'https://www.jobs.ch/en/vacancies/detail/a1/',
    );
  });

  it('says a title without a fail word was dropped for having no pass word', async () => {
    await start();
    await answer(page([vacancy({ titleMatch: null })]));

    expect(element.querySelector('tbody .status .why')?.textContent).toBe('no pass word');
  });

  it('names a hidden employer and a blocked company', async () => {
    await start();
    await answer(
      page([
        vacancy({
          company: null,
          status: 'filtered',
          rules: ['company_blocked'],
          titleMatch: null,
        }),
      ]),
    );

    expect(element.querySelector('app-who .where')?.textContent).toBe(
      'Hidden employer, Bern · 13 Nov',
    );
    expect(cells()[4]).toBe('Blocked company');
  });

  it('names a merged posting and says what it means', async () => {
    await start();
    await answer(page([vacancy({ status: 'merged', titleMatch: null })]));

    const pill = element.querySelector('tbody .pill');
    expect(pill?.textContent?.trim()).toBe('Merged');
    expect(pill?.getAttribute('aria-description')).toBe(
      'Merged with an earlier posting: part of that vacancy, not evaluated on its own',
    );
  });

  it('prints no zero on the segments', async () => {
    await start();
    await vi.waitFor(() => {
      TestBed.tick();
      http.expectOne('/api/vacancies?page=0').flush(page([vacancy()], 251));
    });
    http.match('/api/pipeline').forEach((request) =>
      request.flush({
        ...PIPELINE,
        collect: { ...PIPELINE.collect, titleRejected: 0, companyBlocked: 0, merged: 0 },
      }),
    );
    await fixture.whenStable();

    const segments = [...element.querySelectorAll('app-toolbar .seg button')].map((button) =>
      button.textContent?.replace(/\s+/g, ' ').trim(),
    );
    expect(segments).toEqual([
      'All 251',
      'Not loaded yet 14',
      'Filtered',
      'Blocked company',
      'Merged',
    ]);
  });

  it('narrows the list by a segment', async () => {
    await start();
    await answer(page([vacancy()], 251));
    expect(element.querySelector('app-toolbar button')?.textContent).toContain('251');

    (element.querySelectorAll('app-toolbar .seg button')[3] as HTMLButtonElement).click();

    await answer(page([]), '/api/vacancies?page=0&status=filtered&criterion=company_blocked');
    expect(cells()).toEqual(['No vacancies. Every card the sources return comes here.']);
  });

  it('lists the postings merged with an earlier one', async () => {
    await start();
    await answer(page([vacancy()]));

    (element.querySelectorAll('app-toolbar .seg button')[4] as HTMLButtonElement).click();

    await answer(page([vacancy({ status: 'merged' })]), '/api/vacancies?page=0&status=merged');
    expect(element.querySelectorAll('app-toolbar .seg button')[4].textContent).toContain('Merged');
  });

  it('searches after the user stops typing', async () => {
    await start();
    await answer(page([vacancy()]));
    const search = element.querySelector('input[type=search]') as HTMLInputElement;

    search.value = 'java';
    search.dispatchEvent(new Event('input'));
    await new Promise((resolve) => setTimeout(resolve, SEARCH_DEBOUNCE_MS + 50));

    await answer(page([]), '/api/vacancies?page=0&q=java');
  });

  it('shows what one run found and lets the user leave it', async () => {
    await start('l7');

    await answer(page([vacancy()]), '/api/vacancies?page=0&launchId=l7');
    expect(element.querySelector('.run-filter')?.textContent).toContain('One run only');
    expect(element.querySelector('app-toolbar .seg button')?.textContent?.trim()).toBe('All');
  });

  it('reads the segment, the source, the search and the page from the address', async () => {
    fixture.componentRef.setInput('view', 'title');
    fixture.componentRef.setInput('source', 'jobsch');
    fixture.componentRef.setInput('q', 'java');
    fixture.componentRef.setInput('page', '3');
    await start();

    await answer(
      page([vacancy()], 251),
      '/api/vacancies?page=2&status=title_rejected&source=jobsch&q=java',
    );
    expect(element.querySelector('app-toolbar [aria-pressed=true]')?.textContent).toContain(
      'Filtered',
    );
    expect((element.querySelector('select[aria-label=Source]') as HTMLSelectElement).value).toBe(
      'jobsch',
    );
  });

  it('keeps the segment and the page in the address', async () => {
    await start();
    await answer(page([vacancy()], 120));

    (element.querySelectorAll('app-toolbar .seg button')[2] as HTMLButtonElement).click();
    await answer(page([vacancy()], 120), '/api/vacancies?page=0&status=title_rejected');
    (element.querySelector('app-pager button:last-of-type') as HTMLButtonElement).click();
    await answer(page([vacancy()], 120), '/api/vacancies?page=1&status=title_rejected');

    await vi.waitFor(() => expect(TestBed.inject(Router).url).toBe('/?view=title&page=2'));
  });

  it.each([
    [undefined, 0],
    ['1', 0],
    ['2', 1],
    ['0', 0],
    ['x', 0],
    ['2.5', 0],
  ])('reads the page %s of the address as index %i', (text, index) => {
    expect(pageOf(text)).toBe(index);
  });

  it.each([
    [98, 50, 81, 1],
    [1, 50, 81, 1],
    [0, 50, 81, 0],
    [4, 50, 0, 0],
    [1, 50, 100, 1],
    [2, 50, 100, 1],
  ])('turns page %i of size %i with %i rows into index %i', (index, size, total, within) => {
    expect(pageWithin(index, size, total)).toBe(within);
  });

  it('turns a page past the end of the address into the last page with rows', async () => {
    fixture.componentRef.setInput('page', '99');
    await start();
    await answerPastTheEnd(page([], 81), '/api/vacancies?page=98');

    await answer(page([vacancy()], 81), '/api/vacancies?page=1');
    expect(element.querySelector('app-pager nav')?.textContent).toContain('51–81 of 81');
    await vi.waitFor(() => expect(TestBed.inject(Router).url).toBe('/?page=2'));
  });

  it('turns a page past the end of an empty list into the first', async () => {
    fixture.componentRef.setInput('page', '5');
    await start();
    await answerPastTheEnd(page([], 0), '/api/vacancies?page=4');

    await answer(page([], 0));
    expect(element.querySelector('app-data-table')?.textContent).toContain('No vacancies.');
  });

  it('opens the next page', async () => {
    await start();
    await answer(page([vacancy()], 120));

    (element.querySelector('app-pager button:last-of-type') as HTMLButtonElement).click();

    await answer(page([vacancy({ id: 'v2' })], 120), '/api/vacancies?page=1');
    expect(element.querySelector('app-pager nav')?.textContent).toContain('51–100 of 120');
  });

  it('draws the cards without the sources, and Retry reads only them', async () => {
    TestBed.tick();
    http.expectOne('/api/sources').flush(null, { status: 503, statusText: 'Down' });
    http.expectOne('/api/places').flush({ places: TREE });
    await answer(page([vacancy()]));
    expect(cells()).toContain('jobsch');
    expect(element.querySelector('app-load-problem .text')).not.toBeNull();

    element.querySelector<HTMLButtonElement>('app-load-problem button')!.click();
    TestBed.tick();
    http
      .expectOne('/api/sources')
      .flush([source('jobsch', { badge: { name: 'jobs.ch', letter: 'J', color: '#000' } })]);
    http.expectNone('/api/vacancies?page=0');
    answerPipeline();
    await fixture.whenStable();

    expect(element.querySelector('app-load-problem')).toBeNull();
    expect(cells()).toContain('jobs.ch');
  });

  describe('the source filter', () => {
    async function openWith(chosen?: string): Promise<void> {
      if (chosen) fixture.componentRef.setInput('source', chosen);
      TestBed.tick();
      http
        .expectOne('/api/sources')
        .flush([source('jobsch'), source('tecnoempleo', { enabled: false, countries: ['ES'] })]);
      http.expectOne('/api/places').flush({ places: TREE });
    }

    const options = () =>
      [...element.querySelectorAll('select option')].map((o) => o.textContent?.trim());

    it('leaves out a source that is off and of no chosen country, its cards keep the name', async () => {
      await openWith();
      await answer(
        page([vacancy({ sources: [{ ...vacancy().sources[0], source: 'tecnoempleo' }] })]),
      );

      expect(options()).toEqual(['All sources', 'jobsch']);
      expect(cells()).toContain('tecnoempleo');
    });

    it('keeps the source of the address', async () => {
      await openWith('tecnoempleo');
      await answer(page([vacancy()]), '/api/vacancies?page=0&source=tecnoempleo');

      expect(options()).toEqual(['All sources', 'jobsch', 'tecnoempleo']);
    });
  });
});
