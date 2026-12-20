import {
  HttpTestingController,
  provideHttpClientTesting,
  TestRequest,
} from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { provideRouter, Router } from '@angular/router';
import { flushProblem } from '../api/problem-testing';
import { Settings } from '../api/settings';
import { I18n } from '../i18n/i18n';
import { PAGE_LOAD } from '../routing/stale-build';
import { CONFIG_PREVIEW, FULL_PREVIEW, NAMED_SOURCES } from '../settings/archive-testing';
import { RELOAD_MS } from '../settings/archive-import/archive-import';
import { Confirmation } from '../shared/confirm/confirmation';
import { Spider } from '../shared/spider/spider';
import { DRAFT_KEY, DRAFT_V1_KEY, readDraft } from './onboarding-draft';
import { OnboardingGate } from './onboarding-gate';
import { PRESETS } from './country-presets-testing';
import { OnboardingPage } from './onboarding-page';

@Component({ template: '' })
class Blank {}

const SETTINGS: Settings = {
  titleRules: { pass: ['java'], fail: [], overrides: [] },
  companySuffixes: [],
  reevaluateDays: 60,
  dedupThreshold: 0.9,
  dedupLevelWords: [],
  dedupReferenceLabels: [],
  schedule: { enabled: false, cron: '0 0 7 * * *', zone: 'Europe/Zurich' },
  scheduleRuns: true,
  language: 'de',
  version: 0,
};

const ARCHIVE = new File(['zip'], 'jobs-config.zip', { type: 'application/zip' });

function draft(value: object): string {
  return JSON.stringify(value);
}

describe('OnboardingPage', () => {
  let fixture: ComponentFixture<OnboardingPage>;
  let http: HttpTestingController;
  let element: HTMLElement;
  let loads: string[];

  async function turn(): Promise<void> {
    await new Promise((resolve) => setTimeout(resolve));
    TestBed.tick();
    await fixture.whenStable();
  }

  async function open(
    vacancies = 0,
    browser: readonly string[] = ['en-GB'],
    countries: (request: TestRequest) => void = (r) => r.flush(PRESETS),
  ): Promise<void> {
    loads = [];
    vi.spyOn(navigator, 'languages', 'get').mockReturnValue(browser);
    TestBed.configureTestingModule({
      providers: [
        provideHttpClientTesting(),
        provideRouter([{ path: '**', component: Blank }]),
        { provide: PAGE_LOAD, useValue: (url: string) => loads.push(url) },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    await TestBed.inject(Router).navigateByUrl('/onboarding');
    fixture = TestBed.createComponent(OnboardingPage);
    element = fixture.nativeElement;
    http.expectOne('/api/onboarding').flush({ needed: true, vacancies });
    TestBed.tick();
    countries(http.expectOne('/api/onboarding/countries'));
    await vi.waitFor(() => {
      TestBed.tick();
      expect(element.querySelector('#ob-h')).not.toBeNull();
    });
    await turn();
  }

  afterEach(() => {
    http.verify();
    localStorage.clear();
    document.documentElement.setAttribute('lang', 'en');
    vi.restoreAllMocks();
  });

  function words(part: Element | null | undefined): string {
    return part?.textContent?.replace(/\s+/g, ' ').trim() ?? '';
  }

  function button(text: string): HTMLButtonElement {
    const found = [...element.querySelectorAll<HTMLButtonElement>('button')].find(
      (b) => words(b) === text,
    );
    if (!found) throw new Error(`No button ${text}`);
    return found;
  }

  function heading(): HTMLElement {
    return element.querySelector<HTMLElement>('h1')!;
  }

  function stored(): unknown {
    const text = localStorage.getItem(DRAFT_KEY);
    return text === null ? null : JSON.parse(text);
  }

  function radio(name: string, value: string): HTMLInputElement {
    return element.querySelector<HTMLInputElement>(`input[name=${name}][value=${value}]`)!;
  }

  async function next(): Promise<void> {
    button('Next').click();
    await turn();
  }

  async function spiderGone(): Promise<void> {
    fixture.debugElement.query(By.directive(Spider)).componentInstance.done.emit('leave-up');
    await turn();
  }

  async function toPage2(): Promise<void> {
    await next();
    await spiderGone();
  }

  async function choose(file: File): Promise<void> {
    const input = element.querySelector<HTMLInputElement>('input[type=file]')!;
    Object.defineProperty(input, 'files', {
      value: { item: () => file, length: 1 },
      configurable: true,
    });
    input.dispatchEvent(new Event('change'));
    await turn();
  }

  async function imported(preview = CONFIG_PREVIEW): Promise<void> {
    await choose(ARCHIVE);
    http.expectOne('/api/import/preview').flush(preview);
    await turn();
    element.querySelector<HTMLButtonElement>('app-import-preview .btn.primary')!.click();
    await turn();
    TestBed.inject(Confirmation).answer(true);
    await turn();
    http.expectOne('/api/import').flush({
      scope: preview.scope,
      schemaVersion: 4,
      written: { settings: 1, sources: 3, criteria: 1, companies: 2 },
    });
    await turn();
  }

  describe('the first page', () => {
    it('greets, offers the three languages by their own names and the language of the browser chosen', async () => {
      await open(0, ['de-CH', 'en']);
      await vi.waitFor(() => expect(TestBed.inject(I18n).language()).toBe('de'));
      await turn();

      expect(words(element.querySelector('h1 .sr'))).toBe('Willkommen bei jobs-crawler');
      expect(element.querySelector('app-greeting')?.getAttribute('aria-hidden')).toBe('true');
      expect(
        [...element.querySelectorAll('[role=radiogroup] label b')].map((b) => words(b)),
      ).toEqual(['English', 'Deutsch', 'Русский']);
      expect(radio('language', 'de').checked).toBe(true);
    });

    it('opens in English when the browser speaks none of the three', async () => {
      await open(0, ['fr-CH', 'it']);

      expect(TestBed.inject(I18n).language()).toBe('en');
      expect(words(heading().querySelector('.sr'))).toBe('Welcome to jobs-crawler');
    });

    it('redraws in the language picked and keeps it in the draft, writing nothing to the server', async () => {
      await open();

      radio('language', 'ru').dispatchEvent(new Event('change'));
      await vi.waitFor(() => expect(TestBed.inject(I18n).language()).toBe('ru'));
      await turn();

      expect(document.documentElement.lang).toBe('ru');
      expect(words(element.querySelector('.sub'))).toBe('Выберите язык');
      expect(stored()).toMatchObject({
        version: 2,
        page: 1,
        reached: 1,
        language: 'ru',
        countries: ['CH'],
      });
    });

    it('has neither Back nor the import link of the top: the import is on the page', async () => {
      await open();

      expect(element.querySelector('.imp')).toBeNull();
      expect([...element.querySelectorAll('.foot button')].map((b) => words(b))).toEqual(['Next']);
      expect(words(element.querySelector('#import h2'))).toBe('Already have a configuration?');
      expect(words(element.querySelector('#import label.btn'))).toBe('Choose a file (.zip)');
    });

    it('says nothing of data on an empty database', async () => {
      await open(0);

      expect(element.querySelector('.warn')).toBeNull();
    });

    it('names the sites an import into an empty installation switches on', async () => {
      await open();
      await choose(ARCHIVE);
      http
        .expectOne('/api/import/preview')
        .flush({ ...CONFIG_PREVIEW, switchedOnSources: ['jobsch', 'linkedin'] });
      await turn();
      http.expectOne('/api/sources').flush(NAMED_SOURCES);
      await turn();

      expect(words(element.querySelector('app-import-preview .switched-on'))).toBe(
        'The import switches on jobs.ch and LinkedIn. They are collected only when you start a collection.',
      );
    });

    it('says that the vacancies already stored stay', async () => {
      await open(240);

      expect(words(element.querySelector('.warn'))).toBe(
        'The 240 vacancies in the database stay: Onboarding sets only the settings.',
      );
    });

    it('opens as on an empty database when the server cannot count the vacancies', async () => {
      loads = [];
      TestBed.configureTestingModule({
        providers: [provideHttpClientTesting(), provideRouter([{ path: '**', component: Blank }])],
      });
      http = TestBed.inject(HttpTestingController);
      fixture = TestBed.createComponent(OnboardingPage);
      element = fixture.nativeElement;
      http.expectOne('/api/onboarding').flush(null, { status: 503, statusText: 'Down' });
      TestBed.tick();
      http.expectOne('/api/onboarding/countries').flush(PRESETS);
      await turn();

      expect(element.querySelector('.warn')).toBeNull();
      expect(heading()).not.toBeNull();
    });
  });

  describe('moving between pages', () => {
    it('lets the spider climb out before page 2 comes', async () => {
      await open();

      await next();
      expect(element.querySelector('app-spider svg')?.getAttribute('data-pose')).toBe('leave-up');
      expect(element.querySelector('app-language-step')).not.toBeNull();

      await spiderGone();
      expect(words(heading())).toBe('Where are you looking for work?');
    });

    it('moves the focus to the heading and says the step to a screen reader', async () => {
      await open();

      await toPage2();

      expect(document.activeElement).toBe(heading());
      expect(words(element.querySelector('p.sr[aria-live]'))).toBe('Step 2 of 10: Country');
      expect(words(element.querySelector('.cap'))).toBe('Step 2 of 10 · Country');
    });

    it('marks the current step and makes the seen ones links', async () => {
      await open();
      await toPage2();

      const items = [...element.querySelectorAll('.bar li')];
      expect(items).toHaveLength(10);
      expect(items[1].getAttribute('aria-current')).toBe('step');
      expect(items[0].querySelector('a')?.getAttribute('title')).toBe('Language');
      expect(items[2].querySelector('a')).toBeNull();
    });

    it('goes back with Back, and forward again by the link of a step seen', async () => {
      await open();
      await toPage2();

      button('Back').click();
      await turn();
      expect(element.querySelector('app-language-step')).not.toBeNull();

      element.querySelectorAll<HTMLAnchorElement>('.bar li a')[0].click();
      await turn();
      expect(words(heading())).toBe('Where are you looking for work?');
    });

    it('opens the names of all steps from the caption and closes them on a pick', async () => {
      await open();
      await toPage2();
      const caption = element.querySelector<HTMLButtonElement>('.cap')!;
      expect(caption.getAttribute('aria-expanded')).toBe('false');

      caption.click();
      await turn();
      expect(caption.getAttribute('aria-expanded')).toBe('true');
      expect(element.querySelector('.bar.open')).not.toBeNull();

      element.querySelectorAll<HTMLAnchorElement>('.bar li a')[0].click();
      await turn();
      expect(element.querySelector('.bar.open')).toBeNull();
      expect(element.querySelector('app-language-step')).not.toBeNull();
    });

    it('closes the names on Escape, with the focus back on the caption', async () => {
      await open();
      await toPage2();
      const caption = element.querySelector<HTMLButtonElement>('.cap')!;
      caption.click();
      await turn();
      const focus = vi.spyOn(caption, 'focus');

      element
        .querySelector('.bar li a')!
        .dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
      await turn();

      expect(caption.getAttribute('aria-expanded')).toBe('false');
      expect(focus).toHaveBeenCalledOnce();
    });

    it('closes the names on a click elsewhere', async () => {
      await open();
      await toPage2();
      const caption = element.querySelector<HTMLButtonElement>('.cap')!;
      caption.click();
      await turn();

      heading().click();
      await turn();

      expect(caption.getAttribute('aria-expanded')).toBe('false');
    });

    it('shows the greeting still when page 1 comes again', async () => {
      await open();
      await toPage2();

      button('Back').click();
      await turn();

      expect([...element.querySelectorAll('app-greeting span')].map((s) => words(s))).toEqual([
        'Hello',
      ]);
    });

    it('keeps the page and the farthest one seen in the draft', async () => {
      await open();
      await toPage2();
      button('Next').click();
      TestBed.tick();
      http.expectOne('/api/sources').flush([]);
      await turn();

      expect(stored()).toMatchObject({
        version: 2,
        page: 3,
        reached: 3,
        language: 'en',
        countries: ['CH'],
      });
    });

    it('takes the import link of the top back to page 1 and its file button', async () => {
      await open();
      await toPage2();

      element.querySelector<HTMLAnchorElement>('.imp')!.click();
      await turn();

      expect(document.activeElement?.id).toBe('archive-file');
    });
  });

  describe('the second page', () => {
    const tile = (code: string) =>
      [...element.querySelectorAll<HTMLButtonElement>('[role=group] .country')].find((b) =>
        words(b).endsWith(code),
      )!;
    const pressed = () =>
      [...element.querySelectorAll('[role=group] [aria-pressed=true]')].map((b) => words(b));

    it('offers a tile for every country by code, the first chosen when the browser names none', async () => {
      await open();
      await toPage2();

      expect(element.querySelector('[role=group]')?.getAttribute('aria-label')).toBe('Countries');
      expect([...element.querySelectorAll('[role=group] .country')].map((b) => words(b))).toEqual([
        'Switzerland · CH',
        'Spain · ES',
      ]);
      expect(pressed()).toEqual(['Switzerland · CH']);
      expect(words(element.querySelector('app-country-step .lead'))).toBe(
        'Choose one country or several.',
      );
      expect(button('Next').getAttribute('aria-disabled')).toBe(null);
    });

    it('chooses the country of the region of the browser', async () => {
      await open(0, ['es-ES']);
      await toPage2();

      expect(pressed()).toEqual(['Spain · ES']);
    });

    it('takes both countries, keeps them in the draft, and blocks Next without one', async () => {
      await open();
      await toPage2();

      tile('ES').click();
      await turn();
      expect(pressed()).toEqual(['Switzerland · CH', 'Spain · ES']);
      expect(readDraft(localStorage)?.countries).toEqual(['CH', 'ES']);

      tile('CH').click();
      tile('ES').click();
      await turn();
      expect(pressed()).toEqual([]);
      expect(button('Next').getAttribute('aria-disabled')).toBe('true');
      expect(button('Next').getAttribute('aria-description')).toBe('Choose at least one country.');
    });

    it('says when the countries could not be read and reads them again', async () => {
      await open(0, ['en-GB'], (r) => r.flush(null, { status: 503, statusText: 'Down' }));
      await toPage2();

      expect(words(element.querySelector('app-country-step [role=alert] .text'))).toBe(
        'The countries did not load: the server did not answer.',
      );
      expect(button('Next').getAttribute('aria-disabled')).toBe('true');
      button('Retry').click();
      TestBed.tick();
      http.expectOne('/api/onboarding/countries').flush(PRESETS);
      await turn();
      expect(pressed()).toEqual(['Switzerland · CH']);
    });

    it('says when the server offers no country', async () => {
      await open(0, ['en-GB'], (r) => r.flush([]));
      await toPage2();

      expect(words(element.querySelector('app-country-step [role=group] .note'))).toBe(
        'The server offers no country.',
      );
      expect(button('Next').getAttribute('aria-disabled')).toBe('true');
    });
  });

  describe('the draft', () => {
    it('opens a draft of one country on its page with that country', async () => {
      localStorage.setItem(
        DRAFT_V1_KEY,
        draft({ version: 1, page: 2, reached: 3, language: 'en', country: 'CH' }),
      );
      await open(0, ['es-ES']);

      expect(words(heading())).toBe('Where are you looking for work?');
      expect(
        [...element.querySelectorAll('[role=group] [aria-pressed=true]')].map((b) => words(b)),
      ).toEqual(['Switzerland · CH']);
      expect(localStorage.getItem(DRAFT_V1_KEY)).toBeNull();
    });

    it('drops a country of the draft that has no preset and chooses anew', async () => {
      localStorage.setItem(
        DRAFT_KEY,
        draft({ version: 2, page: 2, reached: 2, language: 'en', countries: ['FR'] }),
      );
      await open(0, ['es-ES']);

      expect(
        [...element.querySelectorAll('[role=group] [aria-pressed=true]')].map((b) => words(b)),
      ).toEqual(['Spain · ES']);
    });

    it('opens on the page of the draft in its language, with the way to start over', async () => {
      localStorage.setItem(
        DRAFT_KEY,
        draft({ version: 2, page: 2, reached: 4, language: 'ru', countries: ['CH'] }),
      );
      await open();

      await vi.waitFor(() => expect(TestBed.inject(I18n).language()).toBe('ru'));
      await turn();
      expect(words(heading())).toBe('Где вы ищете работу?');
      expect(words(element.querySelector('.draft'))).toBe(
        'Продолжаем с того места, где вы остановились · Начать заново',
      );
      expect(element.querySelectorAll('.bar li a')).toHaveLength(3);
    });

    it('drops a draft of another format and starts on page 1', async () => {
      localStorage.setItem(
        DRAFT_KEY,
        draft({ version: 1, page: 4, reached: 4, language: 'ru', country: 'CH' }),
      );
      await open();

      expect(element.querySelector('app-language-step')).not.toBeNull();
      expect(element.querySelector('.draft')).toBeNull();
      expect(localStorage.getItem(DRAFT_KEY)).toBeNull();
    });

    it('starts over after the question: page 1, no draft, the language of the browser', async () => {
      localStorage.setItem(
        DRAFT_KEY,
        draft({ version: 2, page: 2, reached: 2, language: 'ru', countries: ['CH'] }),
      );
      await open();

      button('Начать заново').click();
      await turn();
      expect(TestBed.inject(Confirmation).question()?.title).toBe('Начать заново?');
      TestBed.inject(Confirmation).answer(true);
      await turn();

      expect(element.querySelector('app-language-step')).not.toBeNull();
      expect(element.querySelector('.draft')).toBeNull();
      expect(element.querySelectorAll('.bar li a')).toHaveLength(0);
      expect(localStorage.getItem(DRAFT_KEY)).toBeNull();
      expect(TestBed.inject(I18n).language()).toBe('en');
    });

    it('tells the screen reader of page 1 in the language of the browser after starting over', async () => {
      localStorage.setItem(
        DRAFT_KEY,
        draft({ version: 2, page: 2, reached: 2, language: 'ru', countries: ['CH'] }),
      );
      await open();

      button('Начать заново').click();
      await turn();
      TestBed.inject(Confirmation).answer(true);
      await vi.waitFor(() => expect(TestBed.inject(I18n).language()).toBe('en'));
      await turn();

      expect(words(element.querySelector('p.sr[aria-live]'))).toBe('Step 1 of 10: Language');
    });

    it('keeps everything when the question is answered with Cancel', async () => {
      localStorage.setItem(
        DRAFT_KEY,
        draft({ version: 2, page: 2, reached: 2, language: 'en', countries: ['CH'] }),
      );
      await open();

      button('Start over').click();
      await turn();
      TestBed.inject(Confirmation).answer(false);
      await turn();

      expect(words(heading())).toBe('Where are you looking for work?');
      expect(localStorage.getItem(DRAFT_KEY)).not.toBeNull();
    });
  });

  describe('the import of page 1', () => {
    it('opens Digest in the language of an imported configuration and drops the draft', async () => {
      localStorage.setItem(
        DRAFT_KEY,
        draft({ version: 2, page: 1, reached: 2, language: 'en', countries: ['CH'] }),
      );
      await open();

      await imported();
      http.expectOne('/api/settings').flush(SETTINGS);
      await vi.waitFor(() => expect(TestBed.inject(I18n).language()).toBe('de'));
      await turn();

      expect(TestBed.inject(Router).url).toBe('/digest');
      expect(localStorage.getItem(DRAFT_KEY)).toBeNull();
      expect((await TestBed.inject(OnboardingGate).read()).needed).toBe(false);
    });

    it('loads the app anew after a whole database', async () => {
      await open();
      await imported(FULL_PREVIEW);
      expect(loads).toEqual([]);

      await new Promise((resolve) => setTimeout(resolve, RELOAD_MS));

      expect(loads).toEqual(['/digest']);
    });

    it('says why the server refuses an archive and stays', async () => {
      await open();
      await choose(ARCHIVE);
      flushProblem(
        http.expectOne('/api/import/preview'),
        400,
        'The archive holds no configuration',
      );
      await turn();

      expect(words(element.querySelector('#import [role=alert]'))).toBe(
        'This file cannot be imported: The archive holds no configuration. Nothing was changed.',
      );
      expect(element.querySelector('app-language-step')).not.toBeNull();
    });
  });
});
