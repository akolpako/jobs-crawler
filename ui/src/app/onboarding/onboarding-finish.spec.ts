import {
  HttpTestingController,
  provideHttpClientTesting,
  TestRequest,
} from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { OnboardingRequest } from '../api/onboarding';
import { flushProblem } from '../api/problem-testing';
import { SourceConfig } from '../api/source';
import { PAGE_LOAD } from '../routing/stale-build';
import { ACCEPTED_KEY, EXPECTED, NO_KEY, SETTINGS } from '../settings/ai/ai-testing';
import { AnswersSnapshot, OnboardingAnswers } from './onboarding-answers';
import { scheduleZone } from './sites-step';
import { DRAFT_KEY, readDraft } from './onboarding-draft';
import { OnboardingGate } from './onboarding-gate';
import { OnboardingNotice } from './onboarding-notice';
import { PRESETS } from './country-presets-testing';
import { OnboardingPage } from './onboarding-page';
import { defaultRules, ownRule } from './hard-rules';
import { ownPoint } from './points';

@Component({ template: '' })
class Blank {}

function source(id: string, name: string, countries: readonly string[]): SourceConfig {
  return {
    id,
    adapter: true,
    badge: { name, letter: name[0], color: '#336699' },
    blockedInARow: null,
    blockedSearchPage: null,
    textsWaiting: 0,
    cardCheck: false,
    countries,
    enabled: false,
    keywords: [],
    limits: {
      minIntervalMinutes: 60,
      pagesPerQuery: 2,
      pauseMs: 1000,
      requestsPerDay: 400,
      textsPerRun: 50,
    },
    limitsResetAt: null,
    locations: [],
    nextRunAt: null,
    nextRunReason: null,
    requestsToday: 0,
    termsUrl: null,
    version: 2,
  } as SourceConfig;
}

const LOCAL = {
  ...source('local', 'Example Jobs', ['CH']),
  termsUrl: 'https://www.example.com/terms',
};
const WORLD = source('world', 'World Board', []);
const SOURCES = [LOCAL, WORLD, { ...source('gone', 'Gone', []), adapter: false }];
const CV = new File(['%PDF'], 'cv.pdf', { type: 'application/pdf' });
const TOO_BIG = new File([new Uint8Array(5 * 1024 * 1024 + 1)], 'big.pdf');

describe('OnboardingPage, pages 7 to 10 and the write', () => {
  let fixture: ComponentFixture<OnboardingPage>;
  let http: HttpTestingController;
  let element: HTMLElement;

  async function turn(): Promise<void> {
    await new Promise((resolve) => setTimeout(resolve));
    TestBed.tick();
    await new Promise((resolve) => setTimeout(resolve));
    TestBed.tick();
  }

  async function openOn(
    page: number,
    answers: Partial<AnswersSnapshot> = {},
    language = 'en',
    countries: readonly string[] = ['CH'],
  ): Promise<void> {
    vi.stubGlobal('matchMedia', (query: string) => ({ matches: query.includes('reduce') }));
    localStorage.setItem(
      DRAFT_KEY,
      JSON.stringify({
        version: 2,
        page,
        reached: page,
        language,
        countries,
        answers: {
          keywords: ['developer', 'java'],
          ownKeywords: [],
          passOff: [],
          passPicked: [],
          ownPass: [],
          fail: ['junior'],
          ownFail: [],
          rules: null,
          points: null,
          notes: null,
          ...answers,
        },
      }),
    );
    TestBed.configureTestingModule({
      providers: [
        provideHttpClientTesting(),
        provideRouter([{ path: '**', component: Blank }]),
        { provide: PAGE_LOAD, useValue: () => undefined },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(OnboardingPage);
    element = fixture.nativeElement;
    http.expectOne('/api/onboarding').flush({ needed: true, vacancies: 0 });
    await turn();
    http.expectOne('/api/onboarding/countries').flush(PRESETS);
    await pageDrawn();
    await turn();
  }

  async function pageDrawn(): Promise<void> {
    await vi.waitFor(() => {
      TestBed.tick();
      expect(element.querySelector('#ob-h')).not.toBeNull();
    });
  }

  afterEach(() => {
    http.verify();
    localStorage.clear();
    vi.unstubAllGlobals();
  });

  const text = (part: Element | null | undefined) =>
    part?.textContent?.replace(/\s+/g, ' ').trim() ?? '';
  const skipNote = () =>
    element.querySelector('.foot .link')?.getAttribute('aria-description') ?? '';
  const primary = () => element.querySelector<HTMLButtonElement>('.foot .primary')!;
  const skip = () =>
    [...element.querySelectorAll<HTMLButtonElement>('.foot .link')].find(
      (b) => text(b) === 'Skip',
    )!;
  const answers = () => readDraft(localStorage)!.answers!;
  const problems = () =>
    [...element.querySelectorAll('app-load-problem')].map((p) =>
      [text(p.querySelector('.text')), text(p.querySelector('button'))].filter(Boolean).join(' · '),
    );
  const copyButton = () =>
    [...element.querySelectorAll<HTMLButtonElement>('.part .btn')].find((b) =>
      ['Copy', 'Copied'].includes(text(b)),
    )!;

  async function click(target: HTMLElement): Promise<void> {
    target.click();
    await turn();
  }

  async function flushSources(): Promise<void> {
    http.expectOne('/api/sources').flush(SOURCES);
    await turn();
  }

  async function chooseFile(file: File): Promise<void> {
    const input = element.querySelector<HTMLInputElement>('input[type=file]')!;
    Object.defineProperty(input, 'files', { value: [file], configurable: true });
    input.dispatchEvent(new Event('change'));
    await turn();
  }

  async function openApp(): Promise<TestRequest> {
    primary().click();
    await turn();
    http.expectOne('/api/sources').flush(SOURCES);
    await turn();
    return http.expectOne({ method: 'POST', url: '/api/onboarding' });
  }

  function modelRead(
    failing: string,
    url: string,
    reads: Record<string, unknown>,
  ): Parameters<TestRequest['flush']> {
    return failing === url
      ? [null, { status: 503, statusText: 'Unavailable' }]
      : [reads[url] as object];
  }

  async function onSummary(answers: Partial<AnswersSnapshot> = {}, key = NO_KEY): Promise<void> {
    await openOn(10, answers);
    if (answers.mode === 'builtin') http.expectOne('/api/model/key').flush(key);
    if (answers.sites?.length) await flushSources();
    await turn();
  }

  const summaryRows = () => [...element.querySelectorAll('.sum li > span')].map(text);
  const summaryRow = (name: string) => summaryRows().find((row) => row.startsWith(`${name}: `));
  const changeLink = (name: string) =>
    element.querySelector<HTMLAnchorElement>(`a[aria-label="Change: ${name}"]`)!;

  describe('page 7', () => {
    it('lists the sites with an adapter, off, with their reach and limits', async () => {
      await openOn(7);
      await flushSources();

      expect([...element.querySelectorAll('.src b')].map(text)).toEqual([
        'Example Jobs',
        'World Board',
      ]);
      expect([...element.querySelectorAll('.src .reach')].map(text)).toEqual([
        'Only Switzerland',
        'Worldwide: will search in Switzerland',
      ]);
      expect(element.querySelector('.src .reach')!.getAttribute('aria-description')).toBe(
        'up to 400 requests a day · every 60 min',
      );
      expect(
        [...element.querySelectorAll<HTMLInputElement>('.src input')].map((i) => i.checked),
      ).toEqual([false, false]);
      expect(skipNote()).toBe('The sources stay off.');
      expect(element.querySelector('.warn')!.classList).not.toContain('quiet');
    });

    it('shows only the sites of the chosen countries and of the whole world', async () => {
      await openOn(7, {}, 'en', ['ES']);
      await flushSources();

      expect([...element.querySelectorAll('.src b')].map(text)).toEqual(['World Board']);
      expect(text(element.querySelector('.src .reach'))).toBe('Worldwide: will search in Spain');
    });

    it('names every chosen country under a site of the whole world', async () => {
      await openOn(7, {}, 'en', ['CH', 'ES']);
      await flushSources();

      expect([...element.querySelectorAll('.src .reach')].map(text)).toEqual([
        'Only Switzerland',
        'Worldwide: will search in Switzerland and Spain',
      ]);
    });

    it('drops a site the new countries hide from the chosen sites and from the count of page 10', async () => {
      await openOn(7, {}, 'en', ['CH', 'ES']);
      await flushSources();
      await click(
        element.querySelector<HTMLInputElement>('input[aria-label="Collect from Example Jobs"]')!,
      );
      await click(
        element.querySelector<HTMLInputElement>('input[aria-label="Collect from World Board"]')!,
      );

      fixture.componentRef.injector.get(OnboardingAnswers).setCountries(['ES']);
      await turn();

      expect(answers().sites).toEqual(['world']);
    });

    it('names the zone of the first chosen country when the browser gives none', () => {
      expect(scheduleZone('', PRESETS, ['ES'])).toBe('Europe/Madrid');
      expect(scheduleZone('', PRESETS, ['ES', 'CH'])).toBe('Europe/Zurich');
      expect(scheduleZone('', PRESETS, [])).toBe('UTC');
      expect(scheduleZone('America/New_York', PRESETS, ['ES'])).toBe('America/New_York');
    });

    it('links the terms of a site that declares them, in a new tab', async () => {
      await openOn(7);
      await flushSources();

      const links = [...element.querySelectorAll<HTMLAnchorElement>('.src a.terms')];
      expect(
        links.map((a) => [a.href, a.target, a.rel, a.getAttribute('aria-label'), text(a)]),
      ).toEqual([
        ['https://www.example.com/terms', '_blank', 'noopener', 'Terms of Example Jobs', 'Terms'],
      ]);
    });

    it('keeps a site switched on and the schedule in the draft', async () => {
      await openOn(7);
      await flushSources();

      await click(
        element.querySelector<HTMLInputElement>('input[aria-label="Collect from World Board"]')!,
      );
      await click(element.querySelector<HTMLInputElement>('.sched input')!);

      expect(answers()).toMatchObject({ sites: ['world'], schedule: true });
      expect(skip().classList).toContain('gone');
      expect(element.querySelector('.warn')!.classList).toContain('quiet');
    });

    it('says when the sites could not be read and reads them again', async () => {
      await openOn(7);
      http.expectOne('/api/sources').flush(null, { status: 503, statusText: 'Unavailable' });
      await turn();

      expect(problems()).toEqual(['The sources did not load: the server did not answer. · Retry']);

      await click(element.querySelector<HTMLButtonElement>('[role=alert] button')!);
      await flushSources();

      expect(element.querySelectorAll('.src')).toHaveLength(2);
    });
  });

  describe('page 8', () => {
    it('opens with the agent chosen', async () => {
      await openOn(8);

      expect(
        element.querySelector<HTMLInputElement>('input[name=ob-mode][value=agent]')!.checked,
      ).toBe(true);
      expect(element.querySelector('.con')).not.toBeNull();
      expect(element.querySelector('a[target=_blank]')).not.toBeNull();
      expect(primary().getAttribute('aria-disabled')).toBe(null);
      http.expectNone((request) => request.url.startsWith('/api/model/'));
    });

    it('shows the console with both commands and the link to the skill for the agent', async () => {
      await openOn(8);

      expect(text(element.querySelector('.con'))).toBe(
        '› /jobs evaluate evaluation_next_batch · 12 vacancies evaluation_submit_rating · green 3 Done: 3 in Review › /jobs prepare cv_fit_get · Senior Java Engineer Done: the CV checked against the vacancy',
      );
      expect(element.querySelector<HTMLAnchorElement>('a[target=_blank]')!.href).toBe(
        'https://github.com/akolpako/jobs-crawler#the-jobs-skill',
      );
    });

    it('writes the built-in evaluation to the draft once chosen', async () => {
      await openOn(8);

      await click(element.querySelector<HTMLInputElement>('input[name=ob-mode][value=builtin]')!);
      http.expectOne('/api/model/key').flush(NO_KEY);
      http.expectOne('/api/model/settings').flush(SETTINGS);
      http.expectOne('/api/model/choices').flush(EXPECTED);
      await turn();

      expect(answers().mode).toBe('builtin');
    });

    it('says Copied once the clipboard took the connection', async () => {
      await openOn(8, { mode: 'agent' });
      vi.stubGlobal('navigator', {
        ...navigator,
        clipboard: { writeText: () => Promise.resolve() },
      });

      await click(copyButton());

      expect(text(copyButton())).toBe('Copied');
    });

    it('does not say Copied when the clipboard refuses', async () => {
      await openOn(8, { mode: 'agent' });
      vi.stubGlobal('navigator', {
        ...navigator,
        clipboard: { writeText: () => Promise.reject(new DOMException('denied')) },
      });

      await click(copyButton());

      expect(text(copyButton())).toBe('Copy');
    });

    it('saves the key at once and keeps the tier, not the key, in the draft', async () => {
      await openOn(8, { mode: 'builtin' });
      http.expectOne('/api/model/key').flush(NO_KEY);
      http.expectOne('/api/model/settings').flush(SETTINGS);
      http.expectOne('/api/model/choices').flush(EXPECTED);
      await turn();

      const field = element.querySelector<HTMLInputElement>('app-ai-key-card input')!;
      field.value = 'sk-ant-example-0000000000000000';
      field.dispatchEvent(new Event('input'));
      await turn();
      element.querySelector<HTMLFormElement>('app-ai-key-card form')!.requestSubmit();
      await turn();
      const saved = http.expectOne({ method: 'PUT', url: '/api/model/key' });
      expect(saved.request.body).toEqual({ key: 'sk-ant-example-0000000000000000' });
      saved.flush(ACCEPTED_KEY);
      await turn();
      await click(element.querySelector<HTMLInputElement>('input[name=ob-tier][value=quality]')!);

      expect(localStorage.getItem(DRAFT_KEY)).not.toContain('sk-ant');
      expect(answers().tier).toBe('quality');
    });

    it('prices each tier as a first run of 100 vacancies, briefs included', async () => {
      await openOn(8, { mode: 'builtin' });
      http.expectOne('/api/model/key').flush(NO_KEY);
      http.expectOne('/api/model/settings').flush(SETTINGS);
      http.expectOne('/api/model/choices').flush(EXPECTED);
      await turn();

      expect(text(element.querySelector('#h-tier'))).toBe('Models · per 100 vacancies, first run');
      expect([...element.querySelectorAll('.tiers .cost')].map(text)).toEqual([
        '≈ $0.71',
        '≈ $1.70',
        '≈ $3.84',
      ]);
    });

    it.each(['/api/model/settings', '/api/model/choices'])(
      'keeps the tier names and reads the models again when %s fails',
      async (failing) => {
        await openOn(8, { mode: 'builtin' });
        http.expectOne('/api/model/key').flush(NO_KEY);
        const reads = { '/api/model/settings': SETTINGS, '/api/model/choices': EXPECTED };
        http
          .expectOne('/api/model/settings')
          .flush(...modelRead(failing, '/api/model/settings', reads));
        http
          .expectOne('/api/model/choices')
          .flush(...modelRead(failing, '/api/model/choices', reads));
        await turn();

        expect(problems()).toEqual(['The models did not load: the server did not answer. · Retry']);
        expect(element.querySelectorAll('input[name=ob-tier]')).toHaveLength(3);
        expect(element.querySelectorAll('.tiers .cost')).toHaveLength(0);

        await click(element.querySelector<HTMLButtonElement>('[role=alert] button')!);
        http.expectOne(failing).flush(reads[failing as keyof typeof reads]);
        await turn();

        expect(problems()).toEqual([]);
        expect(element.querySelectorAll('.tiers .cost')).toHaveLength(3);
      },
    );
  });

  describe('page 9', () => {
    it('offers Skip while no file is chosen', async () => {
      await openOn(9);

      expect(skipNote()).toBe('No CV: you can upload it later in Prepare.');
      expect(text(element.querySelector('.drop'))).toContain(
        'Choose the file again: the browser does not keep it in the draft.',
      );
    });

    it('refuses a file over 5 MB in the browser', async () => {
      await openOn(9);

      await chooseFile(TOO_BIG);

      expect(text(element.querySelector('[role=alert]'))).toBe('The file is larger than 5 MB.');
      expect(primary().getAttribute('aria-disabled')).toBe('true');
    });

    it('takes a PDF and offers the AI advice with the built-in evaluation', async () => {
      await openOn(9, { mode: 'builtin' });

      await chooseFile(CV);

      expect(text(element.querySelector('.drop'))).toContain('cv.pdf');
      expect(text(element.querySelector('.switch'))).toBe(
        'CV recommendations by the built-in evaluation',
      );
      expect(primary().getAttribute('aria-disabled')).toBe(null);
    });

    it('writes the size of the file in the words and numbers of the language', async () => {
      await openOn(9, {}, 'ru');

      await chooseFile(
        new File([new Uint8Array(1_572_864)], 'cv.pdf', { type: 'application/pdf' }),
      );

      expect(text(element.querySelector('.drop'))).toContain('cv.pdf · 1,5 МБ');
    });
  });

  describe('page 10', () => {
    it('says what will not work and links each part to its page', async () => {
      await onSummary({ mode: 'builtin' });

      expect(problems()).toEqual([
        'A collection will find nothing: no source is on. · Switch on sources',
        'The built-in evaluation will not start: no API key. · Set the key',
      ]);
      expect(element.querySelector('a[aria-label="Change: Sources"]')).toBeNull();
      await click(element.querySelector<HTMLButtonElement>('app-load-problem button')!);
      http.expectOne('/api/sources').flush(SOURCES);
      await turn();

      expect(text(element.querySelector('h1'))).toBe('Where to search?');
    });

    it('shows the summary when the key could not be read and reads it again', async () => {
      await openOn(10, { mode: 'builtin' });
      http.expectOne('/api/model/key').flush(null, { status: 503, statusText: 'Unavailable' });
      await turn();

      expect(problems()).toEqual([
        'The API key did not load: the server did not answer. · Retry',
        'A collection will find nothing: no source is on. · Switch on sources',
      ]);
      expect(summaryRow('Countries')).toBe('Countries: Switzerland');

      await click(element.querySelector<HTMLButtonElement>('[role=alert] button')!);
      http.expectOne('/api/model/key').flush(ACCEPTED_KEY);
      await turn();

      expect(problems()).toEqual([
        'A collection will find nothing: no source is on. · Switch on sources',
      ]);
    });

    it('shows the agent of an untouched page 8 and reads no key', async () => {
      await onSummary();

      expect([...element.querySelectorAll('.sum li')].map(text)).toContain(
        'Evaluated by: agentChange',
      );
      http.expectNone('/api/model/key');
      expect(problems()).toEqual([
        'A collection will find nothing: no source is on. · Switch on sources',
      ]);
    });

    it('writes no AI settings with the agent, whatever the tier and the advice say', async () => {
      await onSummary({ sites: ['world'], mode: 'agent', tier: 'quality' });

      (await openApp()).flush({});
      await turn();

      http.expectNone('/api/model/settings');
      expect(TestBed.inject(Router).url).toBe('/digest');
    });

    it('writes the answers, then the tier and the CV, and opens Digest', async () => {
      await onSummary(
        { sites: ['world'], schedule: true, mode: 'builtin', tier: 'quality' },
        ACCEPTED_KEY,
      );

      const write = await openApp();
      const body: OnboardingRequest = write.request.body;

      expect(body).toMatchObject({
        language: 'en',
        countries: ['CH'],
        keywords: ['developer', 'java'],
        titleRules: { pass: ['developer', 'java'], fail: ['junior'] },
        sources: [
          { id: 'local', enabled: false },
          { id: 'world', enabled: true },
        ],
        schedule: { enabled: true },
      });
      expect(body.criteria!.hardRules!.map((r) => r.key)).toEqual([
        'level',
        'language',
        'country',
        'employment',
        'client',
      ]);
      expect(body.criteria!.hardRules!.map((r) => r.countries)).toEqual([[], [], ['CH'], [], []]);
      write.flush({});
      await turn();
      http.expectOne({ method: 'GET', url: '/api/model/settings' }).flush(SETTINGS);
      await turn();
      const model = http.expectOne({ method: 'PUT', url: '/api/model/settings' });
      expect(model.request.body).toEqual({ ...SETTINGS, tier: 'quality' });
      model.flush({ ...SETTINGS, tier: 'quality' });
      await turn();

      expect(TestBed.inject(Router).url).toBe('/digest');
      expect(localStorage.getItem(DRAFT_KEY)).toBeNull();
      expect((await TestBed.inject(OnboardingGate).read()).needed).toBe(false);
    });

    it('writes only Spain and the sites it shows, without a Languages rule that rejects nothing', async () => {
      await openOn(10, { sites: ['world', 'local'] }, 'en', ['ES']);
      await flushSources();

      const body: OnboardingRequest = (await openApp()).request.body;

      expect(body.countries).toEqual(['ES']);
      expect(body.sources).toEqual([{ id: 'world', enabled: true }]);
      expect(body.criteria!.hardRules!.find((r) => r.key === 'country')).toMatchObject({
        fail: 'the employer or the office is outside Spain',
        countries: ['ES'],
      });
      expect(body.criteria!.hardRules!.map((r) => r.key)).not.toContain('language');
    });

    it('names no country on a Country rule that only marks', async () => {
      const rules = defaultRules({ languages: [], firstLanguages: [], countries: [] }).map((r) =>
        r.key === 'country' ? { ...r, fail: '', flag: 'abroad' } : r,
      );
      await onSummary({ sites: ['world'], rules });

      const body: OnboardingRequest = (await openApp()).request.body;

      expect(body.criteria!.hardRules!.find((r) => r.key === 'country')).toMatchObject({
        fail: null,
        unclear: 'abroad',
        countries: [],
      });
    });

    it('writes a sum of digits with the one currency and a sum with letters as typed', async () => {
      const points = {
        plus: [{ key: 'salaryTarget', text: null, weight: 2, on: true, sum: '120000' }],
        minus: [{ key: 'salaryFloor', text: null, weight: 2, on: true, sum: '90000 EUR' }],
      } as const;
      await onSummary({ points });

      const body: OnboardingRequest = (await openApp()).request.body;

      expect(body.criteria!.plus!.map((p) => p.text)).toEqual([
        'The published salary range reaches your target: 120000 CHF',
      ]);
      expect(body.criteria!.minus![0].text).toMatch(/: 90000 EUR$/);
    });

    it('names what was entered, in the order of the pages', async () => {
      await onSummary({
        passPicked: ['engineer'],
        sites: ['world', 'local'],
        schedule: true,
        mode: 'agent',
      });

      expect(summaryRows()).toEqual([
        'Language: English',
        'Countries: Switzerland',
        'Search words: developer · java',
        'Pass words: developer · java · engineer',
        'Fail words: junior',
        'Rules: Level · Languages · Country · Employment · Agency',
        'Pluses: Stack · Role scope · Product',
        'Minuses: Consulting · Company red flag',
        'Sources: Example Jobs · World Board',
        'Collection: every day at 07:00',
        'Evaluated by: agent',
        'CV: none',
      ]);
    });

    it('gives every Change link a name of its own', async () => {
      await onSummary({ sites: ['world'], mode: 'agent' });

      const names = [...element.querySelectorAll('.sum a')].map((a) =>
        a.getAttribute('aria-label'),
      );

      expect(new Set(names).size).toBe(summaryRows().length);
    });

    it('says a collection starts at the button while the schedule is off', async () => {
      await onSummary({ sites: ['world'] });

      expect(summaryRow('Collection')).toBe('Collection: only at the button');
    });

    it('has no row of sources or of their collection while no site is chosen', async () => {
      await onSummary({ schedule: true });

      expect(summaryRow('Sources')).toBeUndefined();
      expect(summaryRow('Collection')).toBeUndefined();
      http.expectNone('/api/sources');
    });

    it('says when the sites could not be read and reads them again', async () => {
      await openOn(10, { sites: ['world'] });
      http.expectOne('/api/sources').flush(null, { status: 503, statusText: 'Unavailable' });
      await turn();

      expect(problems()).toEqual(['The sources did not load: the server did not answer. · Retry']);
      expect(summaryRow('Collection')).toBeUndefined();

      await click(element.querySelector<HTMLButtonElement>('[role=alert] button')!);
      await flushSources();

      expect(summaryRow('Sources')).toBe('Sources: World Board');
    });

    it('names a list of five in full', async () => {
      await onSummary({ keywords: ['one', 'two', 'three', 'four', 'five'] });

      expect(summaryRow('Search words')).toBe('Search words: one · two · three · four · five');
    });

    it('counts what a list of more than five does not name', async () => {
      await onSummary({ keywords: ['one', 'two', 'three', 'four', 'five', 'six'] });

      expect(summaryRow('Search words')).toBe(
        'Search words: one · two · three · four · five and 1 more',
      );
    });

    it('says none for an empty list', async () => {
      await onSummary({ fail: [], points: { plus: [], minus: [] }, rules: [] });

      expect(summaryRow('Fail words')).toBe('Fail words: none');
      expect(summaryRow('Rules')).toBe('Rules: none');
      expect(summaryRow('Pluses')).toBe('Pluses: none');
      expect(summaryRow('Minuses')).toBe('Minuses: none');
    });

    it('names an own rule by its name and an own point by its text, of those that are on', async () => {
      await onSummary({
        rules: [
          { ...ownRule('Travel, weekly'), fail: 'travel every week' },
          { ...ownRule('Shifts'), on: false },
        ],
        points: {
          plus: [{ ...ownPoint(), text: 'Small teams, short releases' }],
          minus: [{ ...ownPoint(), text: 'Shifts', on: false }],
        },
      });

      expect(summaryRow('Rules')).toBe('Rules: Travel, weekly');
      expect(summaryRow('Pluses')).toBe('Pluses: Small teams, short releases');
      expect(summaryRow('Minuses')).toBe('Minuses: none');
    });

    it('shows a change made on an earlier page', async () => {
      await onSummary();
      await click(changeLink('Fail words'));
      const intern = [...element.querySelectorAll<HTMLElement>('.stop app-chip-picker button')];

      await click(intern.find((chip) => text(chip) === 'intern')!);
      await click(
        [...element.querySelectorAll<HTMLButtonElement>('.foot .link')].find(
          (b) => text(b) === 'To the summary',
        )!,
      );

      expect(summaryRow('Fail words')).toBe('Fail words: junior · intern');
    });

    it('lists the chosen countries and leads to page 2', async () => {
      await openOn(10, {}, 'en', ['CH', 'ES']);
      await turn();

      expect(summaryRow('Countries')).toBe('Countries: Switzerland and Spain');
      await click(element.querySelector<HTMLAnchorElement>('a[aria-label="Change: Countries"]')!);

      expect(text(element.querySelector('h1'))).toBe('Where are you looking for work?');
    });

    it('leads to the page of a part the server refuses', async () => {
      await onSummary();

      flushProblem(await openApp(), 400, 'Onboarding, part criteria: a rule has no text', {
        part: 'criteria',
      });
      await turn();

      expect(problems()[0]).toBe(
        'Not saved: Onboarding, part criteria: a rule has no text · Hard rules',
      );
      expect(primary().getAttribute('aria-disabled')).toBe(null);
      expect(localStorage.getItem(DRAFT_KEY)).not.toBeNull();
    });

    it('says when the settings exist already and opens the app on the link', async () => {
      await onSummary();

      flushProblem(await openApp(), 409, 'Settings are configured already');
      await turn();

      expect(problems()[0]).toBe('The settings were already saved in another tab. · Open the app');
      expect(TestBed.inject(Router).url).not.toBe('/digest');

      await click(element.querySelector<HTMLButtonElement>('[role=alert] button')!);

      expect(TestBed.inject(Router).url).toBe('/digest');
    });

    it('stays on the page when the network fails', async () => {
      await onSummary();

      (await openApp()).error(new ProgressEvent('error'), { status: 0 });
      await turn();

      expect(problems()[0]).toBe('Not saved: The server is not reachable.');
    });

    it('opens Digest with a notice when the CV is refused after the settings', async () => {
      await openOn(9);
      await chooseFile(CV);
      await click(primary());

      (await openApp()).flush({});
      await turn();
      flushProblem(
        http.expectOne({ method: 'POST', url: '/api/cv' }),
        400,
        'The file has 14 pages, at most 10.',
      );
      await turn();

      expect(TestBed.inject(Router).url).toBe('/digest');
      expect(TestBed.inject(OnboardingNotice).message()).toBe(
        'CV not uploaded: The file has 14 pages, at most 10. Upload it in Prepare.',
      );
    });
  });
});
