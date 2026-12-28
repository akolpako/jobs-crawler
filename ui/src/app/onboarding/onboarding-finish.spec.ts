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
import { ModelOptions, ModelPlan } from '../api/model';
import {
  ANTHROPIC,
  BALANCED,
  EMPTY,
  NO_PROVIDER_KEY,
  offChoice,
  OPTIONS,
  presetChoice,
  withProvider,
  withTasks,
} from '../settings/ai/plan-testing';
import { AnswersSnapshot, OnboardingAnswers } from './onboarding-answers';
import { scheduleZone } from './sites-step';
import { DRAFT_KEY, readDraft } from './onboarding-draft';
import { OnboardingGate } from './onboarding-gate';
import { OnboardingNotice } from './onboarding-notice';
import { PRESETS } from './country-presets-testing';
import { OnboardingPage } from './onboarding-page';
import { defaultRules, ownRule } from './hard-rules';
import { ownPoint } from './points';

type Stage = ModelPlan['evaluate'];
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
const NO_KEY = withProvider(NO_PROVIDER_KEY);
const OPENAI_KEY_ALONE: ModelOptions = {
  ...OPTIONS,
  providers: [NO_PROVIDER_KEY, { ...ANTHROPIC, provider: 'openai', name: 'OpenAI' }],
};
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
    // The read of the pipeline that the end of Onboarding asks for.
    http.match('/api/pipeline');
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

  async function flushModels(
    options: ModelOptions = OPTIONS,
    plan: ModelPlan = EMPTY,
  ): Promise<void> {
    http.expectOne('/api/model/options').flush(options);
    http.expectOne('/api/model/plan').flush(plan);
    await turn();
  }

  /** The reads of a page that shows who does Evaluate and Prepare. */
  async function flushStored(
    answers: Partial<AnswersSnapshot>,
    options: ModelOptions,
    plan: ModelPlan,
  ): Promise<void> {
    if (answers.chosenMode === 'agent') return;
    if (answers.chosenMode === 'builtin') return flushModels(options, plan);
    http.expectOne('/api/model/plan').flush(plan);
    await turn();
    http.match('/api/model/options').forEach((request) => request.flush(options));
    await turn();
  }

  async function onSummary(
    answers: Partial<AnswersSnapshot> = {},
    options: ModelOptions = NO_KEY,
    plan: ModelPlan = EMPTY,
  ): Promise<void> {
    await openOn(10, answers);
    await flushStored(answers, options, plan);
    if (answers.sites?.length) await flushSources();
    await turn();
  }

  /** The CV is chosen on page 9, as the draft does not keep the file, and page 10 is opened. */
  async function onSummaryWithCv(
    answers: Partial<AnswersSnapshot>,
    options: ModelOptions = OPTIONS,
    plan: ModelPlan = EMPTY,
  ): Promise<void> {
    await openOn(9, answers);
    await flushStored(answers, options, plan);
    await chooseFile(CV);
    await click(primary());
    await flushStored(answers, options, plan);
  }

  async function planWritten(
    options: ModelOptions = OPTIONS,
    plan: ModelPlan = EMPTY,
  ): Promise<TestRequest> {
    http.expectOne({ method: 'GET', url: '/api/model/plan' }).flush(plan);
    http.expectOne({ method: 'GET', url: '/api/model/options' }).flush(options);
    await turn();
    return http.expectOne({ method: 'PUT', url: '/api/model/plan' });
  }

  const chosenRadio = () =>
    element.querySelector<HTMLInputElement>('input[name=ob-mode]:checked')?.value;
  const notes = () => [...element.querySelectorAll('.note')].map(text);
  const cvSentence = () => notes().find((note) => note.startsWith('When you finish'));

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
      await flushStored({}, OPTIONS, EMPTY);

      expect(chosenRadio()).toBe('agent');
      expect(element.querySelector('.con')).not.toBeNull();
      expect(element.querySelector('a[target=_blank]')).not.toBeNull();
      expect(primary().getAttribute('aria-disabled')).toBe(null);
      expect(answers().chosenMode).toBeNull();
      http.expectNone('/api/model/options');
    });

    it.each<[Stage, Stage, 'agent' | 'builtin']>([
      ['api', 'api', 'builtin'],
      ['agent', 'agent', 'agent'],
      ['api', 'agent', 'builtin'],
      ['agent', 'api', 'agent'],
    ])(
      'opens with what is in force: Evaluate %s and Prepare %s',
      async (evaluate, prepare, shown) => {
        await openOn(8);
        await flushStored({}, OPTIONS, { ...BALANCED, evaluate, prepare });

        expect(chosenRadio()).toBe(shown);
        expect(answers().chosenMode).toBeNull();
      },
    );

    it('takes an old draft that says agent for untouched', async () => {
      await openOn(8, { mode: 'agent' } as Partial<AnswersSnapshot>);
      await flushStored({}, OPTIONS, BALANCED);

      expect(chosenRadio()).toBe('builtin');
    });

    it('keeps the built-in evaluation an old draft chose', async () => {
      await openOn(8, { mode: 'builtin' } as Partial<AnswersSnapshot>);
      await flushModels(OPTIONS, { ...BALANCED, evaluate: 'agent', prepare: 'agent' });

      expect(chosenRadio()).toBe('builtin');
    });

    it('chooses neither until the stored plan was read, and says when it fails', async () => {
      await openOn(8);
      http.expectOne('/api/model/plan').flush(null, { status: 503, statusText: 'Unavailable' });
      await turn();

      expect(chosenRadio()).toBeUndefined();
      expect(problems()).toEqual([
        'The AI settings did not load: the server did not answer. · Retry',
      ]);
    });

    it('shows the console with both commands and the link to the skill for the agent', async () => {
      await openOn(8);
      await flushStored({}, OPTIONS, EMPTY);

      expect(text(element.querySelector('.con'))).toBe(
        '› /jobs evaluate evaluation_next_batch · 12 vacancies evaluation_submit_rating · green 3 Done: 3 in Review › /jobs prepare cv_fit_get · Senior Java Engineer Done: the CV checked against the vacancy',
      );
      expect(element.querySelector<HTMLAnchorElement>('a[target=_blank]')!.href).toBe(
        'https://github.com/akolpako/jobs-crawler#the-jobs-skill',
      );
    });

    it('writes the built-in evaluation to the draft once chosen', async () => {
      await openOn(8);
      await flushStored({}, OPTIONS, EMPTY);

      await click(element.querySelector<HTMLInputElement>('input[name=ob-mode][value=builtin]')!);
      http.expectNone('/api/model/plan');
      http.expectOne('/api/model/options').flush(NO_KEY);
      await turn();

      expect(answers().chosenMode).toBe('builtin');
    });

    it('shows the command that connects Claude Code to this server', async () => {
      await openOn(8);
      await flushStored({}, OPTIONS, EMPTY);

      expect(text(element.querySelector('pre'))).toBe(
        `claude mcp add --transport http --scope user jobs ${location.origin}/mcp`,
      );
    });

    it('opens with the preset of a draft stored before', async () => {
      await openOn(8, { chosenMode: 'builtin', tier: 'economy', cvAdvice: false });
      await flushModels(NO_KEY);

      expect(element.querySelector<HTMLInputElement>('input[name=ob-tier]:checked')!.value).toBe(
        'economy',
      );
    });

    it('says Copied once the clipboard took the connection', async () => {
      await openOn(8, { chosenMode: 'agent' });
      vi.stubGlobal('navigator', {
        ...navigator,
        clipboard: { writeText: () => Promise.resolve() },
      });

      await click(copyButton());

      expect(text(copyButton())).toBe('Copied');
    });

    it('does not say Copied when the clipboard refuses', async () => {
      await openOn(8, { chosenMode: 'agent' });
      vi.stubGlobal('navigator', {
        ...navigator,
        clipboard: { writeText: () => Promise.reject(new DOMException('denied')) },
      });

      await click(copyButton());

      expect(text(copyButton())).toBe('Copy');
    });

    it('saves the key at once and keeps the tier, not the key, in the draft', async () => {
      await openOn(8, { chosenMode: 'builtin' });
      await flushModels(NO_KEY);

      await click(element.querySelector<HTMLButtonElement>('app-provider-list button')!);
      const field = element.querySelector<HTMLInputElement>('app-provider-dialog input')!;
      field.value = 'sk-ant-example-0000000000000000';
      field.dispatchEvent(new Event('input'));
      await turn();
      element.querySelector<HTMLFormElement>('app-provider-dialog form')!.requestSubmit();
      await turn();
      const saved = http.expectOne({ method: 'PUT', url: '/api/model/providers/anthropic' });
      expect(saved.request.body).toEqual({ key: 'sk-ant-example-0000000000000000' });
      saved.flush(ANTHROPIC);
      await turn();
      await flushModels();
      await click(element.querySelector<HTMLInputElement>('input[name=ob-tier][value=quality]')!);

      expect(element.querySelector('app-provider-dialog')).toBeNull();
      expect(text(element.querySelector('[role=status].note'))).toBe(
        'Anthropic: key accepted, 3 models.',
      );
      expect(localStorage.getItem(DRAFT_KEY)).not.toContain('sk-ant');
      expect(answers().tier).toBe('quality');
    });

    it('offers only the provider of the presets and not the skill', async () => {
      await openOn(8, { chosenMode: 'builtin' });
      await flushModels();

      expect([...element.querySelectorAll('app-provider-list b')].map(text)).toEqual(['Anthropic']);
    });

    it('prices each preset for the estimate of the server', async () => {
      await openOn(8, { chosenMode: 'builtin' });
      await flushModels(NO_KEY);

      expect(text(element.querySelector('#h-tier'))).toBe('Models · per 100 vacancies');
      expect([...element.querySelectorAll('.tiers .cost')].map(text)).toEqual([
        '≈ $1.30',
        '≈ $6.50',
        '≈ $13.00',
      ]);
    });

    it('says what the provider gets, and without a key that a preset is not kept', async () => {
      await openOn(8, { chosenMode: 'builtin', tier: 'quality' });
      await flushModels(NO_KEY);

      expect(notes().some((note) => note.startsWith('Anthropic gets '))).toBe(true);
      expect(notes()).toContain(
        'Without an Anthropic key no preset is stored: the first one set in Settings → AI starts on Balanced.',
      );
    });

    it('leaves what the provider gets to its row once the key is stored', async () => {
      await openOn(8, { chosenMode: 'builtin' });
      await flushModels();

      expect(notes().some((note) => note.startsWith('Anthropic gets '))).toBe(false);
      expect(text(element.querySelector('app-provider-list .about'))).toContain('Gets ');
    });

    it.each(['/api/model/options', '/api/model/plan'])(
      'says when %s fails and reads the models again',
      async (failing) => {
        await openOn(8, { chosenMode: 'builtin' });
        for (const url of ['/api/model/options', '/api/model/plan']) {
          const request = http.expectOne(url);
          if (url === failing) request.flush(null, { status: 503, statusText: 'Unavailable' });
          else request.flush(url === '/api/model/options' ? OPTIONS : EMPTY);
        }
        await turn();

        expect(problems()).toEqual(['The models did not load: the server did not answer. · Retry']);
        expect(element.querySelectorAll('input[name=ob-tier]')).toHaveLength(0);

        await click(element.querySelector<HTMLButtonElement>('[role=alert] button')!);
        await flushModels();

        expect(problems()).toEqual([]);
        expect(element.querySelectorAll('input[name=ob-tier]')).toHaveLength(3);
      },
    );
  });

  describe('page 9', () => {
    it('offers Skip while no file is chosen', async () => {
      await openOn(9);
      await flushStored({}, OPTIONS, EMPTY);

      expect(skipNote()).toBe('No CV: you can upload it later in Prepare.');
      expect(text(element.querySelector('.drop'))).toContain(
        'Choose the file again: the browser does not keep it in the draft.',
      );
    });

    it('refuses a file over 5 MB in the browser', async () => {
      await openOn(9);
      await flushStored({}, OPTIONS, EMPTY);

      await chooseFile(TOO_BIG);

      expect(text(element.querySelector('[role=alert]'))).toBe('The file is larger than 5 MB.');
      expect(primary().getAttribute('aria-disabled')).toBe('true');
    });

    it('takes a PDF and offers the AI advice with the built-in evaluation', async () => {
      await openOn(9, { chosenMode: 'builtin' });
      await flushModels(NO_KEY);

      await chooseFile(CV);

      expect(notes()).toContain(
        'Your name and the text of the CV go to Anthropic; addresses, phone numbers and links are replaced.',
      );
      expect(element.querySelector<HTMLInputElement>('.switch input')!.checked).toBe(true);
      expect(text(element.querySelector('.drop'))).toContain('cv.pdf');
      expect(text(element.querySelector('.switch'))).toBe(
        'CV recommendations by the built-in evaluation',
      );
      expect(primary().getAttribute('aria-disabled')).toBe(null);
    });

    it('names no recipient of the CV with a key of another provider only', async () => {
      await openOn(9, { chosenMode: 'builtin' });
      await flushModels(OPENAI_KEY_ALONE);

      await chooseFile(CV);

      expect(element.querySelector('.switch input')).not.toBeNull();
      expect(notes().some((note) => note.includes('go to'))).toBe(false);
    });

    it('says when the AI settings could not be read and reads them again', async () => {
      await openOn(9, { chosenMode: 'builtin' });
      http.expectOne('/api/model/options').flush(null, { status: 503, statusText: 'Unavailable' });
      http.expectOne('/api/model/plan').flush(EMPTY);
      await turn();
      await chooseFile(CV);

      expect(problems()).toEqual([
        'The AI settings did not load: the server did not answer. · Retry',
      ]);

      await click(element.querySelector<HTMLButtonElement>('[role=alert] button')!);
      await flushModels();

      expect(problems()).toEqual([]);
    });

    it('leaves the advice off where the stored CV tasks are off', async () => {
      await openOn(9, { chosenMode: 'builtin' });
      await flushModels(OPTIONS, withTasks(BALANCED, offChoice('cv_review'), offChoice('cv_fit')));
      await chooseFile(CV);

      expect(element.querySelector<HTMLInputElement>('.switch input')!.checked).toBe(false);
    });

    it('writes the size of the file in the words and numbers of the language', async () => {
      await openOn(9, {}, 'ru');
      await flushStored({}, OPTIONS, EMPTY);

      await chooseFile(
        new File([new Uint8Array(1_572_864)], 'cv.pdf', { type: 'application/pdf' }),
      );

      expect(text(element.querySelector('.drop'))).toContain('cv.pdf · 1,5 МБ');
    });
  });

  describe('page 10', () => {
    it('says what will not work and links each part to its page', async () => {
      await onSummary({ chosenMode: 'builtin' });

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

    it.each(['openai', 'gemini'])(
      'asks for a model, not for a key, of a user with a key of %s only',
      async (other) => {
        await onSummary({ chosenMode: 'builtin' }, {
          ...OPENAI_KEY_ALONE,
          providers: [NO_PROVIDER_KEY, { ...OPENAI_KEY_ALONE.providers[1], provider: other }],
        } as ModelOptions);

        expect(problems()[1]).toBe(
          'The built-in evaluation will not start yet: once the setup ends, choose a model for each task in Settings → AI. · Finish and open Settings → AI',
        );
      },
    );

    it('ends Onboarding and opens Settings → AI, where the models are chosen', async () => {
      await onSummary({ chosenMode: 'builtin' }, OPENAI_KEY_ALONE);

      element.querySelectorAll<HTMLButtonElement>('app-load-problem button')[1].click();
      await turn();
      http.expectOne('/api/sources').flush(SOURCES);
      await turn();
      http.expectOne({ method: 'POST', url: '/api/onboarding' }).flush({});
      await turn();
      http.expectOne({ method: 'GET', url: '/api/model/plan' }).flush(EMPTY);
      http.expectOne({ method: 'GET', url: '/api/model/options' }).flush(OPENAI_KEY_ALONE);
      await turn();

      expect(TestBed.inject(Router).url).toBe('/settings/ai');
    });

    it('shows the summary when the AI settings could not be read and reads them again', async () => {
      await openOn(10, { chosenMode: 'builtin' });
      http.expectOne('/api/model/options').flush(null, { status: 503, statusText: 'Unavailable' });
      http.expectOne('/api/model/plan').flush(EMPTY);
      await turn();

      expect(problems()).toEqual([
        'The AI settings did not load: the server did not answer. · Retry',
        'A collection will find nothing: no source is on. · Switch on sources',
      ]);
      expect(summaryRow('Countries')).toBe('Countries: Switzerland');

      await click(element.querySelector<HTMLButtonElement>('[role=alert] button')!);
      await flushModels();

      expect(problems()).toEqual([
        'A collection will find nothing: no source is on. · Switch on sources',
      ]);
    });

    it('shows the agent of an untouched page 8 on a new installation', async () => {
      await onSummary();

      expect([...element.querySelectorAll('.sum li')].map(text)).toContain(
        'Evaluated by: agentChange',
      );
      expect(summaryRow('Prepared by')).toBeUndefined();
      http.expectNone('/api/model/options');
      expect(problems()).toEqual([
        'A collection will find nothing: no source is on. · Switch on sources',
      ]);
    });

    it.each<[Stage, Stage, string, string | undefined]>([
      ['api', 'api', 'Evaluated by: built-in evaluation', undefined],
      ['agent', 'agent', 'Evaluated by: agent', undefined],
      ['api', 'agent', 'Evaluated by: built-in evaluation', 'Prepared by: agent'],
      ['agent', 'api', 'Evaluated by: agent', 'Prepared by: built-in evaluation'],
    ])(
      'names and keeps Evaluate %s and Prepare %s while page 8 is untouched',
      async (evaluate, prepare, evaluated, prepared) => {
        const stored = { ...BALANCED, evaluate, prepare };
        await onSummary({}, OPTIONS, stored);

        expect(summaryRow('Evaluated by')).toContain(evaluated);
        expect(summaryRow('Prepared by')).toBe(prepared);
        (await openApp()).flush({});
        await turn();
        http.expectOne('/api/model/plan').flush(stored);
        http.expectOne('/api/model/options').flush(OPTIONS);
        await turn();

        expect(TestBed.inject(Router).url).toBe('/digest');
      },
    );

    it.each<['agent' | 'builtin', Stage]>([
      ['agent', 'agent'],
      ['builtin', 'api'],
    ])('puts both stages where page 8 chose: %s', async (chosenMode, stage) => {
      const stored: ModelPlan = { ...BALANCED, evaluate: 'api', prepare: 'agent' };
      await onSummary({ chosenMode }, OPTIONS, stored);

      (await openApp()).flush({});
      await turn();
      const saved = await planWritten(OPTIONS, stored);

      expect(saved.request.body).toMatchObject({ evaluate: stage, prepare: stage });
      saved.flush(stored);
      await turn();
    });

    it('leaves Evaluate and Prepare to /jobs with the agent, whatever the preset says', async () => {
      await onSummary({ sites: ['world'], chosenMode: 'agent', tier: 'quality' });

      (await openApp()).flush({});
      await turn();
      const saved = await planWritten();
      expect(saved.request.body).toMatchObject({ evaluate: 'agent', prepare: 'agent' });
      expect(saved.request.body.tasks).toEqual(EMPTY.tasks);
      expect(http.match('/api/pipeline')).toEqual([]);
      saved.flush(EMPTY);
      await turn();

      expect(TestBed.inject(Router).url).toBe('/digest');
      http.expectOne('/api/pipeline');
    });

    it('writes the answers, then the plan, then the CV, and opens Digest', async () => {
      await onSummaryWithCv({
        sites: ['world'],
        schedule: true,
        chosenMode: 'builtin',
        tier: 'quality',
      });
      await flushSources();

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
      const saved = await planWritten();
      http.expectNone('/api/cv');
      expect(saved.request.body).toMatchObject({
        evaluate: 'api',
        prepare: 'api',
        limits: EMPTY.limits,
        version: null,
      });
      expect(saved.request.body.tasks).toEqual(
        EMPTY.tasks.map((task) => presetChoice(task.task, 'quality')),
      );
      saved.flush(BALANCED);
      await turn();
      http.expectOne({ method: 'POST', url: '/api/cv' }).flush({});
      await turn();

      expect(TestBed.inject(Router).url).toBe('/digest');
      expect(localStorage.getItem(DRAFT_KEY)).toBeNull();
      expect((await TestBed.inject(OnboardingGate).read()).needed).toBe(false);
    });

    it('writes no plan when its pages change nothing of the stored one', async () => {
      await onSummary({ chosenMode: 'builtin' }, OPTIONS, BALANCED);

      (await openApp()).flush({});
      await turn();
      http.expectOne('/api/model/plan').flush(BALANCED);
      http.expectOne('/api/model/options').flush(OPTIONS);
      await turn();

      expect(TestBed.inject(Router).url).toBe('/digest');
    });

    it.each([
      {
        refused: 'the write',
        status: 409 as const,
        detail: 'The settings were changed elsewhere.',
      },
      {
        refused: 'the write',
        status: 503 as const,
        detail: 'The server failed; its log says why.',
      },
    ])(
      'keeps the CV and says on Digest that $refused of the plan failed with $status',
      async ({ status, detail }) => {
        await onSummaryWithCv({ chosenMode: 'builtin' });

        (await openApp()).flush({});
        await turn();
        flushProblem(await planWritten(), status, detail);
        await turn();

        const notice = TestBed.inject(OnboardingNotice);
        http.expectNone('/api/cv');
        expect(TestBed.inject(Router).url).toBe('/digest');
        expect(notice.message()).toBe(
          `AI settings not saved: ${detail} CV not uploaded: upload it in Prepare.`,
        );
        expect(notice.toAiSettings()).toBe(true);
      },
    );

    it('says on Digest that the plan could not be read', async () => {
      await onSummary();

      (await openApp()).flush({});
      await turn();
      flushProblem(http.expectOne('/api/model/plan'), 503, 'The server failed; its log says why.');
      http.expectOne('/api/model/options');
      await turn();

      const notice = TestBed.inject(OnboardingNotice);
      expect(notice.message()).toBe('AI settings not saved: The server failed; its log says why.');
      expect(notice.toAiSettings()).toBe(true);
    });

    it('ends the reason of the plan with a period before the line about the CV', async () => {
      await onSummaryWithCv({ chosenMode: 'builtin' });

      (await openApp()).flush({});
      await turn();
      flushProblem(await planWritten(), 409, 'The key or the provider are gone');
      await turn();

      expect(TestBed.inject(OnboardingNotice).message()).toBe(
        'AI settings not saved: The key or the provider are gone. CV not uploaded: upload it in Prepare.',
      );
    });

    it.each(['/api/model/options', '/api/model/plan'])(
      'does not send a CV whose provider was not named, as %s failed on page 10',
      async (failing) => {
        await openOn(9, { chosenMode: 'builtin' });
        await flushModels();
        await chooseFile(CV);
        await click(primary());
        for (const url of ['/api/model/options', '/api/model/plan']) {
          const request = http.expectOne(url);
          if (url === failing) request.flush(null, { status: 503, statusText: 'Unavailable' });
          else request.flush(url === '/api/model/options' ? OPTIONS : EMPTY);
        }
        await turn();
        expect(cvSentence()).toBeUndefined();

        (await openApp()).flush({});
        await turn();
        (await planWritten()).flush(BALANCED);
        await turn();

        http.expectNone('/api/cv');
        expect(TestBed.inject(Router).url).toBe('/digest');
        expect(TestBed.inject(OnboardingNotice).message()).toBe(
          'CV not uploaded: Anthropic would review it at once, and this was not said before you finished. Upload it in Prepare.',
        );
      },
    );

    it('says before the finish button that the provider gets the CV', async () => {
      await onSummaryWithCv({ chosenMode: 'builtin' });

      expect(cvSentence()).toBe(
        'When you finish, your CV is reviewed at once: Anthropic gets your name and the text of your CV.',
      );
    });

    it.each([
      { why: 'the agent', answers: { chosenMode: 'agent' }, options: OPTIONS },
      { why: 'no key', answers: { chosenMode: 'builtin' }, options: NO_KEY },
      { why: 'no advice', answers: { chosenMode: 'builtin', cvAdvice: false }, options: OPTIONS },
    ] as const)('says nothing of sending the CV with $why', async ({ answers, options }) => {
      await onSummaryWithCv(answers, options);

      expect(cvSentence()).toBeUndefined();
    });

    it('writes only Spain and the sites it shows, without a Languages rule that rejects nothing', async () => {
      await openOn(10, { sites: ['world', 'local'] }, 'en', ['ES']);
      await flushStored({}, NO_KEY, EMPTY);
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
        chosenMode: 'agent',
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
      await onSummary({ sites: ['world'], chosenMode: 'agent' });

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
      await flushStored({}, NO_KEY, EMPTY);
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

      await flushStored({}, NO_KEY, EMPTY);
      expect(summaryRow('Fail words')).toBe('Fail words: junior · intern');
    });

    it('lists the chosen countries and leads to page 2', async () => {
      await openOn(10, {}, 'en', ['CH', 'ES']);
      await flushStored({}, NO_KEY, EMPTY);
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

    it.each(['The file has 14 pages, at most 10.', 'The file has 14 pages, at most 10'])(
      'opens Digest with a notice when the CV is refused with “%s”',
      async (detail) => {
        await openOn(9);
        await flushStored({}, OPTIONS, EMPTY);
        await chooseFile(CV);
        await click(primary());
        await flushStored({}, OPTIONS, EMPTY);

        (await openApp()).flush({});
        await turn();
        (await planWritten()).flush(EMPTY);
        await turn();
        flushProblem(http.expectOne({ method: 'POST', url: '/api/cv' }), 400, detail);
        await turn();

        expect(TestBed.inject(Router).url).toBe('/digest');
        expect(TestBed.inject(OnboardingNotice).message()).toBe(
          'CV not uploaded: The file has 14 pages, at most 10. Upload it in Prepare.',
        );
      },
    );
  });
});
