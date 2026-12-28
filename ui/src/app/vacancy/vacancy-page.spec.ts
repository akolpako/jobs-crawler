import {
  HttpTestingController,
  provideHttpClientTesting,
  TestRequest,
} from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Title } from '@angular/platform-browser';
import { provideRouter, Router } from '@angular/router';
import { vacancyPlace } from '../api/place-testing';
import { VacancyDetail } from '../api/vacancy';
import { company, detail } from '../review/test-data';
import { VacancyPage } from './vacancy-page';
import { flushProblem } from '../api/problem-testing';
import { en } from '../i18n/en';
import { DuplicateDecision, Related } from '../api/duplicate';
import { duplicateVacancy, relatedMember, systemDecision } from '../duplicates/test-data';
import { expectOneRequestPerPress } from '../api/write-testing';
import { FOLLOW_UP_MS } from '../shared/follow-up-clicks';
import { PipelineStore } from '../pipeline/pipeline-store';
import { Confirmation } from '../shared/confirm/confirmation';

describe('VacancyPage', () => {
  let fixture: ComponentFixture<VacancyPage>;
  let http: HttpTestingController;
  let element: HTMLElement;
  /** The company of the vacancy is on the watch list. */
  let companyWatched = false;
  /** The group and the journal the server answers for the vacancy shown. */
  let group: Related['members'] = [];
  let journal: DuplicateDecision[] = [];
  /** The addresses the server fails to read. */
  let down: string[] = [];
  let companyUnbriefed = false;
  /** What `performance.now()` gives the page: a step of the test is one press, `settle` lets the press end. */
  let now = 0;

  beforeEach(async () => {
    vi.spyOn(performance, 'now').mockImplementation(() => now);
    TestBed.configureTestingModule({ providers: [provideHttpClientTesting(), provideRouter([])] });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(VacancyPage);
    fixture.componentRef.setInput('id', 'v1');
    element = fixture.nativeElement;
    TestBed.tick();
    respond(
      '/api/vacancies/v1',
      detail({
        rating: {
          group: 'yellow',
          plus: [1],
          minus: [2],
          summary: 'Leads six engineers.',
          raw: 1,
          score: 50,
          plusFound: [],
          minusFound: [],
          minusQuotes: [{ n: 2, quote: 'Java 21' }],
        },
        decisions: [{ at: '2026-11-16T08:00:00Z', text: 'Ask about on-call.' }],
      }),
    );
    respond('/api/criteria/versions', [
      {
        version: 3,
        createdAt: '2026-11-15T10:00:00Z',
        hardRules: [],
        plus: [{ n: 1, text: 'Lead scope', weight: 2, label: null }],
        minus: [{ n: 2, text: 'Consulting', weight: -1, label: null }],
        notes: '',
        lowest: -1,
        highest: 2,
        bands: [],
      },
    ]);
    respond('/api/reject-reasons', [
      { key: 'minus_2', label: 'Consulting' },
      { key: 'other', label: 'Other' },
    ]);
    respond('/api/sources', []);
    await settle();
  });

  function respond(url: string, body: object): void {
    const request = http.expectOne(url);
    if (down.includes(url)) flushProblem(request, 503, 'Down');
    else request.flush(body);
  }

  /** Answers the company and the strip until nothing more is asked. */
  async function settle(): Promise<void> {
    now += FOLLOW_UP_MS;
    for (let round = 0; round < 10; round++) {
      TestBed.tick();
      await new Promise((resolve) => setTimeout(resolve));
      const companies = http.match('/api/companies/c1');
      companies.forEach((r) => {
        if (down.includes(r.request.url)) flushProblem(r, 503, 'Down');
        else
          r.flush(
            company({
              redFlags: [{ fact: 'Cut 60 jobs.', source: 'https://n.example', date: '2026-03' }],
              watch: companyWatched,
              ...(companyUnbriefed ? { shortBrief: null } : {}),
            }),
          );
      });
      const strip = http.match('/api/pipeline');
      strip.forEach((r) => r.flush(null, { status: 503, statusText: 'Down' }));
      const related = http.match((request) => request.url.endsWith('/related'));
      related.forEach((r) =>
        r.flush({ id: r.request.url.split('/')[3], members: group } satisfies Related),
      );
      const decisions = http.match((request) => request.url === '/api/duplicates/decisions');
      decisions.forEach((r) => r.flush(journal));
      const answered = companies.length + strip.length + related.length + decisions.length;
      if (answered === 0 && round > 0) break;
    }
    fixture.detectChanges();
  }

  afterEach(() => {
    http.match('/api/pipeline');
    http.verify();
    group = [];
    journal = [];
    vi.restoreAllMocks();
  });

  it('shows the vacancy with its score in rule texts, the company, notes, history and text', () => {
    expect(element.querySelector('h1')?.textContent).toBe('Tech Lead Payments');
    expect(element.querySelector('.pane-head a')?.getAttribute('href')).toBe('/companies?id=c1');
    expect(element.querySelector('app-pill')?.textContent).toContain('New');
    expect(element.querySelector('h2')?.textContent).toContain('Yellow band');
    expect(element.querySelector('.breakdown')?.textContent?.replace(/\s+/g, ' ').trim()).toBe(
      '50 +2 Lead scope; −1 Consulting = 1, 50/100',
    );
    expect(element.querySelector('app-chip')?.textContent).toBe('Plus: Lead scope');
    expect(element.querySelector('app-red-flag')?.textContent).toContain('Cut 60 jobs.');
    expect(element.querySelector('app-company-card')?.textContent).toContain('Card acquirer');
    expect(element.querySelector('[pane] app-timeline')?.textContent).toContain(
      'Ask about on-call.',
    );
    expect(element.querySelectorAll('app-timeline')[1].textContent).toContain('Found');
    expect(element.querySelector('app-vacancy-text li')?.textContent?.trim()).toBe(
      'Java 21 (minus: Consulting)',
    );
  });

  describe('the name the site gave', () => {
    const posted = () => element.querySelector('.pane-head .posted');

    async function showPosted(postedCompany: string | null): Promise<void> {
      fixture.componentRef.setInput('id', 'v2');
      TestBed.tick();
      http.expectOne('/api/vacancies/v2').flush(detail({ id: 'v2', postedCompany }));
      await settle();
    }

    it('says nothing when the site gave the name of the company record', () => {
      expect(element.querySelector('.pane-head a')?.textContent).toBe('Halden Pay AG');
      expect(posted()).toBeNull();
    });

    it('is told under the company when it differs from the record', async () => {
      await showPosted('Halden Pay Holding');

      expect(posted()?.textContent).toBe('On the site: Halden Pay Holding');
      expect(posted()?.previousElementSibling?.querySelector('a')?.textContent).toBe(
        'Halden Pay AG',
      );
    });
  });

  it('marks the quote of a minus in the text, and its chip shows it there', () => {
    const mark = element.querySelector<HTMLElement>('app-vacancy-text li mark.minus');
    expect(mark?.textContent).toContain('Java 21');
    expect(mark?.dataset['label']).toBe('Consulting');

    const chip = element.querySelector<HTMLButtonElement>('app-chip button.minus');
    expect(chip?.getAttribute('aria-description')).toBe('Consulting · Show in the text');
    chip?.click();

    expect(document.activeElement).toBe(mark);
  });

  it('rejects with a reason and shows the new status', async () => {
    const reject = [...element.querySelectorAll<HTMLButtonElement>('.actions button')].find(
      (candidate) => label(candidate) === 'Reject',
    );
    reject?.click();
    await fixture.whenStable();
    element.querySelector<HTMLButtonElement>('app-reason-picker button')?.click();

    const patch = await vi.waitFor(() =>
      http.expectOne({ method: 'PATCH', url: '/api/vacancies/v1/status' }),
    );
    expect(patch.request.body).toEqual({ status: 'rejected', reason: 'minus_2' });
    patch.flush(detail({ status: 'rejected', rejectReason: 'minus_2', rejectLabel: 'Consulting' }));
    await settle();

    expect(element.querySelector('app-pill')?.textContent).toContain('Rejected');
    expect(element.textContent).toContain('Rejected by you: Consulting.');
    expect(element.querySelector('.actions')?.textContent).toContain('Back to Review');
    expect(element.querySelector('.actions')?.textContent).not.toContain('Shortlist');
  });

  it('takes a rejection back to Review', async () => {
    await rejectForTheFirstReason();

    button('Back to Review')?.click();
    const patch = await vi.waitFor(() =>
      http.expectOne({ method: 'PATCH', url: '/api/vacancies/v1/status' }),
    );
    expect(patch.request.body).toEqual({ status: 'new' });
    patch.flush(detail());
    await settle();

    expect(element.querySelector('.notice-ok')?.textContent).toContain('Back in Review');
    expect(button('Shortlist')).toBeDefined();
  });

  it('shows a vacancy filtered by the card without its text and returns it for the text', async () => {
    const byCard = detail({
      id: 'v2',
      status: 'filtered',
      text: null,
      filter: {
        verdict: 'reject',
        rules: [{ criterion: 'level', quote: 'Junior', found: null }],
        unconfirmed: [],
        step: 'card',
      },
    });
    fixture.componentRef.setInput('id', 'v2');
    TestBed.tick();
    respond('/api/vacancies/v2', byCard);
    await settle();

    expect(element.textContent).toContain('Filtered by the card.');
    expect(element.querySelector('app-quote')?.textContent).toContain('Junior');
    expect(element.querySelector('app-quote')?.textContent).not.toContain('step');
    expect(element.querySelector('app-vacancy-text')?.textContent?.trim()).toBe(
      'The text was not loaded.',
    );

    button('Return to the queue')?.click();
    const patch = await vi.waitFor(() =>
      http.expectOne({ method: 'PATCH', url: '/api/vacancies/v2/status' }),
    );
    expect(patch.request.body).toEqual({ status: 'fetched' });
    patch.flush({ ...byCard, status: 'discovered', filter: null });
    await settle();

    expect(element.querySelector('.notice-ok')?.textContent).toContain(
      'the next collection loads the text',
    );
  });

  /** The words of a button without its key. */
  function label(button: HTMLButtonElement): string | undefined {
    return button.childNodes[0]?.textContent?.trim();
  }

  function button(text: string): HTMLButtonElement | undefined {
    return [...element.querySelectorAll<HTMLButtonElement>('.actions button')].find(
      (b) => label(b) === text,
    );
  }

  async function rejectForTheFirstReason(): Promise<void> {
    button('Reject')?.click();
    await fixture.whenStable();
    element.querySelector<HTMLButtonElement>('app-reason-picker button')?.click();
    (
      await vi.waitFor(() => http.expectOne({ method: 'PATCH', url: '/api/vacancies/v1/status' }))
    ).flush(detail({ status: 'rejected', rejectReason: 'minus_2', rejectLabel: 'Consulting' }));
    await settle();
  }

  describe('watch', () => {
    function watchRequest(method: 'PUT' | 'DELETE') {
      return vi.waitFor(() => http.expectOne({ method, url: '/api/vacancies/v1/watch' }));
    }

    it('watches a rated new vacancy, then offers Unwatch', async () => {
      button('Watch')?.click();
      (await watchRequest('PUT')).flush(detail({ watched: true }));
      await settle();

      expect(element.querySelector('.notice-ok')?.textContent).toContain('Watch list');
      expect(button('Watch')).toBeUndefined();
      expect(button('Unwatch')).toBeDefined();
    });

    it('unwatches a vacancy the user watches', async () => {
      button('Watch')?.click();
      (await watchRequest('PUT')).flush(detail({ watched: true }));
      await settle();

      button('Unwatch')?.click();
      (await watchRequest('DELETE')).flush(detail());
      await settle();

      expect(element.querySelector('.notice-ok')?.textContent).toContain('back in its band');
      expect(button('Watch')).toBeDefined();
    });

    it('offers no watch once the vacancy is decided', async () => {
      await rejectForTheFirstReason();

      expect(button('Watch')).toBeUndefined();
      expect(button('Unwatch')).toBeUndefined();
    });

    it('shows no company badge for a company that is not watched', () => {
      expect(element.querySelector('.pane-head app-pill.watch-badge')).toBeNull();
    });

    describe('of a watched company', () => {
      beforeAll(() => {
        companyWatched = true;
      });

      afterAll(() => {
        companyWatched = false;
      });

      it('offers Watch and shows no badge while the vacancy is off the watch list', () => {
        expect(element.querySelector('.pane-head app-pill.watch-badge')).toBeNull();
        expect(button('Watch')).toBeDefined();
      });

      it('shows the badge and Unwatch once the vacancy is on the watch list', async () => {
        button('Watch')?.click();
        (await watchRequest('PUT')).flush(detail({ watched: true }));
        await settle();

        expect(element.querySelector('.pane-head app-pill.watch-badge')?.textContent).toContain(
          'Company watched',
        );
        expect(button('Unwatch')).toBeDefined();
      });
    });
  });

  it('says why a change was refused', async () => {
    element.querySelector<HTMLButtonElement>('.actions .btn.primary')?.click();
    flushProblem(
      await vi.waitFor(() => http.expectOne({ method: 'PATCH', url: '/api/vacancies/v1/status' })),
      409,
      'Not allowed now',
    );
    await settle();

    expect(element.querySelector('.notice-error')?.textContent).toBe('Not allowed now');
  });

  it('adds a note', async () => {
    const textarea = element.querySelector('textarea') as HTMLTextAreaElement;
    textarea.value = 'Call the recruiter';
    textarea.dispatchEvent(new Event('input'));
    await fixture.whenStable();
    element.querySelector<HTMLButtonElement>('form button')?.click();

    const post = await vi.waitFor(() =>
      http.expectOne({ method: 'POST', url: '/api/vacancies/v1/decisions' }),
    );
    expect(post.request.body).toEqual({ text: 'Call the recruiter' });
    post.flush(detail({ decisions: [{ at: '2026-11-18T10:00:00Z', text: 'Call the recruiter' }] }));
    await settle();

    expect(element.querySelector('app-timeline')?.textContent).toContain('Call the recruiter');
    expect(textarea.value).toBe('');
  });

  describe('linked to an earlier vacancy', () => {
    async function linked(kind: 'doubtful' | 'parallel' | 'reposted'): Promise<void> {
      fixture.componentRef.setInput('id', 'v2');
      TestBed.tick();
      http
        .expectOne('/api/vacancies/v2')
        .flush(detail({ id: 'v2', duplicateOf: { vacancyId: 'v1', similarity: 0.74, kind } }));
      await settle();
    }

    const block = () => element.querySelector('section.duplicate');

    it('says how it relates to the earlier one and links to it', async () => {
      await linked('doubtful');

      expect(block()?.textContent).toContain(
        'Maybe the same vacancy on another site, texts 74% alike',
      );
      expect(block()?.querySelector('a')?.getAttribute('href')).toBe('/vacancy/v1');
    });

    it('calls a parallel posting a second hire', async () => {
      await linked('parallel');

      expect(block()?.textContent).toContain('probably a second hire');
    });

    it('keeps the two apart with Not a duplicate', async () => {
      await linked('doubtful');

      block()!.querySelectorAll<HTMLButtonElement>('button')[1].click();
      http
        .expectOne({ method: 'DELETE', url: '/api/vacancies/v2/duplicate' })
        .flush(detail({ id: 'v2' }));
      await settle();

      expect(block()).toBeNull();
      expect(element.textContent).toContain('Kept as two vacancies.');
    });

    it('merges into it at once, without a question', async () => {
      await linked('doubtful');

      block()!.querySelector<HTMLButtonElement>('button')!.click();
      http
        .expectOne({ method: 'POST', url: '/api/vacancies/v2/merge' })
        .flush(detail({ id: 'v1' }));
      await vi
        .waitFor(() => http.expectOne('/api/vacancies/v2'))
        .then((r) => r.flush(detail({ id: 'v2', status: 'merged', mergedInto: 'v1' })));
      await settle();
      http.match('/api/vacancies/v1').forEach((r) => r.flush(detail({ id: 'v1' })));
      await settle();

      expect(element.textContent).toContain('Merged. Split takes it back.');
      expect(element.querySelector('.merged-note')?.textContent).toContain('Merged into');
    });

    it('shows why a merge was refused', async () => {
      await linked('doubtful');

      block()!.querySelector<HTMLButtonElement>('button')!.click();
      flushProblem(
        http.expectOne({ method: 'POST', url: '/api/vacancies/v2/merge' }),
        409,
        'Vacancy v2 is SHORTLISTED: the user works on it, so it is not merged away; reject it instead',
      );
      await settle();

      expect(element.querySelector('.notice-error')?.textContent).toContain('reject it instead');
    });

    it('opens Compare with the earlier one in the query', async () => {
      await linked('doubtful');
      const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);

      [...block()!.querySelectorAll<HTMLButtonElement>('button')].at(-1)!.click();

      expect(navigate).toHaveBeenCalledWith([], {
        queryParams: { compare: 'v1' },
        queryParamsHandling: 'merge',
      });
    });
  });

  describe('merged', () => {
    async function merged(): Promise<void> {
      journal = [systemDecision({ vacancyId: 'v2', otherId: 'v1', verdict: 'merged' })];
      fixture.componentRef.setInput('id', 'v2');
      TestBed.tick();
      http
        .expectOne('/api/vacancies/v2')
        .flush(detail({ id: 'v2', status: 'merged', mergedInto: 'v1' }));
      await settle();
      http
        .expectOne('/api/vacancies/v1')
        .flush(detail({ id: 'v1', role: 'Tech Lead Payments (80%)', postedAt: '2026-11-13' }));
      await settle();
    }

    const note = () => element.querySelector<HTMLElement>('.merged-note');

    it('says what it is merged into, who merged it and why', async () => {
      await merged();

      expect(note()?.textContent).toContain(
        'Merged into Tech Lead Payments (80%) · jobsch, 13 Nov',
      );
      expect(note()?.querySelector('a')?.getAttribute('href')).toBe('/vacancy/v1');
      expect(note()?.querySelector('.sub')?.textContent).toBe(
        'By the system, 13 Nov: Text 95% contained, from 90% it merges. Same title, same place, other site.',
      );
    });

    it('takes it out of the group with Split', async () => {
      await merged();

      note()!.querySelector('button')!.click();
      http
        .expectOne({ method: 'POST', url: '/api/vacancies/v2/split' })
        .flush(detail({ id: 'v2', status: 'fetched' }));
      await settle();

      expect(note()).toBeNull();
      expect(element.textContent).toContain('Split: no link is left');
    });
  });

  describe('group', () => {
    async function inGroup(): Promise<void> {
      group = [
        relatedMember(duplicateVacancy({ id: 'v2' })),
        relatedMember(duplicateVacancy({ id: 'v3', role: 'Tech Lead, Payments' }), {
          mergedInto: 'v2',
        }),
      ];
      journal = [systemDecision({ vacancyId: 'v3', otherId: 'v2', verdict: 'merged' })];
      fixture.componentRef.setInput('id', 'v2');
      TestBed.tick();
      http.expectOne('/api/vacancies/v2').flush(detail({ id: 'v2' }));
      await settle();
    }

    it('offers the similar postings in the head', async () => {
      await inGroup();

      expect(element.querySelector('.pane-head .rel-btn')?.textContent).toContain('1 similar');
    });

    it('lists the decisions on its duplicates with the other vacancy named', async () => {
      await inGroup();

      const decisions = [...element.querySelectorAll('section h2')].find(
        (h) => h.textContent === 'Duplicate decisions',
      )?.parentElement;
      expect(decisions?.textContent).toContain('System: merged with Tech Lead, Payments (jobsch)');
      expect(decisions?.textContent).toContain('Text 95% contained');
    });
  });

  describe('place', () => {
    async function located(shown: Partial<VacancyDetail>): Promise<void> {
      fixture.componentRef.setInput('id', 'v2');
      TestBed.tick();
      http.expectOne('/api/vacancies/v2').flush(detail({ id: 'v2', ...shown }));
      await settle();
    }

    const fact = () =>
      [...element.querySelectorAll('app-fact-grid dt')].find((dt) => dt.textContent === 'Location')
        ?.nextElementSibling as HTMLElement | undefined;

    it('names the place in the head and links it from the Location fact', async () => {
      await located({ city: '6330 Cham', places: [vacancyPlace('cham', 'Cham', 'Zug')] });

      expect(element.querySelector('.pane-head p')?.textContent?.trim()).toBe(
        'Halden Pay AG, Cham',
      );
      expect(fact()?.querySelector('a')?.getAttribute('href')).toBe('/settings/places?place=cham');
    });

    it('opens the place in Settings → Places', async () => {
      await located({ city: '6330 Cham', places: [vacancyPlace('cham', 'Cham', 'Zug')] });
      const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);

      fact()!.querySelector('a')!.click();

      expect(navigate).toHaveBeenCalledWith(['/settings/places'], {
        queryParams: { place: 'cham' },
      });
    });

    it('tags a spelling not recognised yet', async () => {
      await located({ city: 'Région lémanique', places: [] });

      expect(fact()?.querySelector('.unrec')?.textContent).toBe('Région lémanique');
      expect(fact()?.querySelector('.tag')?.textContent).toBe('unrecognized');
    });

    it('says Remote with nothing to click', async () => {
      await located({ city: 'Remote', places: [], remoteSpelling: 'remote' });

      expect(fact()?.textContent?.trim()).toBe('Remote');
      expect(fact()?.querySelector('a, button')).toBeNull();
    });
  });

  describe('head', () => {
    async function shown(overrides: Partial<VacancyDetail>): Promise<void> {
      fixture.componentRef.setInput('id', 'v2');
      TestBed.tick();
      http.expectOne('/api/vacancies/v2').flush(detail({ id: 'v2', ...overrides }));
      await settle();
    }

    it('names the vacancy in the title of the tab', () => {
      expect(TestBed.inject(Title).getTitle()).toBe('Tech Lead Payments · Vacancy · jobs-crawler');
    });

    it('leads back to Review when the app opened on it', () => {
      const back = element.querySelector<HTMLAnchorElement>('a.back');

      expect(back?.getAttribute('href')).toBe('/review');
      expect(back?.textContent?.trim()).toBe('Review');
    });

    it('puts the comma right after a hidden employer', async () => {
      await shown({
        company: null,
        companyId: null,
        city: '6330 Cham',
        places: [vacancyPlace('cham', 'Cham', 'Zug')],
      });

      expect(element.querySelector('.pane-head p')?.textContent?.trim()).toBe(
        'Hidden employer, Cham',
      );
    });
  });

  it('tells the history in words with the time and who acted', async () => {
    fixture.componentRef.setInput('id', 'v2');
    TestBed.tick();
    http.expectOne('/api/vacancies/v2').flush(
      detail({
        id: 'v2',
        history: [
          {
            at: new Date(2026, 10, 20, 9, 5).toISOString(),
            from: null,
            to: 'discovered',
            by: 'system',
            rules: [],
            closedReason: null,
          },
          {
            at: new Date(2026, 10, 20, 13, 24).toISOString(),
            from: 'fetched',
            to: 'passed',
            by: 'agent',
            rules: [],
            closedReason: null,
          },
        ],
      }),
    );
    await settle();

    const history = [...element.querySelectorAll('[pane] section')].find(
      (section) => section.querySelector('h2')?.textContent === 'History',
    );
    const lines = [...(history?.querySelectorAll('li') ?? [])].map((li) =>
      li.textContent?.replace(/\s+/g, ' ').trim(),
    );
    expect(lines).toEqual([
      'Passed the filter, 20 Nov 13:24, agent',
      'Found, 20 Nov 09:05, system',
    ]);
  });

  it('shows a quote of every rule it was filtered out by and names them in the history', async () => {
    fixture.componentRef.setInput('id', 'v2');
    TestBed.tick();
    http.expectOne('/api/vacancies/v2').flush(
      detail({
        id: 'v2',
        status: 'filtered',
        text: 'Junior Entwickler\n- Deutsch zwingend erforderlich',
        filter: {
          verdict: 'reject',
          rules: [
            { criterion: 'level', quote: 'Junior', found: null },
            { criterion: 'language', quote: 'Deutsch zwingend', found: null },
          ],
          unconfirmed: [{ criterion: 'office', quote: 'Remote', found: null }],
          step: 'filter',
        },
        history: [
          {
            at: new Date(2026, 10, 20, 13, 24).toISOString(),
            from: 'fetched',
            to: 'filtered',
            by: 'agent',
            rules: ['level', 'language'],
            closedReason: null,
          },
        ],
      }),
    );
    await settle();

    const why = [...element.querySelectorAll('section')].find((section) =>
      section.querySelector('h2')?.textContent?.trim().startsWith('Why it was filtered out'),
    );
    expect(why?.querySelector('h2 small')?.textContent).toBe('Level, Language');
    expect(
      [...(why?.querySelectorAll('app-quote cite') ?? [])].map((cite) => cite.textContent),
    ).toEqual(['Level · filter step', 'Language · filter step']);
    expect(
      [...element.querySelectorAll('app-vacancy-text mark')].map((mark) => mark.textContent),
    ).toEqual(['Junior', 'Deutsch zwingend']);
    const history = [...element.querySelectorAll('[pane] section')].find(
      (section) => section.querySelector('h2')?.textContent === 'History',
    );
    expect(history?.querySelector('li')?.textContent?.replace(/\s+/g, ' ').trim()).toBe(
      'Filtered out: Level, Language, 20 Nov 13:24, agent',
    );
    const back = [...element.querySelectorAll('.actions button')].find(
      (button) => button.textContent?.trim() === 'Return to the queue',
    );
    expect(back?.className).toBe('btn');
  });

  describe('keys', () => {
    function press(key: string, target: EventTarget = document.body): void {
      target.dispatchEvent(new KeyboardEvent('keydown', { key, bubbles: true }));
      fixture.detectChanges();
    }

    it('shortlists with s', async () => {
      press('s');

      const patch = await vi.waitFor(() =>
        http.expectOne({ method: 'PATCH', url: '/api/vacancies/v1/status' }),
      );
      expect(patch.request.body).toEqual({ status: 'shortlisted' });
      patch.flush(detail({ status: 'shortlisted' }));
      await settle();
    });

    it('opens the reasons with x and closes them with Esc', () => {
      press('x');
      expect(element.querySelector('app-reason-picker')).not.toBeNull();

      press('Escape');
      expect(element.querySelector('app-reason-picker')).toBeNull();
      expect(button('Reject')).toBeDefined();
    });

    it('rejects for the first reason with x and 1', async () => {
      press('x');
      await fixture.whenStable();
      press('1');

      const patch = await vi.waitFor(() =>
        http.expectOne({ method: 'PATCH', url: '/api/vacancies/v1/status' }),
      );
      expect(patch.request.body).toEqual({ status: 'rejected', reason: 'minus_2' });
      patch.flush(
        detail({ status: 'rejected', rejectReason: 'minus_2', rejectLabel: 'Consulting' }),
      );
      await settle();
    });

    it('leaves keys typed into the note alone', () => {
      press('s', element.querySelector('textarea')!);
      press('x', element.querySelector('textarea')!);

      expect(element.querySelector('app-reason-picker')).toBeNull();
    });

    it('does nothing with s and x once the status allows neither', async () => {
      await rejectForTheFirstReason();

      press('s');
      press('x');

      expect(element.querySelector('app-reason-picker')).toBeNull();
    });
  });

  it('shows no duplicate block without a link', () => {
    expect(element.querySelector('section.duplicate')).toBeNull();
  });

  const problem = () => element.querySelector('app-load-problem .text')?.textContent;

  function clickRetry(): void {
    element.querySelector<HTMLButtonElement>('app-load-problem button')!.click();
    TestBed.tick();
  }

  describe('when the company cannot be read', () => {
    beforeAll(() => (down = ['/api/companies/c1']));
    afterAll(() => (down = []));

    it('says why where its card would be, and Retry reads only the company', async () => {
      expect(problem()).toBe(en.problem.serverFailed);
      expect(element.querySelector('app-company-card')).toBeNull();

      clickRetry();
      http.expectOne('/api/companies/c1').flush(company());
      http.expectNone('/api/vacancies/v1');
      await settle();

      expect(problem()).toBeUndefined();
      expect(element.querySelector('app-company-card')?.textContent).toContain('Card acquirer');
    });
  });

  describe('of a company without a brief', () => {
    beforeAll(() => (companyUnbriefed = true));
    afterAll(() => (companyUnbriefed = false));

    it('draws the company only once the reason is read', async () => {
      expect(element.querySelector('app-company-card')).toBeNull();

      http.expectOne((request) => request.url === '/api/runs').flush({ items: [] });
      await settle();

      expect(element.querySelector('app-company-card')?.textContent).toContain('No brief yet');
    });
  });

  describe('when the vacancy cannot be read', () => {
    beforeAll(() => (down = ['/api/vacancies/v1']));
    afterAll(() => (down = []));

    it('says why, and Retry reads only the vacancy', async () => {
      expect(problem()).toBe(en.problem.serverFailed);

      clickRetry();
      http.expectOne('/api/vacancies/v1').flush(detail());
      http.expectNone('/api/criteria/versions');
      http.expectNone('/api/sources');
      await settle();

      expect(problem()).toBeUndefined();
      expect(element.querySelector('h1')?.textContent).toBe('Tech Lead Payments');
    });
  });

  describe('when the criteria cannot be read', () => {
    beforeAll(() => (down = ['/api/criteria/versions']));
    afterAll(() => (down = []));

    it('shows the rating by the numbers of its rules, and Retry reads their texts', async () => {
      expect(problem()).toBe(en.problem.serverFailed);
      expect(element.querySelector('h2')?.textContent).toContain('Yellow band');
      expect(element.querySelector('app-chip')?.textContent).toBe('Plus: Plus 1');

      clickRetry();
      http.expectOne('/api/criteria/versions').flush([]);
      http.expectNone('/api/vacancies/v1');
      await settle();

      expect(problem()).toBeUndefined();
    });
  });

  describe('when the sources and the reasons cannot be read', () => {
    beforeAll(() => (down = ['/api/sources', '/api/reject-reasons']));
    afterAll(() => (down = []));

    it('shows the vacancy, and Retry reads both', async () => {
      expect(problem()).toBe(en.problem.serverFailed);
      expect(element.querySelector('h1')?.textContent).toBe('Tech Lead Payments');
      expect(element.querySelector('app-vacancy-text')).not.toBeNull();

      clickRetry();
      http.expectOne('/api/sources').flush([]);
      http.expectOne('/api/reject-reasons').flush([]);
      await settle();

      expect(problem()).toBeUndefined();
    });
  });

  describe('another vacancy opened before the answer', () => {
    const STATUS = { method: 'PATCH', url: '/api/vacancies/v1/status' };

    async function openAnother(): Promise<void> {
      fixture.componentRef.setInput('id', 'v2');
      TestBed.tick();
      http.expectOne('/api/vacancies/v2').flush(detail({ id: 'v2', role: 'Java Lead' }));
      await settle();
    }

    const notice = () => element.querySelector('.message')?.textContent;

    it('says nothing there about a decision that was taken, and reads the strip again', async () => {
      const reload = vi.spyOn(TestBed.inject(PipelineStore), 'reload');
      button('Shortlist')!.click();
      const request = http.expectOne(STATUS);
      await openAnother();

      request.flush(detail({ status: 'shortlisted' }));
      await settle();

      expect(element.querySelector('h1')?.textContent).toBe('Java Lead');
      expect(element.querySelector('app-pill')?.textContent).toContain('New');
      expect(notice()).toBeUndefined();
      expect(reload).toHaveBeenCalledTimes(1);
    });

    it('names the vacancy whose decision was refused', async () => {
      button('Shortlist')!.click();
      const request = http.expectOne(STATUS);
      await openAnother();

      flushProblem(request, 409, 'Changed meanwhile.');
      await settle();

      expect(notice()).toBe('Tech Lead Payments: Changed meanwhile.');
    });

    it('drops the notice of the vacancy left', async () => {
      button('Shortlist')!.click();
      http.expectOne(STATUS).flush(detail({ status: 'shortlisted' }));
      await settle();
      expect(notice()).toContain('Shortlisted.');

      await openAnother();

      expect(notice()).toBeUndefined();
    });

    it('says nothing there about a note that was added', async () => {
      const textarea = element.querySelector('textarea')!;
      textarea.value = 'Call the recruiter';
      textarea.dispatchEvent(new Event('input'));
      await fixture.whenStable();
      element.querySelector<HTMLButtonElement>('form button')!.click();
      const request = http.expectOne({ method: 'POST', url: '/api/vacancies/v1/decisions' });
      await openAnother();

      request.flush(detail());
      await settle();

      expect(notice()).toBeUndefined();
    });
  });

  describe('a repeated press', () => {
    const STATUS = { method: 'PATCH', url: '/api/vacancies/v1/status' };
    const STATUS_V2 = { method: 'PATCH', url: '/api/vacancies/v2/status' };
    const confirmation = () => TestBed.inject(Confirmation);

    /** The two clicks of a double click on what is at the place of the control then; the second may find nothing. */
    function doubleClick(find: () => HTMLElement | null | undefined): () => void {
      let detail = 2;
      return () => {
        detail = detail === 1 ? 2 : 1;
        click(find(), detail);
      };
    }

    /** The two taps of a double tap: a phone may count each as a first click. */
    function doubleTap(find: () => HTMLElement | null | undefined): () => void {
      return () => click(find(), 1);
    }

    function click(control: HTMLElement | null | undefined, detail: number): void {
      control?.dispatchEvent(new MouseEvent('click', { detail, bubbles: true, cancelable: true }));
      TestBed.tick();
    }

    /** A key held down: the first keydown, then one that repeats. */
    function held(key: string): () => void {
      let repeat = true;
      return () => {
        repeat = !repeat;
        keydown(key, repeat);
      };
    }

    function keydown(key: string, repeat = false): void {
      document.body.dispatchEvent(
        new KeyboardEvent('keydown', { key, repeat, bubbles: true, cancelable: true }),
      );
      TestBed.tick();
    }

    async function showing(vacancy: VacancyDetail): Promise<void> {
      fixture.componentRef.setInput('id', vacancy.id);
      TestBed.tick();
      http.expectOne(`/api/vacancies/${vacancy.id}`).flush(vacancy);
      await settle();
    }

    function fail(request: TestRequest, status: 409 | 500 | 0): void {
      if (status === 0) request.error(new ProgressEvent('error'));
      else if (status === 409) flushProblem(request, status, 'Changed meanwhile.');
      else request.flush(null, { status, statusText: 'Internal Server Error' });
    }

    const block = () => element.querySelector('section.duplicate');
    const reason = () => element.querySelector<HTMLButtonElement>('app-reason-picker button');
    const shortlisted = () => showing(detail({ id: 'v2', status: 'shortlisted' }));

    it('shortlists once for a double click on Shortlist', async () => {
      (
        await expectOneRequestPerPress({
          http,
          request: STATUS,
          press: doubleClick(() => button('Shortlist')),
          settle,
        })
      ).flush(detail({ status: 'shortlisted' }));
      await settle();

      expect(element.querySelector('app-pill')?.textContent).toContain('Shortlisted');
      expect(element.querySelectorAll('.notice-error')).toHaveLength(0);
    });

    it('asks nothing when the second click lands on Mark applied in the place of Shortlist', async () => {
      const ask = vi.spyOn(confirmation(), 'ask');

      click(button('Shortlist'), 1);
      http.expectOne(STATUS).flush(detail({ status: 'shortlisted' }));
      await settle();
      click(button('Mark applied'), 2);

      expect(ask).not.toHaveBeenCalled();
      expect(element.querySelector('app-pill')?.textContent).toContain('Shortlisted');
    });

    it('asks nothing when the second tap of a phone lands on Mark applied', async () => {
      const ask = vi.spyOn(confirmation(), 'ask');
      const tap = doubleTap(() => element.querySelector<HTMLElement>('.actions .btn.primary'));

      tap();
      http.expectOne(STATUS).flush(detail({ status: 'shortlisted' }));
      now -= FOLLOW_UP_MS;
      await settle();
      tap();

      expect(ask).not.toHaveBeenCalled();
    });

    it('shortlists once for a held s', async () => {
      (await expectOneRequestPerPress({ http, request: STATUS, press: held('s'), settle })).flush(
        detail({ status: 'shortlisted' }),
      );
      await settle();

      expect(element.querySelector('app-pill')?.textContent).toContain('Shortlisted');
    });

    it('rejects once for a double click on a reason', async () => {
      const press = doubleClick(reason);
      const request = await expectOneRequestPerPress({
        http,
        request: STATUS,
        press: () => {
          if (!reason()) click(button('Reject'), 1);
          press();
        },
        settle,
      });
      expect(request.request.body).toEqual({ status: 'rejected', reason: 'minus_2' });
      request.flush(detail({ status: 'rejected', rejectReason: 'minus_2' }));
      await settle();

      expect(element.querySelector('app-pill')?.textContent).toContain('Rejected');
    });

    it('rejects once for x and a held 1', async () => {
      const one = held('1');
      (
        await expectOneRequestPerPress({
          http,
          request: STATUS,
          press: () => {
            if (!reason()) keydown('x');
            one();
          },
          settle,
        })
      ).flush(detail({ status: 'rejected', rejectReason: 'minus_2' }));
      await settle();

      expect(element.querySelector('app-reason-picker')).toBeNull();
    });

    it('opens no reasons with x while a decision is in flight', () => {
      click(button('Shortlist'), 1);
      keydown('x');

      expect(element.querySelector('app-reason-picker')).toBeNull();
      http.expectOne(STATUS).flush(detail({ status: 'shortlisted' }));
    });

    it('holds every decision while one is in flight, keeping the focus and the words', async () => {
      const shortlist = button('Shortlist')!;
      shortlist.focus();

      click(shortlist, 1);
      await fixture.whenStable();
      const actions = [...element.querySelectorAll<HTMLButtonElement>('.actions button')];

      expect(
        actions.map((b) => [b.getAttribute('aria-disabled'), b.getAttribute('aria-busy')]),
      ).toEqual(actions.map(() => ['true', 'true']));
      expect(actions.some((b) => b.disabled)).toBe(false);
      expect(document.activeElement).toBe(shortlist);
      expect(actions.map((b) => label(b))).toEqual(['Shortlist', 'Reject', 'Watch']);

      click(button('Watch'), 1);
      http.expectNone({ method: 'PUT', url: '/api/vacancies/v1/watch' });
      http.expectOne(STATUS).flush(detail({ status: 'shortlisted' }));
      await settle();

      expect(button('Mark applied')?.hasAttribute('aria-busy')).toBe(false);
    });

    it('watches once for a double click on Watch, and unwatches once for one on Unwatch', async () => {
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
      const unwatch = { method: 'DELETE', url: '/api/vacancies/v1/watch' };
      (
        await expectOneRequestPerPress({
          http,
          request: unwatch,
          press: doubleClick(() => button('Unwatch')),
          settle,
        })
      ).flush(detail());
      await settle();

      expect(button('Watch')).toBeDefined();
    });

    it('sends a shortlisted vacancy back once for a double click on Back to Review', async () => {
      await shortlisted();

      (
        await expectOneRequestPerPress({
          http,
          request: STATUS_V2,
          press: doubleClick(() => button('Back to Review')),
          settle,
        })
      ).flush(detail({ id: 'v2' }));
      await settle();

      expect(button('Shortlist')).toBeDefined();
    });

    it('returns a filtered vacancy to the queue once for a double click', async () => {
      await showing(detail({ id: 'v2', status: 'filtered' }));

      const request = await expectOneRequestPerPress({
        http,
        request: STATUS_V2,
        press: doubleClick(() => button('Return to the queue')),
        settle,
      });
      expect(request.request.body).toEqual({ status: 'fetched' });
      request.flush(detail({ id: 'v2', status: 'fetched' }));
      await settle();
    });

    it('keeps a pair apart once for a double click on Not a duplicate', async () => {
      await showing(
        detail({ id: 'v2', duplicateOf: { vacancyId: 'v1', similarity: 0.74, kind: 'doubtful' } }),
      );
      const unlink = { method: 'DELETE', url: '/api/vacancies/v2/duplicate' };

      (
        await expectOneRequestPerPress({
          http,
          request: unlink,
          press: doubleClick(() => block()?.querySelectorAll<HTMLButtonElement>('button')[1]),
          settle,
        })
      ).flush(detail({ id: 'v2' }));
      await settle();

      expect(block()).toBeNull();
    });

    it('merges once for a double click on Merge, and splits once for one on Split', async () => {
      await showing(
        detail({ id: 'v2', duplicateOf: { vacancyId: 'v1', similarity: 0.74, kind: 'doubtful' } }),
      );
      const merge = { method: 'POST', url: '/api/vacancies/v2/merge' };

      (
        await expectOneRequestPerPress({
          http,
          request: merge,
          press: doubleClick(() => block()?.querySelector('button')),
          settle,
        })
      ).flush(detail({ id: 'v1' }));
      await vi
        .waitFor(() => http.expectOne('/api/vacancies/v2'))
        .then((r) => r.flush(detail({ id: 'v2', status: 'merged', mergedInto: 'v1' })));
      await settle();
      http.match('/api/vacancies/v1').forEach((r) => r.flush(detail({ id: 'v1' })));
      const split = { method: 'POST', url: '/api/vacancies/v2/split' };
      (
        await expectOneRequestPerPress({
          http,
          request: split,
          press: doubleClick(() => element.querySelector('.merged-note button')),
          settle,
        })
      ).flush(detail({ id: 'v2', status: 'fetched' }));
      await settle();

      expect(element.querySelector('.merged-note')).toBeNull();
    });

    it('adds a note once for a double click on Add note, keeping the text after a refusal', async () => {
      const textarea = element.querySelector('textarea') as HTMLTextAreaElement;
      textarea.value = 'Call the recruiter';
      textarea.dispatchEvent(new Event('input'));
      await fixture.whenStable();
      const post = { method: 'POST', url: '/api/vacancies/v1/decisions' };

      (
        await expectOneRequestPerPress({
          http,
          request: post,
          press: doubleClick(() => element.querySelector('form button')),
          settle,
        })
      ).flush(detail());
      await settle();

      expect(textarea.value).toBe('');
    });

    describe('Mark applied', () => {
      it('asks first with the question of Prepare, and sends nothing on Cancel', async () => {
        await shortlisted();

        click(button('Mark applied'), 1);
        await vi.waitFor(() => expect(confirmation().question()).not.toBeNull());

        expect(confirmation().question()).toEqual({
          title: 'Mark as applied?',
          text: 'Tech Lead Payments at Halden Pay AG moves to Applied, dated today. This cannot be taken back.',
          confirm: 'Mark applied',
        });
        confirmation().answer(false);
        await settle();
        http.expectNone(STATUS_V2);
        expect(button('Mark applied')?.hasAttribute('aria-busy')).toBe(false);
      });

      it('marks the vacancy applied once the question is answered', async () => {
        await shortlisted();

        click(button('Mark applied'), 1);
        await vi.waitFor(() => expect(confirmation().question()).not.toBeNull());
        confirmation().answer(true);
        const request = await vi.waitFor(() => http.expectOne(STATUS_V2));
        expect(request.request.body).toEqual({ status: 'applied' });
        request.flush(detail({ id: 'v2', status: 'applied' }));
        await settle();

        expect(element.querySelector('app-pill')?.textContent).toContain('Applied');
        expect(element.querySelector('.notice-ok')).not.toBeNull();
      });

      it.each([409, 500, 0] as const)(
        'opens one question for a double click and sends once, and again after a %i',
        async (status) => {
          await shortlisted();
          const ask = vi.spyOn(confirmation(), 'ask');

          click(button('Mark applied'), 1);
          click(button('Mark applied'), 2);
          await vi.waitFor(() => expect(confirmation().question()).not.toBeNull());
          click(button('Mark applied'), 1);
          expect(ask).toHaveBeenCalledTimes(1);
          confirmation().answer(true);
          fail(await vi.waitFor(() => http.expectOne(STATUS_V2)), status);
          await settle();
          click(button('Mark applied'), 1);
          await vi.waitFor(() => expect(confirmation().question()).not.toBeNull());
          confirmation().answer(true);
          (await vi.waitFor(() => http.expectOne(STATUS_V2))).flush(
            detail({ id: 'v2', status: 'applied' }),
          );
          await settle();

          expect(ask).toHaveBeenCalledTimes(2);
          expect(element.querySelector('app-pill')?.textContent).toContain('Applied');
        },
      );
    });
  });
});
