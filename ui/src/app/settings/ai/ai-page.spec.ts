import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { ModelOption, ModelOptions, ModelPlan, ModelUsage } from '../../api/model';
import { flushProblem } from '../../api/problem-testing';
import { PIPELINE } from '../../pipeline/test-data';
import {
  expectFocusInSaveBar,
  expectSaveBarIdle,
  pressSaveTwice,
} from '../../shared/save-bar/save-bar-testing';
import { AiPage } from './ai-page';
import {
  ANTHROPIC,
  BALANCED,
  EMPTY,
  fixedTask,
  HAIKU,
  NO_PROVIDER_KEY,
  offChoice,
  OPTIONS,
  OPUS,
  presetChoice,
  SONNET,
  textOf,
  UNPRICED,
  USAGE,
  withProvider,
  withTasks,
} from './plan-testing';

const PLAN = '/api/model/plan';
const PROVIDER = '/api/model/providers/anthropic';
const PUT = { method: 'PUT', url: PLAN };
const KEY = 'sk-ant-test-invented-0000-Xq7d';
const NO_KEY = withProvider(NO_PROVIDER_KEY);
const VACANCIES = 'Up to … vacancies a step';
const COST = 'Stop at … $ a run (empty: no limit)';
const COST_ERROR = 'Allowed: up to 1000, in whole cents, or empty for no limit.';
const VACANCIES_ERROR = 'Allowed: a whole number from 1 to 1000.';

describe('AiPage', () => {
  let fixture: ComponentFixture<AiPage>;
  let http: HttpTestingController;
  let element: HTMLElement;

  function start(): void {
    TestBed.configureTestingModule({
      providers: [provideHttpClientTesting(), provideRouter([])],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(AiPage);
    element = fixture.nativeElement;
    document.body.append(element);
    TestBed.tick();
  }

  async function open(
    plan: ModelPlan = BALANCED,
    options: ModelOptions = OPTIONS,
    usage: ModelUsage | null = USAGE,
  ): Promise<void> {
    start();
    http.expectOne('/api/model/options').flush(options);
    http.expectOne(PLAN).flush(plan);
    http.expectOne('/api/sources').flush([]);
    const spend = http.expectOne('/api/model/usage');
    if (usage) spend.flush(usage);
    else spend.flush(null, { status: 503, statusText: 'Unavailable' });
    await fixture.whenStable();
  }

  /** Lets answered requests reach the page without waiting for those still open. */
  async function settle(): Promise<void> {
    await new Promise((done) => setTimeout(done));
    TestBed.tick();
  }

  const button = (label: string) =>
    [...element.querySelectorAll('button')].find((each) => textOf(each) === label)!;
  const saveButton = () => element.querySelector<HTMLButtonElement>('.savebar button.primary')!;
  const row = (task: string) =>
    [...element.querySelectorAll('app-task-row')].find((each) => textOf(each).startsWith(task))!;
  const picker = (task: string) => row(task).querySelector<HTMLButtonElement>('.pick')!;
  const models = () =>
    [...element.querySelectorAll('app-task-row .pick')].map((each) => textOf(each));
  const presets = () =>
    [...element.querySelectorAll('[aria-label="Fill all from a preset"] button')]
      .filter((each) => each.getAttribute('aria-pressed') === 'true')
      .map(textOf);
  const limit = (label: string) =>
    [...element.querySelectorAll<HTMLInputElement>('.limits input')].find((input) =>
      textOf(input.parentElement).startsWith(label),
    )!;
  const errorOf = (input: HTMLInputElement) =>
    textOf(element.querySelector(`#${input.getAttribute('aria-describedby')}`));
  const said = () => textOf(element.querySelector('.message'));
  const pipelineReads = () => http.match('/api/pipeline').filter((read) => !read.cancelled);

  async function press(label: string): Promise<void> {
    button(label).click();
    await settle();
  }

  async function openAnthropic(): Promise<void> {
    element.querySelector<HTMLButtonElement>('app-provider-list button')!.click();
    await settle();
  }

  async function pick(task: string, option: string): Promise<void> {
    picker(task).click();
    await settle();
    [...row(task).querySelectorAll<HTMLElement>('[role=option]')]
      .find((each) => textOf(each).startsWith(option))!
      .click();
    await settle();
  }

  async function leave(stage: string, worker: string): Promise<void> {
    const seg = element.querySelector(`ul[aria-label="${stage}"]`)!.parentElement!;
    [...seg.querySelectorAll('app-stage-worker button')]
      .find((each) => textOf(each) === worker)!
      .dispatchEvent(new MouseEvent('click', { bubbles: true }));
    await settle();
  }

  async function type(label: string, value: string): Promise<void> {
    limit(label).value = value;
    limit(label).dispatchEvent(new Event('input', { bubbles: true }));
    await settle();
  }

  async function save() {
    saveButton().click();
    await settle();
    return http.expectOne(PUT);
  }

  /** The page reads the models and the plan again after every change of a key. */
  async function readAgain(options: ModelOptions, plan: ModelPlan): Promise<void> {
    await settle();
    http.expectOne('/api/model/options').flush(options);
    http.expectOne(PLAN).flush(plan);
    await settle();
  }

  async function enterKey(
    options = OPTIONS,
    plan: ModelPlan = { ...EMPTY, version: 0 },
    path = PROVIDER,
  ) {
    const field = element.querySelector<HTMLInputElement>('app-provider-dialog input')!;
    field.value = KEY;
    field.dispatchEvent(new Event('input', { bubbles: true }));
    await press('Save key');
    const saved = options.providers.find((each) => path.endsWith(each.provider));
    http.expectOne({ url: path, method: 'PUT' }).flush(saved!);
    await readAgain(options, plan);
  }

  afterEach(() => element.remove());

  describe('while it opens', () => {
    const ANSWERS: Record<string, object> = {
      '/api/model/options': OPTIONS,
      [PLAN]: BALANCED,
      '/api/sources': [],
      '/api/model/usage': USAGE,
    };
    const answerTheRest = () =>
      http.match(() => true).forEach((read) => read.flush(ANSWERS[read.request.url]));

    it('says that it loads', () => {
      start();

      expect(textOf(element.querySelector('[role=status]'))).toBe('Loading…');
      http.match(() => true);
    });

    it.each(['/api/model/options', PLAN])('offers Retry when %s does not load', async (failed) => {
      start();
      http.expectOne(failed).flush(null, { status: 503, statusText: 'Down' });
      answerTheRest();
      await settle();
      expect(textOf(element.querySelector('app-load-problem'))).toContain(
        'Could not read the settings of AI: The server failed; its log says why.',
      );

      await press('Retry');
      answerTheRest();
      await settle();

      expect(models()).toHaveLength(8);
    });
  });

  it('puts the eight tasks under their stages', async () => {
    await open();

    const tasksOf = (stage: string) =>
      element.querySelectorAll(`ul[aria-label="${stage}"] app-task-row`).length;

    expect([tasksOf('Collect'), tasksOf('Evaluate'), tasksOf('Prepare')]).toEqual([1, 5, 2]);
    expect(element.querySelectorAll('app-stage-worker')).toHaveLength(2);
  });

  describe('a preset', () => {
    it('is marked by the stored choice', async () => {
      await open();

      expect(presets()).toEqual(['Balanced']);
      expect(element.querySelector('.savebar .bar')).toBeNull();
    });

    it('is not marked once a task has another model', async () => {
      await open();

      await pick('Rating', 'Opus');

      expect(presets()).toEqual([]);
    });

    it('fills every task and saves each as a preset', async () => {
      await open(withTasks(BALANCED, offChoice('translation')));

      await press('Better');

      expect(models()).toEqual(Array(8).fill('Opus 5.5'));
      const put = await save();
      expect(put.request.body.tasks).toEqual(
        OPTIONS.tasks.map(({ task }) => presetChoice(task, 'quality')),
      );
    });

    it('asks for the key first when there is none', async () => {
      await open(EMPTY, NO_KEY);

      await press('Balanced');

      expect(textOf(element.querySelector('app-provider-dialog h2'))).toBe('Set up Anthropic');
      expect(presets()).toEqual([]);
    });
  });

  describe('with a key of OpenAI only', () => {
    const openai = {
      ...ANTHROPIC,
      provider: 'openai',
      name: 'OpenAI',
      models: [{ ...HAIKU, id: 'gpt-6-luna', name: 'GPT-6 Luna' }],
    } as const;
    const options = { ...OPTIONS, providers: [NO_PROVIDER_KEY, openai] };
    const presetControl = () => element.querySelector('[aria-label="Fill all from a preset"]');
    const hint = () =>
      [...element.querySelectorAll('.note')]
        .map(textOf)
        .filter((note) => note.startsWith('Presets are for'));

    it('offers no preset and says to choose a model for each task', async () => {
      await open(EMPTY, options);

      expect(presetControl()).toBeNull();
      expect(hint()).toEqual([
        'Presets are for Anthropic only: choose a model for each task below.',
      ]);
    });

    it('says it no longer once every task has a model or is off', async () => {
      const chosen = withTasks(
        EMPTY,
        fixedTask('hard_rules', 'gpt-6-luna', 'medium', 'openai'),
        fixedTask('rating', 'gpt-6-luna', 'medium', 'openai'),
      );

      await open(chosen, options);

      expect(presetControl()).toBeNull();
      expect(hint()).toEqual([]);
    });

    it('offers the presets next to a key of Anthropic', async () => {
      await open(EMPTY, { ...OPTIONS, providers: [ANTHROPIC, openai] });

      expect(presetControl()).not.toBeNull();
      expect(hint()).toEqual([]);
    });
  });

  describe('the first key', () => {
    it('has nothing chosen before it', async () => {
      await open(EMPTY, NO_KEY);

      expect(models().filter((each) => each === 'Off')).toHaveLength(6);
      expect(models().filter((each) => each === 'Choose a model')).toHaveLength(2);
      expect(element.querySelector('.total')).toBeNull();
    });

    it('fills an empty page with Balanced and leaves the rest to Save', async () => {
      await open(EMPTY, NO_KEY);
      await press('Set up');

      await enterKey();

      expect(presets()).toEqual(['Balanced']);
      expect(said()).toMatch(/^Anthropic/);
      http.expectNone(PUT);
      const put = await save();
      expect(put.request.body).toMatchObject({ version: 0 });
    });

    it('fills nothing for a provider without presets', async () => {
      const openai = { ...NO_PROVIDER_KEY, provider: 'openai', name: 'OpenAI' } as const;
      const options = { ...OPTIONS, providers: [NO_PROVIDER_KEY, openai] };
      await open(EMPTY, options);
      element.querySelector<HTMLButtonElement>('button[aria-label="Set up: OpenAI"]')!.click();
      await settle();

      await enterKey(options, { ...EMPTY, version: 0 }, '/api/model/providers/openai');

      expect(presets()).toEqual([]);
      expect(element.querySelector('.savebar .bar')).toBeNull();
    });

    it('chooses a model only for the task it was entered for', async () => {
      await open(EMPTY, NO_KEY);
      await pick('Rating', 'Anthropic');

      await enterKey();

      expect(textOf(picker('Rating'))).toBe('Haiku 5.5');
      expect(models().filter((each) => each === 'Off')).toHaveLength(6);
    });

    it('leaves choices made before it alone', async () => {
      const kept = withTasks({ ...BALANCED, version: 9 }, fixedTask('rating', OPUS.id));
      await open(kept, NO_KEY);
      await press('Set up');

      await enterKey(OPTIONS, kept);

      expect(textOf(picker('Rating'))).toBe('Opus 5.5');
      expect(element.querySelector('.savebar .bar')).toBeNull();
    });
  });

  it('keeps unsaved choices over a check of the key', async () => {
    await open();
    await pick('Rating', 'Opus');
    await openAnthropic();

    await press('Check key');
    http.expectOne(`${PROVIDER}/check`).flush(ANTHROPIC);
    await readAgain(OPTIONS, { ...BALANCED, version: 4 });

    expect(textOf(picker('Rating'))).toBe('Opus 5.5');
    expect((await save()).request.body.version).toBe(4);
  });

  it('takes the tasks off a deleted key', async () => {
    await open();
    await openAnthropic();

    await press('Delete key');
    await press('Delete anyway');
    http.expectOne({ url: `${PROVIDER}?release=true`, method: 'DELETE' }).flush(null);
    await readAgain(NO_KEY, { ...EMPTY, version: 4 });

    expect(models().filter((each) => each === 'Off')).toHaveLength(6);
    expect(element.querySelector('.savebar .bar')).toBeNull();
  });

  describe('a stage left to /jobs', () => {
    it('shows no models and gets them back with the switch', async () => {
      await open(withTasks(BALANCED, fixedTask('rating', OPUS.id)));

      await leave('Evaluate', '/jobs skill');
      expect(element.querySelectorAll('ul[aria-label="Evaluate"] .pick')).toHaveLength(0);
      const put = await save();
      expect(put.request.body.evaluate).toBe('agent');
      expect(put.request.body.tasks).toContainEqual(fixedTask('rating', OPUS.id));
      put.flush({ ...put.request.body, version: 4 });
      await settle();
      await leave('Evaluate', 'API models');

      expect(textOf(picker('Rating'))).toBe('Opus 5.5');
    });

    it.each([
      [null, 1],
      ['2026-12-20T08:00:00Z', 0],
    ])('opens the instruction when the skill last called at %s: %s', async (lastCallAt, shown) => {
      await open(BALANCED, { ...OPTIONS, agent: { lastCallAt } });

      await leave('Prepare', '/jobs skill');

      expect(element.querySelectorAll('app-skill-dialog')).toHaveLength(shown);
    });

    it('has nothing in the total', async () => {
      await open({ ...BALANCED, evaluate: 'agent', prepare: 'agent' });

      expect(element.querySelector('ul[aria-label="Evaluate"] ~ .total')).toBeNull();
    });
  });

  it('counts the models without a price beside the total', async () => {
    const options = withProvider({ models: [...ANTHROPIC.models, UNPRICED] });

    await open(withTasks(BALANCED, fixedTask('rating', UNPRICED.id)), options);

    expect(textOf(element.querySelector('.total'))).toMatch(
      /^≈ \$[\d.]+ per 100 vacancies · without price: 1$/,
    );
  });

  describe('Last 30 days', () => {
    it.each<[Partial<ModelUsage>, string]>([
      [{}, 'Last 30 days: $4.12, 7 runs.'],
      [{ runs: 0, costUsd: 0 }, 'Last 30 days: no runs.'],
      [{ unpricedRuns: 1 }, 'Last 30 days: —, 7 runs.'],
    ])('with %o say %s', async (change, words) => {
      await open(BALANCED, OPTIONS, { ...USAGE, ...change });

      expect(textOf(element.querySelector('.usage'))).toBe(words);
    });

    it('are left out when they did not load', async () => {
      await open(BALANCED, OPTIONS, null);

      expect(element.querySelector('.usage')).toBeNull();
      expect(models()).toHaveLength(8);
    });
  });

  describe('Limits', () => {
    const limited = (costUsd: number): ModelPlan => ({
      ...BALANCED,
      limits: { ...BALANCED.limits, costUsd },
    });

    it.each([
      [VACANCIES, '0', VACANCIES_ERROR],
      [VACANCIES, '1001', VACANCIES_ERROR],
      [VACANCIES, '1.5', VACANCIES_ERROR],
      [COST, '-1', COST_ERROR],
      [COST, '1001', COST_ERROR],
      [COST, '0.001', COST_ERROR],
    ])('explain an invalid value of %s at the field: %s', async (label, value, error) => {
      await open();

      await type(label, value);

      expect(limit(label).getAttribute('aria-invalid')).toBe('true');
      expect(errorOf(limit(label))).toBe(error);
      expect(saveButton().disabled).toBe(true);
    });

    it('drop the explanation once the value is valid again', async () => {
      await open();
      await type(COST, '-1');

      await type(COST, '');

      expect(limit(COST).hasAttribute('aria-invalid')).toBe(false);
      expect(element.querySelector('.limits .notice-error')).toBeNull();
    });

    /** What Chromium makes of a pasted `abc`: the letters are dropped, the field is empty and reads as valid. */
    async function pasteLetters(): Promise<void> {
      limit(COST).value = '';
      limit(COST).dispatchEvent(
        new InputEvent('input', { inputType: 'insertFromPaste', bubbles: true }),
      );
      await settle();
    }

    it('refuse text that leaves the field empty instead of dropping the limit', async () => {
      await open(limited(5));

      await pasteLetters();
      saveButton().click();
      await settle();

      expect(errorOf(limit(COST))).toBe(COST_ERROR);
      http.expectNone(PUT);
    });

    it.each(['Backspace', 'Delete'])('take %s on such a field as no limit', async (key) => {
      await open(limited(5));
      await pasteLetters();

      limit(COST).dispatchEvent(new KeyboardEvent('keydown', { key, bubbles: true }));
      await settle();

      expect(element.querySelector('.limits .notice-error')).toBeNull();
      expect((await save()).request.body).toEqual(limited(0));
    });

    it('put the stored limit back on Discard', async () => {
      await open(limited(5));
      await pasteLetters();

      await press('Discard');

      expect(limit(COST).value).toBe('5');
      expect(element.querySelector('.limits .notice-error')).toBeNull();
    });

    it('show no money limit as an empty field with nothing to save', async () => {
      await open(limited(0));

      expect(limit(COST).value).toBe('');
      expect(element.querySelector('.savebar .bar')).toBeNull();
    });

    it.each([
      [2, '', 0],
      [0, '5', 5],
      [2, '0.29', 0.29],
    ])('save a limit of %s changed to "%s" as %s', async (stored, typed, sent) => {
      await open(limited(stored));

      await type(COST, typed);
      const put = await save();
      put.flush(limited(sent));
      await settle();

      expect(put.request.body).toEqual(limited(sent));
      expect(limit(COST).value).toBe(typed);
      expect(said()).toBe('Saved.');
    });
  });

  describe('a limit of 0', () => {
    it('is saved as no limit: the field empties and nothing stays unsaved', async () => {
      await open();

      await type(COST, '0');
      const put = await save();
      put.flush({ ...BALANCED, limits: { ...BALANCED.limits, costUsd: 0 } });
      await settle();

      expect(limit(COST).value).toBe('');
      expect(element.querySelector('.savebar .bar')).toBeNull();
      expect(said()).toBe('Saved.');
    });
  });

  describe('an effort changed by hand', () => {
    async function effort(task: string, value: string): Promise<void> {
      const select = row(task).querySelector('select')!;
      select.value = value;
      select.dispatchEvent(new Event('change', { bubbles: true }));
      await settle();
    }

    it('counts nothing once changed back, and the task follows its preset again', async () => {
      await open();
      await effort('Rating', 'high');
      expect(presets()).toEqual([]);

      await effort('Rating', 'medium');

      expect(presets()).toEqual(['Balanced']);
      expect(element.querySelector('.savebar .bar')).toBeNull();
    });

    it('keeps a task fixed that was fixed, also at the effort its preset would give', async () => {
      await open(withTasks(BALANCED, fixedTask('rating', SONNET.id, 'high')));

      await effort('Rating', 'medium');
      const put = await save();

      expect(put.request.body.tasks).toContainEqual(fixedTask('rating', SONNET.id, 'medium'));
    });

    it('counts nothing once another model is picked and the preset one again', async () => {
      await open();
      await pick('Rating', 'Opus');

      await pick('Rating', 'Sonnet');

      expect(presets()).toEqual(['Balanced']);
      expect(element.querySelector('.savebar .bar')).toBeNull();
    });
  });

  describe('a key to which no model of the app is open', () => {
    const closed = (models: ModelOption[]): ModelOptions => ({
      ...withProvider({ models }),
      presets: OPTIONS.presets.map(({ tier }) => ({ tier, tasks: [] })),
    });
    const why = () => textOf(element.querySelector('.no-models .text'));

    it.each([[[]], [[UNPRICED]]])('is named as the reason, with the models %j', async (models) => {
      await open(BALANCED, closed(models));

      expect(why()).toBe('This Anthropic key opens none of the models the presets use.');
    });

    const fix = () => element.querySelector<HTMLButtonElement>('.no-models button')!;
    async function pressFix(): Promise<void> {
      await open(BALANCED, closed([]));
      fix().focus();
      fix().click();
      await settle();
    }

    it('has one button that opens the key of the provider', async () => {
      await pressFix();

      expect(textOf(element.querySelector('app-provider-dialog h2'))).toBe('Anthropic');
    });

    it('leaves the focus on the button when its dialog is cancelled', async () => {
      await pressFix();

      await press('Cancel');

      expect(document.activeElement).toBe(fix());
    });

    it('gives the focus to the heading once a check of the key opens the models', async () => {
      await pressFix();
      await press('Check key');
      http.expectOne(`${PROVIDER}/check`).flush(ANTHROPIC);
      await readAgain(OPTIONS, BALANCED);

      await press('Cancel');

      expect(document.activeElement).toBe(element.querySelector('h2'));
    });

    it('gives the focus to the heading when the dialog is closed before the models are read', async () => {
      await pressFix();
      await press('Check key');
      http.expectOne(`${PROVIDER}/check`).flush(ANTHROPIC);
      await settle();
      await press('Cancel');

      await readAgain(OPTIONS, BALANCED);

      expect(document.activeElement).toBe(element.querySelector('h2'));
    });

    it('gives the focus to the heading once a new key opens the models', async () => {
      await pressFix();

      await enterKey(OPTIONS, BALANCED);

      expect(document.activeElement).toBe(element.querySelector('h2'));
    });

    it('is not mentioned once no task waits for a model', async () => {
      const byHand = withTasks(
        BALANCED,
        ...OPTIONS.tasks.map(({ task }) => fixedTask(task, UNPRICED.id)),
      );

      await open(byHand, closed([UNPRICED]));

      expect(why()).toBe('');
    });

    it('is not mentioned for a key that opens the models', async () => {
      await open();

      expect(why()).toBe('');
    });
  });

  describe('Save', () => {
    const sent = () => vi.waitFor(() => http.expectOne(PUT));

    it('counts the changes and puts them back on Discard', async () => {
      await open();
      await pick('Rating', 'Opus');
      await pick('Translation', 'Off');
      expect(textOf(element.querySelector('.savebar'))).toContain('2');

      await press('Discard');

      expect(models()).toEqual(Array(8).fill('Sonnet 5.5'));
      expect(element.querySelector('.savebar .bar')).toBeNull();
    });

    it('keeps what was not touched a preset', async () => {
      await open();
      await pick('Rating', 'Haiku');

      const put = await save();

      expect(put.request.body).toEqual(withTasks(BALANCED, fixedTask('rating', HAIKU.id)));
    });

    it('says that it is done, with the focus on it, and has the pipeline read again', async () => {
      await open();
      await pick('Rating', 'Haiku');
      const put = await save();

      put.flush({ ...put.request.body, version: 4 });
      await settle();

      expect(said()).toBe('Saved.');
      expect(document.activeElement).toBe(element.querySelector('.message'));
      expect(pipelineReads()).toHaveLength(1);
    });

    it('keeps a choice made while it runs', async () => {
      await open();
      await pick('Rating', 'Haiku');
      const put = await save();

      await pick('Translation', 'Opus');
      put.flush({ ...put.request.body, version: 4 });
      await settle();

      expect(textOf(picker('Translation'))).toBe('Opus 5.5');
      expect((await save()).request.body.version).toBe(4);
    });

    it('pressed twice sends one request and keeps the choices after a 500', async () => {
      await open();
      await pick('Rating', 'Haiku');

      const put = await pressSaveTwice(element, sent);
      put.flush(null, { status: 500, statusText: 'Down' });

      await expectSaveBarIdle(element);
      expect(textOf(picker('Rating'))).toBe('Haiku 5.5');
      expect(said()).toBe('The server failed; its log says why.');
      expect(pipelineReads()).toEqual([]);
    });

    it('goes to the task the server refuses', async () => {
      await open();
      await pick('Rating', 'Haiku');
      const put = await save();

      flushProblem(put, 400, 'Rating: the key does not offer the model', { task: 'rating' });
      await settle();

      expect(textOf(row('Rating').querySelector('.notice-error'))).toBe(
        'Rating: the key does not offer the model',
      );
      expect(document.activeElement).toBe(picker('Rating'));
      expect(pipelineReads()).toEqual([]);
    });

    it('drops the refusal once the task has another model', async () => {
      await open();
      await pick('Rating', 'Haiku');
      flushProblem(await save(), 400, 'Rating: no', { task: 'rating' });
      await settle();

      await pick('Rating', 'Opus');

      expect(row('Rating').querySelector('.notice-error')).toBeNull();
    });

    it('keeps the draft on a newer version after a 409', async () => {
      await open();
      await pick('Rating', 'Haiku');
      flushProblem(await save(), 409, 'The plan was changed meanwhile');
      await settle();
      expectFocusInSaveBar(element);

      await press('Reload and keep my changes');
      http.expectOne(PLAN).flush(withTasks({ ...BALANCED, version: 7 }, offChoice('translation')));
      await settle();

      expect(textOf(picker('Rating'))).toBe('Haiku 5.5');
      expect(textOf(picker('Translation'))).toBe('Off');
      expect(document.activeElement).toBe(element.querySelector('.message'));
      expect((await save()).request.body.version).toBe(7);
    });

    it('reads the plan again when Discard answers a 409', async () => {
      await open();
      await pick('Rating', 'Haiku');
      flushProblem(await save(), 409, 'The plan was changed meanwhile');
      await settle();

      await press('Discard');
      http.expectOne(PLAN).flush(withTasks({ ...BALANCED, version: 7 }, offChoice('translation')));
      await settle();

      expect(textOf(picker('Rating'))).toBe('Sonnet 5.5');
      expect(textOf(picker('Translation'))).toBe('Off');
    });
  });

  it('has the pipeline read again after a new key', async () => {
    await open(EMPTY, NO_KEY);
    await press('Set up');

    await enterKey();

    const reads = pipelineReads();
    expect(reads).toHaveLength(1);
    reads[0].flush(PIPELINE);
  });
});
