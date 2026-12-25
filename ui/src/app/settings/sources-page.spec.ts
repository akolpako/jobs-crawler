import {
  HttpTestingController,
  provideHttpClientTesting,
  TestRequest,
} from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Places, PlaceSearch } from '../api/place';
import { MAGENWIL, place, TREE } from '../api/place-testing';
import { SourceConfig } from '../api/source';
import { ModelOptions, ModelPlan } from '../api/model';
import { source } from '../collect/test-data';
import { tipOf } from '../shared/tip/tip-testing';
import { SourcesPage } from './sources-page';
import {
  BALANCED,
  fixedTask,
  NO_PROVIDER_KEY,
  offChoice,
  OPTIONS,
  withProvider,
  withTasks,
} from './ai/plan-testing';
import { I18n } from '../i18n/i18n';
import { flushProblem } from '../api/problem-testing';
import { expectOneRequestPerPress } from '../api/write-testing';
import { questionOnLeaving } from '../routing/unsaved-changes-testing';
import { Confirmation } from '../shared/confirm/confirmation';

const GONE_MODEL = fixedTask('card_check', 'claude-gone');
const JOBSCH = source('jobsch', {
  keywords: ['java', 'spring boot'],
  locations: [],
  badge: { name: 'jobs.ch', letter: 'J', color: '#1f4fd1' },
  requestsToday: 212,
  version: 4,
});
const COOLDOWN_UNTIL = '2026-11-19T18:00:00Z';
const FAR_COOLDOWN_UNTIL = '2099-11-19T18:00:00Z';
const LINKEDIN = source('linkedin', {
  enabled: false,
  keywords: ['Java'],
  locations: [
    { query: 'Switzerland', placeId: 'ch' },
    { query: 'Zurich', placeId: 'zurich' },
    { query: 'Basel', placeId: null },
    { query: 'Genf', placeId: 'gone' },
  ],
  limits: { ...JOBSCH.limits, pagesPerQuery: 4, minIntervalMinutes: 360 },
  badge: { name: 'LinkedIn', letter: 'L', color: '#0a66c2' },
  nextRunAt: COOLDOWN_UNTIL,
  nextRunReason: 'blocked',
  blockedInARow: 2,
  blockedSearchPage: null,
  textsWaiting: 0,
  cardCheck: false,
  version: 1,
});
const SWISSDEVJOBS = source('swissdevjobs', {
  keywords: ['java'],
  adapter: false,
  badge: null,
  version: 0,
});

const PLACES: Places = { places: TREE };
const SPAIN = { ...TREE[0], place: place('es', 'Spain', { kind: 'country', code: 'ES' }) };
const TECNOEMPLEO = source('tecnoempleo', {
  enabled: false,
  countries: ['ES'],
  badge: { name: 'Tecnoempleo', letter: 'T', color: '#1f4fd1' },
  version: 2,
});
const AT = new Intl.DateTimeFormat('en-GB', { dateStyle: 'medium', timeStyle: 'short' });
const local = (at: string) => AT.format(new Date(at));
const RESET_AT = '2026-12-02T13:05:00Z';

describe('SourcesPage', () => {
  let fixture: ComponentFixture<SourcesPage>;
  let http: HttpTestingController;
  let element: HTMLElement;

  async function open(
    sources: SourceConfig[] = [JOBSCH, LINKEDIN, SWISSDEVJOBS],
    places: Places = PLACES,
    models: { plan?: ModelPlan; options?: ModelOptions } = {},
  ): Promise<void> {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(SourcesPage);
    element = fixture.nativeElement;
    document.body.appendChild(element);
    TestBed.tick();
    http.expectOne('/api/sources').flush(sources);
    http.expectOne('/api/places').flush(places);
    answerModels(models);
    await settle();
  }

  function answerModels({ plan = BALANCED, options = OPTIONS } = {}): void {
    http.expectOne('/api/model/plan').flush(plan);
    http.expectOne('/api/model/options').flush(options);
  }

  const cards = () =>
    [...element.querySelectorAll('app-source-card section')].map((s) =>
      s.getAttribute('aria-label'),
    );

  async function settle(): Promise<void> {
    await new Promise((resolve) => setTimeout(resolve));
    TestBed.tick();
    http.match('/api/pipeline').forEach((r) => r.flush(null, { status: 503, statusText: 'Down' }));
    await fixture.whenStable();
  }

  function card(name: string): HTMLElement {
    const found = element.querySelector<HTMLElement>(`section[aria-label="${name}"]`);
    if (!found) throw new Error(`No card ${name}`);
    return found;
  }

  function list(name: string, title: string): HTMLElement {
    if (title === 'Limits') return limits(name);
    const found = [...card(name).querySelectorAll<HTMLElement>('.list')].find(
      (l) => l.querySelector('h4 span')?.textContent === title,
    );
    if (!found) throw new Error(`No list ${title}`);
    return found;
  }

  function limits(name: string): HTMLDetailsElement {
    const found = card(name).querySelector<HTMLDetailsElement>('details.lim');
    if (!found) throw new Error(`No limits of ${name}`);
    return found;
  }

  const summary = (name: string) =>
    limits(name).querySelector('summary')?.textContent?.replace(/\s+/g, ' ').trim();

  function lines(name: string, title: string): string[] {
    return [...list(name, title).querySelectorAll('app-edit-line')].map(
      (line) => line.querySelector('[line]')?.textContent?.replace(/\s+/g, ' ').trim() ?? '',
    );
  }

  function button(text: string, within: ParentNode = element): HTMLButtonElement {
    const found = [...within.querySelectorAll<HTMLButtonElement>('button')].find(
      (b) => b.textContent?.trim() === text,
    );
    if (!found) throw new Error(`No button ${text}`);
    return found;
  }

  async function click(target: HTMLElement): Promise<void> {
    target.click();
    await fixture.whenStable();
  }

  async function openLine(name: string, title: string, text: string): Promise<void> {
    const line = [...list(name, title).querySelectorAll<HTMLElement>('app-edit-line')].find((l) =>
      l.querySelector('[line]')?.textContent?.includes(text),
    );
    await click(line!.querySelector<HTMLButtonElement>('button.line')!);
  }

  function tool(label: string): HTMLButtonElement {
    const found = element.querySelector<HTMLButtonElement>(
      `app-icon-button button[aria-label="${label}"]`,
    );
    if (!found) throw new Error(`No button ${label}`);
    return found;
  }

  function dialog(): HTMLDialogElement {
    const found = element.querySelector('dialog');
    if (!found) throw new Error('No dialog');
    return found;
  }

  function option(text: string): HTMLButtonElement {
    const found = [...dialog().querySelectorAll<HTMLButtonElement>('[role=option]')].find((item) =>
      item.textContent?.replace(/\s+/g, ' ').trim().startsWith(text),
    );
    if (!found) throw new Error(`No option ${text}`);
    return found;
  }

  /** Types into the search of the dialog and answers the search the page sends. */
  async function search(text: string, found: PlaceSearch): Promise<void> {
    const input = dialog().querySelector<HTMLInputElement>('input[type=search]')!;
    input.value = text;
    input.dispatchEvent(new Event('input'));
    await new Promise((resolve) => setTimeout(resolve));
    TestBed.tick();
    http.expectOne((r) => r.url === '/api/places/search').flush(found);
    await fixture.whenStable();
  }

  async function pickFromCatalog(): Promise<TestRequest> {
    await click(card('jobs.ch').querySelector<HTMLButtonElement>('[data-add="jobsch:locations"]')!);
    await search('Mägen', { known: [], found: [MAGENWIL], more: 0 });
    await click(option('Mägenwil'));
    return http.expectOne({ method: 'POST', url: '/api/places' });
  }

  async function answerStored(post: TestRequest): Promise<void> {
    post.flush(place('magenwil', 'Mägenwil', { parentId: 'ag' }));
    await new Promise((resolve) => setTimeout(resolve));
    TestBed.tick();
    http.expectOne('/api/places').flush({
      places: [...TREE, { ...TREE[TREE.length - 1], place: place('magenwil', 'Mägenwil') }],
    });
    await settle();
  }

  async function type(text: string): Promise<void> {
    const input = element.querySelector<HTMLInputElement>('.edit input')!;
    input.value = text;
    input.dispatchEvent(new Event('input'));
    await fixture.whenStable();
  }

  async function press(key: string): Promise<void> {
    (document.activeElement ?? element).dispatchEvent(
      new KeyboardEvent('keydown', { key, bubbles: true }),
    );
    await fixture.whenStable();
  }

  const foot = (name: string) =>
    card(name).querySelector('.foot')?.textContent?.replace(/\s+/g, ' ').trim();

  afterEach(() => {
    document.documentElement.setAttribute('lang', 'en');
    element.remove();
    http.match('/api/pipeline');
    http.verify();
  });

  it('opens the limits of the source a link points at, with the focus on its name', async () => {
    await open();
    fixture.componentRef.setInput('card', 'linkedin');
    await settle();

    expect(limits('LinkedIn').open).toBe(true);
    expect(limits('jobs.ch').open).toBe(false);
    expect(document.activeElement?.getAttribute('data-title')).toBe('linkedin');
  });

  it('reads each source as a card with its lists, limits and what a run takes', async () => {
    await open();

    expect(lines('jobs.ch', 'Keywords')).toEqual(['java', 'spring boot']);
    expect(lines('jobs.ch', 'Locations')).toEqual([]);
    expect(lines('LinkedIn', 'Locations')).toEqual([
      'Switzerland',
      'Zürich',
      'Basel: no place set',
      'Genf: no place set',
    ]);
    const hinted = [...list('LinkedIn', 'Locations').querySelectorAll('[line] [aria-description]')];
    expect(hinted.map((span) => [span.textContent, span.getAttribute('aria-description')])).toEqual(
      [['Zürich', 'The site gets “Zurich”']],
    );
    expect(lines('LinkedIn', 'Limits')).toEqual([
      'Pages per search 4',
      'Texts per run 100',
      'Pause between requests 1 s',
      'Minimum time between runs 6 h',
      'Requests a day 400',
    ]);
    expect(foot('jobs.ch')).toContain('2 searches · up to 60 pages a run');
    expect(card('jobs.ch').querySelector('.reach')?.getAttribute('aria-description')).toBe(
      '2 keywords, no location · 30 pages a search',
    );
    expect(foot('jobs.ch')).toContain('Requests today 212 / 400');
    expect(foot('jobs.ch')).not.toContain('Next run');
    expect(foot('LinkedIn')).toContain('4 searches · up to 16 pages a run');
    expect(foot('LinkedIn')).toContain('blocked 2× in a row');
    expect(foot('jobs.ch')).not.toContain('blocked');
    expect(card('LinkedIn').querySelector('app-pill')).toBeNull();
    expect(element.querySelector('.edit')).toBeNull();
  });

  it('prints nothing about searches for a source without keywords', async () => {
    await open([{ ...JOBSCH, keywords: [] }]);

    expect(card('jobs.ch').querySelector('.reach')).toBeNull();
    expect(foot('jobs.ch')).toContain('Requests today 212 / 400');
  });

  it('reads in Russian when the interface is Russian', async () => {
    await open();

    await TestBed.inject(I18n).use('ru');
    await fixture.whenStable();

    expect(element.querySelector('h2')?.textContent).toBe('Источники');
    expect(lines('jobs.ch', 'Ключевые слова')).toEqual(['java', 'spring boot']);
    expect(lines('LinkedIn', 'Места')).toContain('Basel: место не задано');
    expect(lines('LinkedIn', 'Limits')).toEqual([
      'Страниц на поиск 4',
      'Текстов за запуск 100',
      'Пауза между запросами 1 с',
      'Минимум между запусками 6 ч',
      'Запросов в день 400',
    ]);
    expect(foot('jobs.ch')).toContain('2 поиска · до 60 страниц за запуск');
  });

  it('shows the limits as one line under the lists that opens into the five', async () => {
    await open();

    expect(summary('LinkedIn')).toBe('More');
    expect(limits('LinkedIn').open).toBe(false);
    expect(card('LinkedIn').querySelector('.lists details')).toBeNull();

    await click(limits('LinkedIn').querySelector('summary')!);

    expect(limits('LinkedIn').open).toBe(true);
    expect(limits('jobs.ch').open).toBe(false);
  });

  it('marks a changed limit in its one line', async () => {
    await open();
    await openLine('LinkedIn', 'Limits', 'Pages per search');
    await type('9');
    await click(button('Done'));

    expect(limits('LinkedIn').querySelector('summary .ch')?.textContent?.trim()).toBe(
      '9 pages a search (changed)',
    );
    expect(limits('LinkedIn').querySelectorAll('summary .ch')).toHaveLength(1);
  });

  it('says why the places cannot be read instead of calling every location not linked', async () => {
    TestBed.configureTestingModule({ providers: [provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(SourcesPage);
    element = fixture.nativeElement;
    TestBed.tick();
    http.expectOne('/api/sources').flush([LINKEDIN]);
    http.expectOne('/api/places').flush(null, { status: 503, statusText: 'Service Unavailable' });
    answerModels();
    await settle();

    expect(element.querySelector('[role=alert]')).not.toBeNull();
    expect(element.querySelector('.nolink')).toBeNull();
  });

  it('shows a source without an adapter read only, its switch off and disabled', async () => {
    await open();
    const swiss = card('swissdevjobs');

    expect(swiss.querySelector('app-pill')).toBeNull();
    const toggle = swiss.querySelector<HTMLInputElement>('input[role="switch"]')!;
    expect([toggle.checked, toggle.disabled]).toEqual([false, true]);
    expect(swiss.querySelector('button.line')).toBeNull();
    expect(swiss.querySelector('app-icon-button')).toBeNull();
    expect(swiss.querySelector('.add')).toBeNull();
    expect(foot('swissdevjobs')).toBe('');
    expect(swiss.querySelector('.skipped .text')?.textContent).toBe(
      'Skipped: this server has no adapter for swissdevjobs.',
    );
  });

  it('edits a keyword in place by its pencil; Done keeps it, Save appears on that card only', async () => {
    await open();
    await click(tool('Change keyword spring boot'));
    expect(document.activeElement?.tagName).toBe('INPUT');

    await type('kotlin');
    await click(button('Done'));

    expect(lines('jobs.ch', 'Keywords')[1]).toBe('kotlin');
    expect(list('jobs.ch', 'Keywords').querySelector('.tag .word')?.textContent).toBe('changed');
    expect(() => button('Save', card('jobs.ch'))).not.toThrow();
    expect(() => button('Save', card('LinkedIn'))).toThrow();
  });

  it('cancels the change on Esc', async () => {
    await open();
    await openLine('LinkedIn', 'Limits', 'Pages per search');
    await type('9');
    await press('Escape');

    expect(lines('LinkedIn', 'Limits')[0]).toBe('Pages per search 4');
    expect(() => button('Save', card('LinkedIn'))).toThrow();
  });

  it('adds a location chosen among the places, and the server names it', async () => {
    await open();
    await click(card('jobs.ch').querySelector<HTMLButtonElement>('[data-add="jobsch:locations"]')!);
    expect(dialog().querySelector('h2')?.textContent).toContain('Add a location to jobs.ch');

    await click(option('Bern'));
    await click(button('Save', card('jobs.ch')));

    expect(element.querySelector('dialog')).toBeNull();
    expect(http.expectOne('/api/sources/jobsch').request.body.locations).toEqual([
      { placeId: 'bern' },
    ]);
  });

  it('shows a location just added as new and counts it', async () => {
    await open();
    await click(card('jobs.ch').querySelector<HTMLButtonElement>('[data-add="jobsch:locations"]')!);

    await click(option('Bern'));

    expect(lines('jobs.ch', 'Locations')).toEqual(['Bern']);
    expect(list('jobs.ch', 'Locations').querySelector('.tag .word')?.textContent).toBe('new');
    expect(foot('jobs.ch')).toContain('2 searches · up to 60 pages a run');
  });

  it('moves a location to another place by its pencil', async () => {
    await open();
    await click(tool('Change location Genf'));

    await click(option('Bern'));
    await click(button('Save', card('LinkedIn')));

    expect(lines('LinkedIn', 'Locations')[3]).toBe('Bern');
    expect(http.expectOne('/api/sources/linkedin').request.body.locations).toEqual([
      { query: 'Switzerland', placeId: 'ch' },
      { query: 'Zurich', placeId: 'zurich' },
      { query: 'Basel', placeId: null },
      { placeId: 'bern' },
    ]);
  });

  it('stores a place the server knows and chooses it', async () => {
    await open();

    const post = await pickFromCatalog();
    expect(post.request.body).toEqual({ path: MAGENWIL.path });
    await answerStored(post);

    expect(element.querySelector('dialog')).toBeNull();
    expect(lines('jobs.ch', 'Locations')).toEqual(['Mägenwil']);
  });

  it('keeps a stored place when its refused location is discarded', async () => {
    await open();
    await answerStored(await pickFromCatalog());
    await click(button('Save', card('jobs.ch')));
    flushProblem(
      http.expectOne('/api/sources/jobsch'),
      400,
      "jobs.ch does not search in 'Mägenwil'",
    );
    await settle();
    expect(card('jobs.ch').querySelector('.msg')?.textContent).toContain('does not search');

    await click(button('Discard', card('jobs.ch')));
    await settle();

    expect(lines('jobs.ch', 'Locations')).toEqual([]);
    http.expectNone({ method: 'DELETE' });
  });

  it('shows in the dialog why a place was not stored', async () => {
    await open();

    flushProblem(await pickFromCatalog(), 400, 'No region CH-AG');
    await settle();

    expect(dialog().textContent).toContain('No region CH-AG');
    expect(lines('jobs.ch', 'Locations')).toEqual([]);
  });

  it('removes a location with its bin and takes it back with Undo', async () => {
    await open();

    await click(tool('Remove location Basel'));

    expect(list('LinkedIn', 'Locations').querySelector('.tag .word')?.textContent).toBe('removed');
    await click(button('Undo', card('LinkedIn')));
    expect(() => button('Save', card('LinkedIn'))).toThrow();
  });

  it('removes a saved keyword with its bin, with Undo until the save', async () => {
    await open();
    await click(tool('Remove keyword java'));

    expect(list('jobs.ch', 'Keywords').querySelector('.tag .word')?.textContent).toBe('removed');
    await click(button('Undo', card('jobs.ch')));
    expect(() => button('Save', card('jobs.ch'))).toThrow();
  });

  describe('a source without keywords', () => {
    const SENTENCE = 'Without keywords a collection finds nothing new on this site.';
    const WORDLESS = { ...JOBSCH, keywords: [] };

    const sentence = (name: string) => card(name).querySelector<HTMLElement>('.no-words');

    const addButton = (name: string) =>
      card(name).querySelector<HTMLButtonElement>('[data-add$=":keywords"]')!;

    const switchOf = (name: string) =>
      card(name).querySelector<HTMLInputElement>('input[role="switch"]')!;

    it('warns at the keywords list while the source is on, with no second button', async () => {
      await open([WORDLESS]);

      const warning = list('jobs.ch', 'Keywords').querySelector<HTMLElement>('app-load-problem');
      expect(warning?.textContent).toContain(SENTENCE);
      expect(warning?.querySelector('app-status-icon')?.textContent).toContain('Needs attention');
      expect(warning?.querySelector('button')).toBeNull();
      expect(warning?.querySelector('[role="alert"]')).toBeNull();
      expect(addButton('jobs.ch').getAttribute('aria-describedby')).toBe(warning?.id);
    });

    it('notes it quietly while the source is off, and warns once it is switched on', async () => {
      await open([{ ...WORDLESS, enabled: false }]);

      expect(sentence('jobs.ch')?.tagName).toBe('P');
      expect(sentence('jobs.ch')?.textContent?.trim()).toBe(SENTENCE);

      await click(switchOf('jobs.ch'));

      expect(sentence('jobs.ch')?.tagName).toBe('APP-LOAD-PROBLEM');
    });

    it('keeps the sentence until the first keyword and brings it back without the last', async () => {
      await open([WORDLESS]);

      await click(addButton('jobs.ch'));
      expect(sentence('jobs.ch')).not.toBeNull();

      await type('kotlin');
      expect(sentence('jobs.ch')).toBeNull();
      expect(addButton('jobs.ch').hasAttribute('aria-describedby')).toBe(false);

      await click(button('Done'));
      await click(tool('Remove keyword kotlin'));
      expect(sentence('jobs.ch')).not.toBeNull();
    });

    it('brings it back when the last keyword of a source is removed', async () => {
      await open([{ ...JOBSCH, keywords: ['java'] }]);
      expect(sentence('jobs.ch')).toBeNull();

      await click(tool('Remove keyword java'));

      expect(sentence('jobs.ch')?.textContent).toContain(SENTENCE);
    });

    it('says nothing on a source without an adapter or with keywords', async () => {
      await open([JOBSCH, { ...SWISSDEVJOBS, keywords: [] }]);

      expect(element.querySelector('.no-words')).toBeNull();
      expect(element.querySelector('[aria-describedby$="-no-words"]')).toBeNull();
    });

    it('saves it switched on and says it has nothing to search for', async () => {
      await open([{ ...WORDLESS, enabled: false }]);
      await click(switchOf('jobs.ch'));

      await click(button('Save', card('jobs.ch')));
      http.expectOne('/api/sources/jobsch').flush({ ...WORDLESS, version: 5 });
      await settle();

      expect(card('jobs.ch').querySelector('.msg')?.textContent).toBe(
        'Saved. jobs.ch is on, but has nothing to search for.',
      );
    });

    it.each([
      ['ru', 'Без ключевых слов сбор не найдёт на этом сайте ничего нового.'],
      ['de', 'Ohne Stichwörter findet eine Sammlung auf dieser Seite nichts Neues.'],
    ] as const)('says it in %s', async (language, words) => {
      await open([WORDLESS]);

      await TestBed.inject(I18n).use(language);
      await fixture.whenStable();

      expect(sentence('jobs.ch')?.textContent).toContain(words);
    });
  });

  describe('card check', () => {
    const check = (name: string) =>
      card(name).querySelector<HTMLInputElement>('.check input[role="switch"]')!;

    it('saves the switch of one source and shows it as stored', async () => {
      await open();

      check('jobs.ch').click();
      await settle();
      button('Save', card('jobs.ch')).click();
      const put = http.expectOne('/api/sources/jobsch');
      expect(put.request.body.cardCheck).toBe(true);
      put.flush({ ...JOBSCH, cardCheck: true, version: 5 });
      await settle();

      expect(check('jobs.ch').checked).toBe(true);
      expect(card('jobs.ch').querySelector('.foot button.primary')).toBeNull();
    });

    it.each([
      [
        'the task is off',
        { plan: withTasks(BALANCED, offChoice('card_check')) },
        '“Card check” is off, so no cards are checked.',
      ],
      [
        'no key is stored',
        { options: withProvider(NO_PROVIDER_KEY) },
        'No cards are checked: there is no working Anthropic API key.',
      ],
      [
        'the provider dropped the model',
        { options: withProvider({ models: [] }), plan: withTasks(BALANCED, GONE_MODEL) },
        'No cards are checked: Anthropic does not offer the model of “Card check”.',
      ],
    ])('says that no card is checked when %s', async (_, models, sentence) => {
      await open(undefined, undefined, models);

      expect(card('jobs.ch').querySelector('.check')?.textContent).toContain(sentence);
      expect(card('jobs.ch').querySelector('.check a')?.getAttribute('href')).toBe('/settings/ai');
      expect(check('jobs.ch').disabled).toBe(false);
    });

    it('is left out when the models do not load, and comes with a retry', async () => {
      TestBed.configureTestingModule({
        providers: [provideRouter([]), provideHttpClientTesting()],
      });
      http = TestBed.inject(HttpTestingController);
      fixture = TestBed.createComponent(SourcesPage);
      element = fixture.nativeElement;
      document.body.appendChild(element);
      TestBed.tick();
      http.expectOne('/api/sources').flush([JOBSCH]);
      http.expectOne('/api/places').flush(PLACES);
      flushProblem(http.expectOne('/api/model/plan'), 404, 'Mongo is down');
      http.expectOne('/api/model/options').flush(OPTIONS);
      await settle();

      expect(element.querySelector('app-load-problem')?.textContent).toContain('Mongo is down');
      expect(card('jobs.ch').querySelector('.check')).toBeNull();

      button('Retry').click();
      TestBed.tick();
      http.expectOne('/api/model/plan').flush(BALANCED);
      http.expectOne('/api/model/options').flush(OPTIONS);
      await settle();

      expect(element.querySelector('app-load-problem')).toBeNull();
      expect(check('jobs.ch').disabled).toBe(false);
    });
  });

  it('saves the switch and the lists of one source with its version and says so', async () => {
    await open();
    await click(card('LinkedIn').querySelector<HTMLInputElement>('input[role="switch"]')!);
    await click(tool('Remove location Basel'));
    await click(button('Save', card('LinkedIn')));

    const put = http.expectOne('/api/sources/linkedin');
    expect(put.request.method).toBe('PUT');
    expect(put.request.body).toEqual({
      enabled: true,
      cardCheck: false,
      keywords: ['Java'],
      locations: [
        { query: 'Switzerland', placeId: 'ch' },
        { query: 'Zurich', placeId: 'zurich' },
        { query: 'Genf', placeId: 'gone' },
      ],
      limits: LINKEDIN.limits,
      version: 1,
    });
    put.flush({
      ...LINKEDIN,
      enabled: true,
      locations: [{ query: 'Switzerland', placeId: 'ch' }],
      version: 2,
    });
    await settle();

    expect(card('LinkedIn').querySelector('.msg')?.textContent).toBe(
      'Saved. The next collection reads LinkedIn.',
    );
    expect(card('LinkedIn').querySelector<HTMLInputElement>('input[role="switch"]')?.checked).toBe(
      true,
    );
    expect(lines('LinkedIn', 'Locations')).toEqual(['Switzerland']);
    expect(() => button('Save', card('LinkedIn'))).toThrow();
    expect(document.activeElement).toBe(card('LinkedIn').querySelector('.msg'));
  });

  it('leaves the focus on the name of the source after Discard', async () => {
    await open();
    await click(card('LinkedIn').querySelector<HTMLInputElement>('input[role="switch"]')!);

    await click(button('Discard', card('LinkedIn')));

    expect(document.activeElement).toBe(card('LinkedIn').querySelector('h3'));
  });

  it('keeps the draft of another source when one saves', async () => {
    await open();
    await click(tool('Change keyword java'));
    await type('kotlin');
    await click(button('Done'));
    await click(card('LinkedIn').querySelector<HTMLInputElement>('input[role="switch"]')!);
    await click(button('Save', card('LinkedIn')));
    http.expectOne('/api/sources/linkedin').flush({ ...LINKEDIN, enabled: true, version: 2 });
    await settle();

    expect(lines('jobs.ch', 'Keywords')[0]).toBe('kotlin');
  });

  describe('a save refused as stale', () => {
    const THEIRS: SourceConfig = { ...JOBSCH, keywords: ['java', 'kotlin'], version: 5 };
    const line = () => card('jobs.ch').querySelector<HTMLElement>('app-save-conflict')!;

    async function refused(): Promise<void> {
      await open();
      await click(tool('Change keyword spring boot'));
      await type('quarkus');
      await click(button('Save', card('jobs.ch')));
      flushProblem(http.expectOne('/api/sources/jobsch'), 409, 'Source config jobsch changed');
      await settle();
    }

    it('keeps the typed keyword and shows the server text in the focused line', async () => {
      await refused();

      expect(lines('jobs.ch', 'Keywords')).toEqual(['java', 'quarkus']);
      expect(line().querySelector('.text')?.textContent).toBe('Source config jobsch changed');
      expect(document.activeElement).toBe(line());
      expect(button('Save', card('jobs.ch')).disabled).toBe(true);
    });

    it('puts the typed keyword on top of the stored source, and saves over its version', async () => {
      await refused();

      await click(line().querySelector('button')!);
      http.expectOne('/api/sources').flush([THEIRS, LINKEDIN]);
      await settle();

      expect(lines('jobs.ch', 'Keywords')).toEqual(['java', 'kotlin', 'quarkus']);
      expect(line()).toBeNull();
      expect(document.activeElement).toBe(card('jobs.ch').querySelector('.msg'));
      await click(button('Save', card('jobs.ch')));
      const put = http.expectOne('/api/sources/jobsch');
      expect([put.request.body.keywords, put.request.body.version]).toEqual([
        ['java', 'kotlin', 'quarkus'],
        5,
      ]);
      put.flush({ ...THEIRS, keywords: put.request.body.keywords, version: 6 });
      await settle();
      expect(card('jobs.ch').querySelector('app-source-card .actions')).toBeNull();
    });

    it('asks to reset with the stored numbers while the typed draft is older', async () => {
      await refused();

      await click(element.querySelector('button[aria-label="Reset limits of jobs.ch"]')!);
      http.expectOne('/api/sources').flush([{ ...THEIRS, requestsToday: 7 }, LINKEDIN]);
      await new Promise((resolve) => setTimeout(resolve));
      await fixture.whenStable();

      expect(TestBed.inject(Confirmation).question()?.text).toContain('from 7 to 0');
      expect(lines('jobs.ch', 'Keywords')).toEqual(['java', 'quarkus']);
      TestBed.inject(Confirmation).answer(false);
      await settle();
    });

    it('removes a source that lost its adapter with the version stored now', async () => {
      await refused();
      await click(element.querySelector('button[aria-label="Reset limits of jobs.ch"]')!);
      const gone = { ...THEIRS, adapter: false, requestsToday: 7 };
      http.expectOne('/api/sources').flush([gone, LINKEDIN]);
      await new Promise((resolve) => setTimeout(resolve));
      await fixture.whenStable();
      TestBed.inject(Confirmation).answer(false);
      await settle();

      await click(button('Remove source', card('jobs.ch')));
      TestBed.inject(Confirmation).answer(true);
      await new Promise((resolve) => setTimeout(resolve));

      const request = http.expectOne((r) => r.method === 'DELETE');
      expect(request.request.urlWithParams).toContain('version=5');
      request.flush(null);
      await settle();
    });

    it('reads the stored source on Discard', async () => {
      await refused();

      await click(button('Discard', card('jobs.ch')));
      http.expectOne('/api/sources').flush([THEIRS, LINKEDIN]);
      await settle();

      expect(lines('jobs.ch', 'Keywords')).toEqual(['java', 'kotlin']);
      expect(line()).toBeNull();
      expect(document.activeElement).toBe(card('jobs.ch').querySelector('h3'));
    });
  });

  it('shows the error of a refused save and keeps the draft', async () => {
    await open();
    await click(tool('Change keyword spring boot'));
    await type('Java');
    await click(button('Done'));
    await click(button('Save', card('jobs.ch')));
    flushProblem(
      http.expectOne('/api/sources/jobsch'),
      400,
      "Invalid source config: keywords has 'Java' twice",
    );
    await settle();

    expect(card('jobs.ch').querySelector('.msg')?.textContent).toContain('twice');
    expect(document.activeElement).toBe(card('jobs.ch').querySelector('.msg'));
    expect(lines('jobs.ch', 'Keywords')[1]).toBe('Java');
  });

  it('names the search page a block refused instead of the count', async () => {
    await open([{ ...LINKEDIN, blockedSearchPage: 2, nextRunAt: FAR_COOLDOWN_UNTIL }]);

    expect(foot('LinkedIn')).toContain(`blocked on page 2 · retry ${local(FAR_COOLDOWN_UNTIL)}`);
    expect(foot('LinkedIn')).not.toContain('in a row');
  });

  describe('removing a source without an adapter', () => {
    const removeButton = () => button('Remove source', card('swissdevjobs'));
    const cards = () =>
      [...element.querySelectorAll('section[aria-label]')].map((s) => s.getAttribute('aria-label'));
    const removedLine = () => element.querySelector<HTMLElement>('[data-removed]');
    const refusal = () => card('swissdevjobs').querySelector('.msg')?.textContent;

    async function confirmRemove(): Promise<TestRequest> {
      await click(removeButton());
      TestBed.inject(Confirmation).answer(true);
      await new Promise((resolve) => setTimeout(resolve));
      return http.expectOne((r) => r.method === 'DELETE' && r.url === '/api/sources/swissdevjobs');
    }

    async function changeKeywordOfJobsch(): Promise<void> {
      await click(tool('Change keyword java'));
      await type('kotlin');
      await click(button('Done'));
    }

    it('asks first and sends nothing on Cancel', async () => {
      await open();
      const confirmation = TestBed.inject(Confirmation);

      await click(removeButton());
      expect(confirmation.question()).toEqual({
        title: 'Remove swissdevjobs?',
        text: 'Its settings are forgotten. The vacancies and runs it has already brought stay.',
        confirm: 'Remove source',
      });
      confirmation.answer(false);
      await settle();

      expect(cards()).toEqual(['jobs.ch', 'LinkedIn', 'swissdevjobs']);
    });

    it('sends the version read, drops the card and says so, the other drafts kept', async () => {
      await open([JOBSCH, { ...SWISSDEVJOBS, version: 3 }]);
      await changeKeywordOfJobsch();
      await click(tool('Remove keyword spring boot'));

      const request = await confirmRemove();
      expect(request.request.params.get('version')).toBe('3');
      request.flush(null, { status: 204, statusText: 'No Content' });
      await settle();

      expect(cards()).toEqual(['jobs.ch']);
      expect(removedLine()?.textContent).toBe('swissdevjobs is removed from the sources.');
      expect(document.activeElement).toBe(removedLine());
      expect(lines('jobs.ch', 'Keywords')[0]).toBe('kotlin');
    });

    it('asks and sends once while a removal runs', async () => {
      await open();
      const request = await confirmRemove();

      await click(removeButton());

      expect(TestBed.inject(Confirmation).question()).toBeNull();
      request.flush(null, { status: 204, statusText: 'No Content' });
      await settle();
    });

    it('shows the line of a 409, reads that source alone and sends its new version next', async () => {
      await open();
      await changeKeywordOfJobsch();

      flushProblem(await confirmRemove(), 409, 'Source config swissdevjobs changed');
      await new Promise((resolve) => setTimeout(resolve));
      http
        .expectOne('/api/sources')
        .flush([
          { ...JOBSCH, keywords: ['scala'], version: 5 },
          LINKEDIN,
          { ...SWISSDEVJOBS, version: 7 },
        ]);
      await settle();

      expect(refusal()).toBe('Source config swissdevjobs changed');
      expect(cards()).toEqual(['jobs.ch', 'LinkedIn', 'swissdevjobs']);
      expect(lines('jobs.ch', 'Keywords')[0]).toBe('kotlin');
      expect(removedLine()).toBeNull();
      const next = await confirmRemove();
      expect(next.request.params.get('version')).toBe('7');
      next.flush(null, { status: 204, statusText: 'No Content' });
      await settle();
    });

    it('keeps the line of the refusal when the sources cannot be read again', async () => {
      await open();

      flushProblem(await confirmRemove(), 409, "Source 'swissdevjobs' has an adapter");
      await new Promise((resolve) => setTimeout(resolve));
      http.expectOne('/api/sources').flush(null, { status: 503, statusText: 'Down' });
      await settle();

      expect(refusal()).toBe("Source 'swissdevjobs' has an adapter");
      expect(cards()).toEqual(['jobs.ch', 'LinkedIn', 'swissdevjobs']);
    });

    it('shows the line of a 404', async () => {
      await open();

      flushProblem(await confirmRemove(), 404, "Unknown source 'swissdevjobs'");
      await settle();

      expect(refusal()).toBe("Unknown source 'swissdevjobs'");
      expect(removedLine()).toBeNull();
    });
  });

  describe('resetting the limits', () => {
    const resetOf = (name: string) =>
      element.querySelector<HTMLButtonElement>(`button[aria-label="Reset limits of ${name}"]`);

    const LINKEDIN_COOLING = { ...LINKEDIN, requestsToday: 3 };
    const FRESH = [JOBSCH, LINKEDIN_COOLING, SWISSDEVJOBS];

    async function clickReset(name: string, fresh: SourceConfig[]): Promise<void> {
      resetOf(name)!.click();
      http.expectOne({ method: 'GET', url: '/api/sources' }).flush(fresh);
      await new Promise((resolve) => setTimeout(resolve));
      await fixture.whenStable();
    }

    async function askReset(name: string, fresh = FRESH): Promise<Confirmation> {
      const confirmation = TestBed.inject(Confirmation);
      await clickReset(name, fresh);
      return confirmation;
    }

    async function confirmReset(name: string): Promise<void> {
      (await askReset(name)).answer(true);
      await new Promise((resolve) => setTimeout(resolve));
    }

    const focused = () => document.activeElement?.getAttribute('aria-label');

    const message = (name: string) => card(name).querySelector('.msg')?.textContent;

    it('has a button on a source with an adapter only', async () => {
      await open();

      expect(resetOf('jobs.ch')?.textContent?.trim()).toBe('');
      expect(tipOf(resetOf('jobs.ch')!)).toBe('Reset limits');
      expect(resetOf('jobs.ch')?.querySelector('svg.i[aria-hidden="true"]')).not.toBeNull();
      expect(resetOf('LinkedIn')).not.toBeNull();
      expect(resetOf('swissdevjobs')).toBeNull();
    });

    it('asks with the numbers of the source', async () => {
      await open();

      expect((await askReset('jobs.ch')).question()).toEqual({
        title: 'Reset the limits of jobs.ch?',
        text: 'Requests today go back from 212 to 0 of 400, and the next run no longer waits for the 1 h between runs.',
        confirm: 'Reset limits',
      });
    });

    it('says that a cooldown after blocks ends', async () => {
      await open();

      expect((await askReset('LinkedIn')).question()?.text).toBe(
        `Requests today go back from 3 to 0 of 400, and the next run no longer waits for the 6 h between runs, and the cooldown after blocks until ${local(COOLDOWN_UNTIL)} ends.`,
      );
    });

    it('asks when no requests were sent today but a cooldown still runs', async () => {
      await open();

      expect(
        (
          await askReset('LinkedIn', [
            JOBSCH,
            { ...LINKEDIN, requestsToday: 0, nextRunAt: FAR_COOLDOWN_UNTIL },
          ])
        ).question()?.text,
      ).toBe(
        `Requests today go back from 0 to 0 of 400, and the next run no longer waits for the 6 h between runs, and the cooldown after blocks until ${local(FAR_COOLDOWN_UNTIL)} ends.`,
      );
    });

    it('sends nothing on Cancel', async () => {
      await open();
      (await askReset('jobs.ch')).answer(false);
      await settle();

      http.expectNone('/api/sources/jobsch/reset-limits');
      expect(message('jobs.ch')).toBeUndefined();
    });

    it('shows the new numbers and the time of the reset and says so', async () => {
      await open();
      await confirmReset('jobs.ch');
      const post = http.expectOne('/api/sources/jobsch/reset-limits');
      expect(post.request.method).toBe('POST');
      post.flush({ ...JOBSCH, requestsToday: 0, limitsResetAt: RESET_AT });
      await new Promise((resolve) => setTimeout(resolve));
      TestBed.tick();
      http.expectOne('/api/pipeline').flush(null, { status: 503, statusText: 'Down' });
      await settle();

      expect(foot('jobs.ch')).not.toContain('Requests today');
      expect(foot('jobs.ch')).toContain(`Limits reset ${local(RESET_AT)}`);
      expect(message('jobs.ch')).toBe(
        'Limits reset. jobs.ch may send 400 requests today and run now.',
      );
    });

    it('says that a cooling down source may run now', async () => {
      await open();
      await confirmReset('LinkedIn');
      http
        .expectOne('/api/sources/linkedin/reset-limits')
        .flush({ ...LINKEDIN_COOLING, requestsToday: 0, limitsResetAt: RESET_AT });
      await settle();

      expect(message('LinkedIn')).toBe(
        'Limits reset. LinkedIn may send 400 requests today and run now.',
      );
    });

    it('keeps an edit in the draft', async () => {
      await open();
      await click(tool('Change keyword java'));
      await type('kotlin');
      await click(button('Done'));
      await confirmReset('jobs.ch');
      http
        .expectOne('/api/sources/jobsch/reset-limits')
        .flush({ ...JOBSCH, requestsToday: 0, limitsResetAt: RESET_AT });
      await settle();

      expect(lines('jobs.ch', 'Keywords')[0]).toBe('kotlin');
      expect(list('jobs.ch', 'Keywords').querySelector('app-edit-line')?.textContent).toContain(
        'changed',
      );
      expect(foot('jobs.ch')).not.toContain('Requests today');
      expect(button('Save', card('jobs.ch'))).toBeTruthy();
    });

    it('says to wait for a running collection', async () => {
      await open();
      await confirmReset('jobs.ch');
      flushProblem(
        http.expectOne('/api/sources/jobsch/reset-limits'),
        409,
        'A collection is running',
      );
      await settle();

      http
        .expectOne({ method: 'GET', url: '/api/sources' })
        .flush([{ ...JOBSCH, requestsToday: 230, nextRunAt: FAR_COOLDOWN_UNTIL }, LINKEDIN]);
      await settle();

      expect(message('jobs.ch')).toBe(
        'A collection is running. Reset the limits of jobs.ch when it ends.',
      );
      expect(foot('jobs.ch')).toContain('Requests today 230 / 400');
      expect(foot('jobs.ch')).toContain(`Next run allowed: ${local(FAR_COOLDOWN_UNTIL)}`);
      expect(focused()).toBe('Reset limits of jobs.ch');
    });

    it('asks with the numbers the server has now', async () => {
      await open();

      expect((await askReset('jobs.ch', [{ ...JOBSCH, requestsToday: 10 }])).question()?.text).toBe(
        'Requests today go back from 10 to 0 of 400, and the next run no longer waits for the 1 h between runs.',
      );
      expect(foot('jobs.ch')).toContain('Requests today 10 / 400');
    });

    it('asks nothing and sends nothing when there is nothing to reset', async () => {
      await open();
      const confirmation = TestBed.inject(Confirmation);
      await clickReset('jobs.ch', [{ ...JOBSCH, requestsToday: 0 }]);
      await settle();

      expect(confirmation.question()).toBeNull();
      http.expectNone('/api/sources/jobsch/reset-limits');
      expect(message('jobs.ch')).toBe(
        'Nothing to reset: jobs.ch sent no requests today and may run now.',
      );
      expect(focused()).toBe('Reset limits of jobs.ch');
    });

    it('asks nothing when the sources cannot be read', async () => {
      await open();
      const confirmation = TestBed.inject(Confirmation);
      resetOf('jobs.ch')!.click();
      flushProblem(http.expectOne('/api/sources'), 404, 'Mongo is down');
      await settle();

      expect(confirmation.question()).toBeNull();
      expect(message('jobs.ch')).toBe('Mongo is down');
    });

    it('is busy while the sources are read', async () => {
      await open();
      resetOf('jobs.ch')!.click();
      await fixture.whenStable();

      expect(resetOf('jobs.ch')!.getAttribute('aria-disabled')).toBe('true');
      http.expectOne('/api/sources').flush(FRESH);
      await settle();
      expect(TestBed.inject(Confirmation).question()).not.toBeNull();
    });

    it('gives the focus back to the button after a reset', async () => {
      await open();
      await confirmReset('jobs.ch');
      http.expectOne('/api/sources/jobsch/reset-limits').flush(JOBSCH);
      await settle();

      expect(focused()).toBe('Reset limits of jobs.ch');
    });

    it('leaves the focus where the user took it while the reset runs', async () => {
      await open();
      await confirmReset('jobs.ch');
      TestBed.tick();
      const elsewhere = card('LinkedIn').querySelector<HTMLInputElement>('input[role="switch"]')!;

      elsewhere.focus();
      http.expectOne('/api/sources/jobsch/reset-limits').flush(JOBSCH);
      await settle();

      expect(document.activeElement).toBe(elsewhere);
    });

    it('shows the text of a refused reset', async () => {
      await open();
      await confirmReset('jobs.ch');
      flushProblem(
        http.expectOne('/api/sources/jobsch/reset-limits'),
        400,
        'Source jobsch has no adapter',
      );
      await settle();

      expect(message('jobs.ch')).toBe('Source jobsch has no adapter');
      expect(focused()).toBe('Reset limits of jobs.ch');
    });

    it('is busy while the reset runs, on its card only', async () => {
      await open();
      await confirmReset('jobs.ch');
      TestBed.tick();

      expect(resetOf('jobs.ch')!.getAttribute('aria-disabled')).toBe('true');
      expect(resetOf('LinkedIn')!.hasAttribute('aria-disabled')).toBe(false);
      http.expectOne('/api/sources/jobsch/reset-limits').flush(JOBSCH);
      await settle();
      expect(resetOf('jobs.ch')!.hasAttribute('aria-disabled')).toBe(false);
    });

    it('is busy while the card saves', async () => {
      await open();
      await click(card('jobs.ch').querySelector<HTMLInputElement>('input[role="switch"]')!);
      button('Save', card('jobs.ch')).click();
      TestBed.tick();

      expect(resetOf('jobs.ch')!.getAttribute('aria-disabled')).toBe('true');
      http.expectOne('/api/sources/jobsch').flush({ ...JOBSCH, version: 5 });
      await settle();
    });
  });

  describe('a repeated press', () => {
    const switchOf = (name: string) =>
      card(name).querySelector<HTMLInputElement>('input[role="switch"]')!;
    const resetOf = (name: string) => card(name).querySelector<HTMLButtonElement>('button.reset')!;
    const controls = (name: string) => [
      button('Save', card(name)),
      button('Discard', card(name)),
      switchOf(name),
      resetOf(name),
    ];
    const busy = (name: string) =>
      controls(name).map(
        (control) =>
          control.getAttribute('aria-disabled') === 'true' &&
          control.getAttribute('aria-busy') === 'true',
      );
    const ALL_BUSY = [true, true, true, true];
    const SAVED = {
      jobsch: { ...JOBSCH, enabled: !JOBSCH.enabled, version: 5 },
      linkedin: { ...LINKEDIN, enabled: true, version: 2 },
    };

    async function turn(): Promise<void> {
      await new Promise((resolve) => setTimeout(resolve));
      TestBed.tick();
    }

    function fail(request: TestRequest, status: number): void {
      if (status === 0) request.error(new ProgressEvent('error'));
      else if (status === 409) flushProblem(request, status, 'Refused');
      else request.flush(null, { status, statusText: 'Refused' });
    }

    async function saveBoth(): Promise<void> {
      await open();
      await click(switchOf('jobs.ch'));
      await click(switchOf('LinkedIn'));
      button('Save', card('jobs.ch')).click();
      button('Save', card('LinkedIn')).click();
      TestBed.tick();
    }

    it.each<[string, 'jobsch' | 'linkedin', string, 'jobsch' | 'linkedin']>([
      ['jobs.ch', 'jobsch', 'LinkedIn', 'linkedin'],
      ['LinkedIn', 'linkedin', 'jobs.ch', 'jobsch'],
    ])('keeps %s protected after the other card is answered', async (name, id, _, other) => {
      await saveBoth();
      const first = http.expectOne(`/api/sources/${other}`);
      const later = http.expectOne(`/api/sources/${id}`);
      first.flush(SAVED[other]);
      await turn();
      http
        .match('/api/pipeline')
        .forEach((read) => read.flush(null, { status: 503, statusText: '' }));
      const checked = switchOf(name).checked;

      controls(name).forEach((control) => control.click());
      await turn();

      expect(busy(name)).toEqual(ALL_BUSY);
      expect(switchOf(name).checked).toBe(checked);
      expect(switchOf(name).getAttribute('role')).toBe('switch');
      expect(TestBed.inject(Confirmation).question()).toBeNull();
      http.expectNone('/api/sources');
      http.expectNone(`/api/sources/${id}`);
      later.flush(SAVED[id]);
      await settle();
      expect(resetOf(name).hasAttribute('aria-disabled')).toBe(false);
    });

    it('sends one save, and again after a refusal, the typed keyword and the focus kept', async () => {
      await open();
      await click(tool('Change keyword spring boot'));
      await type('quarkus');
      await click(button('Done'));
      const save = () => button('Save', card('jobs.ch'));

      const request = await expectOneRequestPerPress({
        http,
        request: { url: '/api/sources/jobsch' },
        press: () => {
          save().focus();
          save().click();
        },
        settle: async () => {
          await settle();
          const reload = card('jobs.ch').querySelector<HTMLButtonElement>(
            'app-save-conflict button',
          );
          if (!reload) return;
          reload.click();
          http.expectOne('/api/sources').flush([JOBSCH, LINKEDIN, SWISSDEVJOBS]);
          await settle();
        },
      });
      TestBed.tick();

      expect(request.request.body.keywords).toEqual(['java', 'quarkus']);
      expect(document.activeElement).toBe(save());
      expect(save().getAttribute('aria-busy')).toBe('true');
      expect(save().textContent?.trim()).toBe('Save');
      request.flush({ ...JOBSCH, keywords: ['java', 'quarkus'], version: 5 });
      await settle();
    });

    it.each([409, 500, 0])(
      'sends one reset for two presses and takes a press again after %i',
      async (status) => {
        await open();
        resetOf('jobs.ch').focus();
        resetOf('jobs.ch').click();
        resetOf('jobs.ch').click();
        http.expectOne('/api/sources').flush([JOBSCH]);
        await turn();
        TestBed.inject(Confirmation).answer(true);
        await turn();

        resetOf('jobs.ch').click();
        const reset = http.expectOne('/api/sources/jobsch/reset-limits');
        http.expectNone('/api/sources');
        expect(resetOf('jobs.ch').getAttribute('aria-busy')).toBe('true');
        fail(reset, status);
        await turn();
        http.match('/api/sources').forEach((read) => read.flush([JOBSCH]));
        await settle();

        expect(resetOf('jobs.ch').hasAttribute('aria-disabled')).toBe(false);
        expect(document.activeElement).toBe(resetOf('jobs.ch'));
        resetOf('jobs.ch').click();
        http.expectOne('/api/sources').flush([{ ...JOBSCH, requestsToday: 0 }]);
        await settle();
      },
    );

    it.each([409, 500, 0])(
      'asks and sends one removal for two presses and takes a press again after %i',
      async (status) => {
        await open();
        const asked = vi.spyOn(TestBed.inject(Confirmation), 'ask').mockResolvedValue(true);
        const remove = () => button('Remove source', card('swissdevjobs'));
        const removal = (request: { method: string }) => request.method === 'DELETE';

        remove().click();
        remove().click();
        await turn();
        const refused = http.expectOne(removal);
        expect(remove().getAttribute('aria-busy')).toBe('true');
        fail(refused, status);
        await turn();
        http.match('/api/sources').forEach((read) => read.flush([SWISSDEVJOBS]));
        await settle();

        remove().click();
        await turn();
        http.expectOne(removal).flush(null, { status: 204, statusText: 'No Content' });
        await settle();
        expect(asked).toHaveBeenCalledTimes(2);
      },
    );

    it('stays busy after Discard until the refused source is read again', async () => {
      await open();
      await click(switchOf('jobs.ch'));
      button('Save', card('jobs.ch')).click();
      flushProblem(http.expectOne('/api/sources/jobsch'), 409, 'Source config jobsch changed');
      await settle();

      button('Discard', card('jobs.ch')).click();
      TestBed.tick();
      switchOf('jobs.ch').click();

      expect(switchOf('jobs.ch').getAttribute('aria-disabled')).toBe('true');
      expect(resetOf('jobs.ch').getAttribute('aria-disabled')).toBe('true');
      expect(() => button('Save', card('jobs.ch'))).toThrow();
      http.expectOne('/api/sources').flush([{ ...JOBSCH, version: 5 }, LINKEDIN]);
      await settle();
      expect(switchOf('jobs.ch').hasAttribute('aria-disabled')).toBe(false);
    });

    it('keeps a saved card when the read for another card is older than its save', async () => {
      await open();
      resetOf('LinkedIn').click();
      const read = http.expectOne('/api/sources');
      await click(switchOf('jobs.ch'));
      button('Save', card('jobs.ch')).click();
      http.expectOne('/api/sources/jobsch').flush(SAVED.jobsch);
      await turn();

      read.flush([JOBSCH, LINKEDIN]);
      await turn();
      TestBed.inject(Confirmation).answer(false);
      await settle();

      expect(switchOf('jobs.ch').checked).toBe(SAVED.jobsch.enabled);
      await click(switchOf('jobs.ch'));
      button('Save', card('jobs.ch')).click();
      const next = http.expectOne('/api/sources/jobsch');
      expect(next.request.body.version).toBe(5);
      next.flush({ ...JOBSCH, version: 6 });
      await settle();
    });
  });

  it('gives a card the terms of its source', async () => {
    await open([{ ...JOBSCH, termsUrl: 'https://www.example.com/terms' }, LINKEDIN]);

    expect(card('jobs.ch').querySelector('a[aria-label="Terms of jobs.ch"]')).not.toBeNull();
    expect(card('LinkedIn').querySelector('a[aria-label^="Terms"]')).toBeNull();
  });

  describe('the sources of the chosen countries', () => {
    const SPANISH_AND_SWISS = { ...TECNOEMPLEO, countries: ['ES', 'CH'] };

    it('has no card for a source that is off and works in no chosen country', async () => {
      await open([JOBSCH, LINKEDIN, TECNOEMPLEO]);

      expect(cards()).toEqual(['jobs.ch', 'LinkedIn']);
    });

    it('has a card for a source of several countries when one is chosen', async () => {
      await open([SPANISH_AND_SWISS]);

      expect(cards()).toEqual(['Tecnoempleo']);
    });

    it('has a card for every source while no country is stored', async () => {
      await open([JOBSCH, TECNOEMPLEO], { places: [] });

      expect(cards()).toEqual(['jobs.ch', 'Tecnoempleo']);
    });

    it('keeps the card of a source switched off and saved until the page is left', async () => {
      await open([{ ...TECNOEMPLEO, enabled: true }]);
      await click(card('Tecnoempleo').querySelector<HTMLInputElement>('input[role="switch"]')!);
      await click(button('Save', card('Tecnoempleo')));
      http.expectOne('/api/sources/tecnoempleo').flush({ ...TECNOEMPLEO, version: 3 });
      await settle();

      expect(cards()).toEqual(['Tecnoempleo']);
    });

    it('shows no card before the places answer', async () => {
      TestBed.configureTestingModule({ providers: [provideHttpClientTesting()] });
      http = TestBed.inject(HttpTestingController);
      fixture = TestBed.createComponent(SourcesPage);
      element = fixture.nativeElement;
      TestBed.tick();
      http.expectOne('/api/sources').flush([JOBSCH, TECNOEMPLEO]);
      await new Promise((resolve) => setTimeout(resolve));
      TestBed.tick();

      expect(cards()).toEqual([]);

      http.expectOne('/api/places').flush(PLACES);
      answerModels();
      await settle();

      expect(cards()).toEqual(['jobs.ch']);
    });

    it('gets the card when its country is stored with a place chosen here', async () => {
      await open([JOBSCH, TECNOEMPLEO]);
      const post = await pickFromCatalog();
      post.flush(place('magenwil', 'Mägenwil', { parentId: 'ag' }));
      await new Promise((resolve) => setTimeout(resolve));
      TestBed.tick();
      http.expectOne('/api/places').flush({ places: [...TREE, SPAIN] });
      await settle();

      expect(cards()).toEqual(['jobs.ch', 'Tecnoempleo']);
    });
  });

  describe('leaving the page', () => {
    it('goes without a question when nothing is changed', async () => {
      await open();

      expect(questionOnLeaving(fixture.componentInstance)).toBeNull();
    });

    it('asks to discard the changes of every source', async () => {
      await open();
      await click(tool('Change keyword java'));
      await type('kotlin');
      await click(button('Done'));
      await click(card('LinkedIn').querySelector<HTMLInputElement>('input[role="switch"]')!);

      expect(questionOnLeaving(fixture.componentInstance)).toBe('Discard 2 unsaved changes?');
    });

    it('goes without a question after the save', async () => {
      await open();
      await click(card('LinkedIn').querySelector<HTMLInputElement>('input[role="switch"]')!);
      await click(button('Save', card('LinkedIn')));
      http.expectOne('/api/sources/linkedin').flush({ ...LINKEDIN, enabled: true, version: 2 });
      await settle();

      expect(questionOnLeaving(fixture.componentInstance)).toBeNull();
    });
  });
});
