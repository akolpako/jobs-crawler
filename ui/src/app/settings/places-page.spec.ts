import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { Places, PlaceSearch, SpellingCount } from '../api/place';
import { FREE, MAGENWIL, place, spelling, TREE, waiting } from '../api/place-testing';
import { flushProblem } from '../api/problem-testing';
import { expectBusy, expectIdle, expectOneRequestPerPress } from '../api/write-testing';
import { Confirmation } from '../shared/confirm/confirmation';
import { PlacesPage } from './places-page';
import { I18n } from '../i18n/i18n';

const PLACES: Places = { places: TREE };
const RENAMED_WINTI: Places = {
  places: TREE.map((entry) =>
    entry.place.id === 'winterthur'
      ? { ...entry, place: { ...entry.place, name: 'Winti', version: 2 } }
      : entry,
  ),
};
const WAITING = [waiting('Zürich und/oder Mägenwil', 2), waiting('Buchs', 1, 'ambiguous')];
const takenOff: SpellingCount = {
  ...waiting('8005 Zürich', 3),
  spelling: spelling('8005 Zürich', [], { state: 'pending', by: 'user' }),
};
const zurichTakenOff: SpellingCount = {
  ...waiting('Zürich', 4),
  spelling: spelling('Zürich', [], { state: 'pending', by: 'user' }),
};
const NOTHING: Places = { places: [] };
const FOUND_MAGENWIL: PlaceSearch = { known: [], found: [MAGENWIL], more: 0 };

describe('PlacesPage', () => {
  let fixture: ComponentFixture<PlacesPage>;
  let http: HttpTestingController;
  let element: HTMLElement;
  let shown: (string | null)[];

  function start(): void {
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
    shown = [];
    vi.spyOn(TestBed.inject(Router), 'navigate').mockImplementation((_, extras) => {
      const id = (extras?.queryParams?.['place'] ?? null) as string | null;
      shown.push(id);
      fixture.componentRef.setInput('place', id ?? undefined);
      return Promise.resolve(true);
    });
    fixture = TestBed.createComponent(PlacesPage);
    element = fixture.nativeElement;
    document.body.appendChild(element);
    TestBed.tick();
  }

  async function open(
    places: Places = PLACES,
    unresolved: SpellingCount[] = WAITING,
    noPlace: SpellingCount[] = [],
  ): Promise<void> {
    start();
    http.expectOne('/api/places').flush(places);
    http.expectOne('/api/places/unresolved').flush(unresolved);
    http.expectOne('/api/places/no-place').flush(noPlace);
    await settle();
  }

  async function settle(): Promise<void> {
    await new Promise((resolve) => setTimeout(resolve));
    TestBed.tick();
    http.match('/api/pipeline').forEach((r) => r.flush(null, { status: 503, statusText: 'Down' }));
    await fixture.whenStable();
  }

  /** Lets the page go on after an answer; with a request open it is not stable, so nothing waits for that. */
  async function turn(): Promise<void> {
    await new Promise((resolve) => setTimeout(resolve));
    TestBed.tick();
  }

  /** Answers the read of the places that follows every change. */
  async function reread(places: Places = PLACES): Promise<void> {
    await turn();
    http.expectOne('/api/places').flush(places);
    await settle();
  }

  const scrollIntoView = Element.prototype.scrollIntoView;

  afterEach(() => {
    Element.prototype.scrollIntoView = scrollIntoView;
    document.documentElement.setAttribute('lang', 'en');
    http.verify();
    element.remove();
  });

  function words(part: Element | null | undefined): string {
    return part?.textContent?.replace(/\s+/g, ' ').trim() ?? '';
  }

  function townsLine(): string {
    return [...element.querySelectorAll('[data-towns=ch] > :not(app-status-icon)')]
      .map(words)
      .join(' ');
  }

  function sourceLinks(part: Element | null): (string | null)[][] {
    return [...(part?.querySelectorAll('a') ?? [])].map((link) => [
      words(link),
      link.getAttribute('href'),
      link.getAttribute('target'),
      link.getAttribute('rel'),
    ]);
  }

  function section(name: string): HTMLElement {
    const found = element.querySelector<HTMLElement>(`section[aria-label="${name}"]`);
    if (!found) throw new Error(`No section ${name}`);
    return found;
  }

  function button(text: string, within: ParentNode = element): HTMLButtonElement {
    const found = [...within.querySelectorAll<HTMLButtonElement>('button')].find(
      (b) => words(b) === text || b.getAttribute('aria-label') === text,
    );
    if (!found) throw new Error(`No button ${text}`);
    return found;
  }

  async function click(target: HTMLElement): Promise<void> {
    target.click();
    await fixture.whenStable();
  }

  /** A click that sends a request. */
  async function send(target: HTMLElement): Promise<void> {
    target.click();
    await turn();
  }

  async function type(label: string, text: string): Promise<void> {
    const field = [...element.querySelectorAll('label')].find(
      (l) => l.querySelector('span')?.textContent === label,
    );
    const input =
      field?.querySelector<HTMLInputElement>('input') ??
      element.querySelector<HTMLInputElement>(`input[aria-label="${label}"]`);
    if (!input) throw new Error(`No field ${label}`);
    input.value = text;
    input.dispatchEvent(new Event('input'));
    await fixture.whenStable();
  }

  function dialog(): HTMLDialogElement {
    const found = element.querySelector('dialog');
    if (!found) throw new Error('No dialog');
    return found;
  }

  function option(text: string): HTMLButtonElement {
    const found = [...dialog().querySelectorAll<HTMLButtonElement>('[role=option]')].find((item) =>
      words(item).startsWith(text),
    );
    if (!found) throw new Error(`No option ${text}`);
    return found;
  }

  function counts(): string[][] {
    return [...element.querySelectorAll('.sec-head')].map((head) => [
      words(head.querySelector('h3')),
      words(head.querySelector('small')),
    ]);
  }

  function listNames(): string[] {
    return [...element.querySelectorAll('.prow .open')].map(words);
  }

  /** Types into the search of the dialog and answers the search the page sends. */
  async function search(text: string, found: PlaceSearch): Promise<void> {
    const input = dialog().querySelector<HTMLInputElement>('input[type=search]')!;
    input.value = text;
    input.dispatchEvent(new Event('input'));
    await turn();
    const request = http.expectOne((r) => r.url === '/api/places/search');
    expect(request.request.params.get('q')).toBe(text);
    request.flush(found);
    await fixture.whenStable();
  }

  function rows(name = 'Unrecognised places'): string[][] {
    return [...section(name).querySelectorAll('.uline')].map((row) => [
      words(row.querySelector('.raw')),
      words(row.querySelector('.uplaces')),
      row.querySelector('button')?.getAttribute('aria-label') ?? '',
    ]);
  }

  async function answer(yes: boolean): Promise<void> {
    TestBed.inject(Confirmation).answer(yes);
    await turn();
  }

  function question() {
    return TestBed.inject(Confirmation).question();
  }

  async function show(id: string): Promise<HTMLElement> {
    await click(element.querySelector<HTMLElement>(`.prow[data-place=${id}] .open`)!);
    return element.querySelector<HTMLElement>('.pdetail')!;
  }

  describe('reading', () => {
    it('shows no section until the spellings waiting for the user answer too, so nothing moves', async () => {
      start();
      http.expectOne('/api/places').flush(PLACES);
      await turn();

      expect(element.querySelectorAll('section')).toHaveLength(0);
      expect(words(element.querySelector('.note'))).toBe('Loading…');

      http.expectOne('/api/places/unresolved').flush(WAITING);
      await turn();

      expect(element.querySelectorAll('section')).toHaveLength(0);

      http.expectOne('/api/places/no-place').flush([]);
      await settle();

      expect(element.querySelectorAll('section').length).toBeGreaterThan(0);
    });

    it('brings the place a link names into view once the spellings answered too', async () => {
      const scrolled: Element[] = [];
      Element.prototype.scrollIntoView = vi.fn(function (this: Element) {
        scrolled.push(this);
      });
      start();
      fixture.componentRef.setInput('place', 'winterthur');
      http.expectOne('/api/places').flush(PLACES);
      await turn();
      http.expectOne('/api/places/unresolved').flush(WAITING);
      http.expectOne('/api/places/no-place').flush([]);
      await settle();

      expect(scrolled).toEqual([element.querySelector('.prow[data-place=winterthur]')]);
    });

    it('shows the look-alikes, the spellings waiting for the user and all places, no counts of vacancies', async () => {
      await open();

      expect(counts()).toEqual([
        ['Possible duplicate places', '1'],
        ['Unrecognised places', '2'],
        ['All places', '10'],
      ]);
      expect(
        [...section('Possible duplicate places').querySelectorAll('.dupline > span')].map(words),
      ).toEqual([
        'Chamin Switzerland',
        'looks like',
        'Chamin Zug',
        'Merge into Cham, Zug Different places',
      ]);
      expect(rows()).toEqual([
        ['Zürich und/oder Mägenwil', '', 'Set the place of Zürich und/oder Mägenwil'],
        ['Buchs', '', 'Set the place of Buchs'],
      ]);
      expect(element.textContent).not.toMatch(/vacanc/);
      expect(element.querySelector('.pdetail')).toBeNull();
    });

    it('reads in Russian when the interface is Russian', async () => {
      await open();

      await TestBed.inject(I18n).use('ru');
      await fixture.whenStable();

      expect(counts()).toEqual([
        ['Возможные дубли мест', '1'],
        ['Нераспознанные места', '2'],
        ['Все места', '10'],
      ]);
      expect(
        [...element.querySelectorAll('.prow')]
          .slice(0, 4)
          .map((row) => words(row.querySelector('.pkind'))),
      ).toEqual(['страна', 'город', 'город', 'город · Zug']);
      expect(townsLine()).toMatch(/^13 200 населённых пунктов Обновить$/);
    });

    it.each<['ru' | 'de', string]>([
      ['ru', 'Швейцария'],
      ['de', 'Schweiz'],
    ])('names the country in the interface language: %s', async (language, name) => {
      await open();

      await TestBed.inject(I18n).use(language);
      await fixture.whenStable();

      expect(words(element.querySelector('.prow .open'))).toBe(name);
    });

    it('lists the places by country, flat and by name, with their kind and where they stand', async () => {
      await open();

      expect(
        [...element.querySelectorAll('.prow')].map((row) => [
          words(row.querySelector('.open')),
          words(row.querySelector('.pkind')),
          words(row.querySelector('code')),
        ]),
      ).toEqual([
        ['Switzerland', 'country', 'CH'],
        ['Bern', 'city', ''],
        ['Cham', 'city', ''],
        ['Cham', 'city · Zug', ''],
        ['Lausanne', 'city · Vaud', ''],
        ['Oerlikon', 'district · Zürich', ''],
        ['Vaud', 'region', 'CH-VD'],
        ['Winterthur', 'city · Zürich', ''],
        ['Zug', 'city and region', 'CH-ZG'],
        ['Zürich', 'city and region', 'CH-ZH'],
      ]);
    });

    it('says under the country that its towns are downloaded', async () => {
      await open();

      expect(townsLine()).toMatch(/^13 200 towns Update$/);
    });

    it('gives an example vacancy of a spelling in its tooltip', async () => {
      await open();

      expect(
        section('Unrecognised places').querySelector('.raw')?.getAttribute('aria-description'),
      ).toBe('For example: Senior Java Consultant, Tannwald IT Services AG');
    });

    it('leaves out the parts with nothing in them', async () => {
      await open({ places: TREE.filter((entry) => entry.place.id !== 'cham2') }, []);

      expect(element.querySelector('section[aria-label="Possible duplicate places"]')).toBeNull();
      expect(element.querySelector('section[aria-label="Unrecognised places"]')).toBeNull();
      expect(listNames()).toHaveLength(9);
    });

    it('says so when there are no places yet and offers to add one', async () => {
      await open(NOTHING, []);

      expect(words(element.querySelector('app-empty-state h3'))).toBe('No places yet');
      expect(element.querySelector('section')).toBeNull();

      await click(button('Add a place'));

      expect(words(dialog().querySelector('h2'))).toBe('Add a place');
    });

    it('names the sources of the cities and the regions, each link in a new tab', async () => {
      await open();

      const credits = element.querySelector('.credits');
      expect(words(credits)).toBe('Cities: GeoNames, CC BY 4.0. Regions: Unicode CLDR');
      expect(sourceLinks(credits)).toEqual([
        ['GeoNames', 'https://www.geonames.org', '_blank', 'noopener noreferrer'],
        [
          'CC BY 4.0',
          'https://creativecommons.org/licenses/by/4.0/',
          '_blank',
          'noopener noreferrer',
        ],
        ['Unicode CLDR', 'https://cldr.unicode.org', '_blank', 'noopener noreferrer'],
      ]);
    });

    it('names the sources with no places yet', async () => {
      await open(NOTHING, []);

      expect(words(element.querySelector('.credits'))).toBe(
        'Cities: GeoNames, CC BY 4.0. Regions: Unicode CLDR',
      );
    });

    it('says why the places could not be read', async () => {
      start();
      flushProblem(http.expectOne('/api/places'), 404, 'No places here');
      http.expectOne('/api/places/unresolved').flush([]);
      http.expectOne('/api/places/no-place').flush([]);
      await settle();

      expect(words(element.querySelector('[role=alert] .text'))).toBe('No places here');
      expect(element.querySelector('section')).toBeNull();
    });

    it('says the server is not reachable', async () => {
      start();
      http.expectOne('/api/places').error(new ProgressEvent('error'));
      http.expectOne('/api/places/unresolved').flush([]);
      http.expectOne('/api/places/no-place').flush([]);
      await settle();

      expect(words(element.querySelector('[role=alert] .text'))).toBe(
        'The server is not reachable.',
      );
    });
  });

  describe('all places', () => {
    it('opens the place of the query with its spellings', async () => {
      start();
      fixture.componentRef.setInput('place', 'zurich');
      http.expectOne('/api/places').flush(PLACES);
      http.expectOne('/api/places/unresolved').flush(WAITING);
      http.expectOne('/api/places/no-place').flush([]);
      await settle();

      expect(words(element.querySelector('.prow.is-current .open'))).toBe('Zürich');
      expect(element.querySelectorAll('.pdetail li')).toHaveLength(3);
    });

    it('opens the line of the city for a region shown with it', async () => {
      start();
      fixture.componentRef.setInput('place', 'zh');
      http.expectOne('/api/places').flush(PLACES);
      http.expectOne('/api/places/unresolved').flush(WAITING);
      http.expectOne('/api/places/no-place').flush([]);
      await settle();

      expect(element.querySelector('.prow.is-current')?.getAttribute('data-place')).toBe('zurich');
    });

    it('puts the clicked place into the query and takes it out on the second click', async () => {
      await open();

      await show('winterthur');
      await click(element.querySelector<HTMLElement>('.prow[data-place=winterthur] .open')!);

      expect(shown).toEqual(['winterthur', null]);
      expect(element.querySelector('.pdetail')).toBeNull();
    });

    it('finds places by name or spelling and keeps the line of their country', async () => {
      await open();

      await type('Find a place or spelling', 'kanton');

      expect(listNames()).toEqual(['Switzerland', 'Zug']);
      expect(words(section('All places').querySelector('.sec-head small'))).toBe('10');
    });

    it('says when the search finds nothing', async () => {
      await open();

      await type('Find a place or spelling', 'Paris');

      expect(words(element.querySelector('.pnone'))).toBe('No place or spelling “Paris”.');
    });
  });

  describe('a possible duplicate', () => {
    it('is merged into the older place after a question that names both', async () => {
      await open();

      await click(button('Merge into Cham, Zug'));
      const asked = question();
      await answer(true);

      expect(asked).toEqual({
        title: 'Merge Cham into Cham, Zug?',
        text: 'Cham in Switzerland will be removed. Its vacancies, its spellings, the source locations linked to it and the places in it move to Cham, Zug. This cannot be taken back.',
        confirm: 'Merge',
      });
      const request = http.expectOne('/api/places/cham/merge');
      expect(request.request.body).toEqual({ placeId: 'cham2' });
      request.flush(place('cham', 'Cham'));
      await reread({ ...PLACES, places: TREE.filter((entry) => entry.place.id !== 'cham2') });
      expect(element.querySelector('section[aria-label="Possible duplicate places"]')).toBeNull();
    });

    it('stays when the question is answered with Cancel', async () => {
      await open();

      await click(button('Merge into Cham, Zug'));
      await answer(false);

      http.expectNone('/api/places/cham/merge');
      expect(section('Possible duplicate places')).toBeTruthy();
    });

    it('is marked as a different place with the version read', async () => {
      await open();

      await send(button('Different places'));

      const request = http.expectOne('/api/places/cham2');
      expect(request.request.method).toBe('PATCH');
      expect(request.request.body).toEqual({ distinct: true, version: 7 });
      request.flush(place('cham2', 'Cham'));
      await reread();
    });

    it('says so when the place changed meanwhile and reads the places again', async () => {
      await open();

      await send(button('Different places'));
      flushProblem(
        http.expectOne('/api/places/cham2'),
        409,
        'Place cham2 changed since it was read',
      );
      await reread();

      expect(words(section('Possible duplicate places').querySelector('[role=alert]'))).toBe(
        'Place cham2 changed since it was read. The page shows the places as stored now; make your change again.',
      );
    });
  });

  describe('an unrecognised spelling', () => {
    it('opens the place dialog with several places and Remote', async () => {
      await open();

      await click(button('Set the place of Buchs'));

      expect(words(dialog().querySelector('h2'))).toBe('Place of “Buchs”');
      expect(words(dialog().querySelector('[role=option]'))).toBe('Remote');
      expect(button('Save', dialog()).disabled).toBe(true);
    });

    it('is marked with the ticked places at once and keeps its row with them', async () => {
      await open();
      await click(button('Set the place of Zürich und/oder Mägenwil'));
      await click(option('Zürich'));
      await click(option('Winterthur'));

      await send(button('Save', dialog()));

      const request = http.expectOne('/api/places/resolve');
      expect(request.request.body).toEqual({
        key: 'zürich und/oder mägenwil',
        paths: [[{ id: 'zurich' }], [{ id: 'winterthur' }]],
      });
      request.flush(spelling('Zürich und/oder Mägenwil', ['zurich', 'winterthur'], { by: 'user' }));
      await reread();
      expect(element.querySelector('dialog')).toBeNull();
      expect(rows()[0]).toEqual([
        'Zürich und/oder Mägenwil',
        'Zürich, Winterthur',
        'Change the place of Zürich und/oder Mägenwil',
      ]);
      expect(words(section('Unrecognised places').querySelector('.sec-head small'))).toBe('1');
    });

    it('opens again with its places ticked', async () => {
      await open();
      await click(button('Set the place of Buchs'));
      await click(option('Bern'));
      await send(button('Save', dialog()));
      http.expectOne('/api/places/resolve').flush(spelling('Buchs', ['bern'], { by: 'user' }));
      await reread();

      await click(button('Change the place of Buchs'));

      expect(
        [...dialog().querySelectorAll('[role=option][aria-selected=true] .name')].map(words),
      ).toEqual(['Bern']);
    });

    it('is marked as remote work', async () => {
      await open();
      await click(button('Set the place of Buchs'));
      await click(option('Remote'));

      await send(button('Save', dialog()));

      const request = http.expectOne('/api/places/resolve');
      expect(request.request.body).toEqual({ key: 'buchs', remote: true });
      request.flush(spelling('Buchs', [], { state: 'remote', by: 'user' }));
      await reread();
      expect(rows()[1][1]).toBe('Remote');
    });

    it('gets a place the server knows ticked once it is stored', async () => {
      await open();
      await click(button('Set the place of Zürich und/oder Mägenwil'));
      await search('Mägenwil', FOUND_MAGENWIL);

      await send(option('Mägenwil'));

      const request = http.expectOne('/api/places');
      expect(request.request.method).toBe('POST');
      expect(request.request.body).toEqual({ path: MAGENWIL.path });
      const created = place('magenwil', 'Mägenwil', { parentId: 'ag', by: 'user' });
      request.flush(created);
      await reread({
        places: [...TREE, { place: created, spellings: [], heldBy: FREE, towns: null }],
      });
      expect(
        [...dialog().querySelectorAll('[role=option][aria-selected=true] .name')].map(words),
      ).toEqual(['Mägenwil']);
      expect(button('Save', dialog()).disabled).toBe(false);
    });

    it('keeps the dialog and says why when the server refuses the mark', async () => {
      await open();
      await click(button('Set the place of Buchs'));
      await click(option('Bern'));

      await send(button('Save', dialog()));
      flushProblem(http.expectOne('/api/places/resolve'), 400, 'No place bern');
      await reread();

      expect(words(dialog().querySelector('[role=alert]'))).toBe('No place bern');
      expect(rows()[1][1]).toBe('');
    });

    it('changes nothing on Cancel', async () => {
      await open();
      await click(button('Set the place of Buchs'));
      await click(option('Bern'));

      await click(button('Cancel', dialog()));

      expect(element.querySelector('dialog')).toBeNull();
      expect(rows()[1][1]).toBe('');
    });
  });

  describe('a spelling given no place', () => {
    const NICE = waiting('Nice', 3, 'no_place');
    const OPPORTUNITY = waiting('Opportunity', 1, 'no_place');
    const buchsDecided = waiting('Buchs', 1, 'no_place');

    /** Answers the reads that follow a spelling that left its list. */
    async function rereadSpellings(
      unresolved: SpellingCount[],
      noPlace: SpellingCount[],
    ): Promise<void> {
      await turn();
      http.expectOne('/api/places/unresolved').flush(unresolved);
      http.expectOne('/api/places/no-place').flush(noPlace);
      await reread();
    }

    function sections(): (string | null)[] {
      return [...element.querySelectorAll('section')].map((it) => it.getAttribute('aria-label'));
    }

    async function decideOnBuchs(): Promise<void> {
      await click(button('Set the place of Buchs'));
      await click(option('No place'));
      await send(button('Save', dialog()));
      const request = http.expectOne('/api/places/resolve');
      expect(request.request.body).toEqual({ key: 'buchs', noPlace: true });
      request.flush(spelling('Buchs', [], { state: 'no_place', by: 'user' }));
    }

    it('has no block while there is none', async () => {
      await open();

      expect(sections()).not.toContain('No place');
    });

    it('is listed with its vacancies and an example', async () => {
      await open(PLACES, WAITING, [NICE, OPPORTUNITY]);

      expect(rows('No place')).toEqual([
        ['Nice', '3 vacancies', 'Set the place of Nice'],
        ['Opportunity', '1 vacancy', 'Set the place of Opportunity'],
      ]);
      expect(section('No place').querySelector('.raw')?.getAttribute('aria-description')).toBe(
        'For example: Senior Java Consultant, Tannwald IT Services AG',
      );
    });

    it('is listed when nothing else is', async () => {
      await open(NOTHING, [], [NICE]);

      expect(rows('No place')).toHaveLength(1);
    });

    it('leaves the unrecognised ones at once, the focus on the next of them', async () => {
      await open();
      button('Set the place of Buchs').focus();

      await decideOnBuchs();
      await turn();

      expect(rows().map((row) => row[0])).toEqual(['Zürich und/oder Mägenwil']);
      expect(rows('No place')).toEqual([['Buchs', '1 vacancy', 'Set the place of Buchs']]);
      expect(document.activeElement).toBe(button('Set the place of Zürich und/oder Mägenwil'));
      await rereadSpellings([WAITING[0]], [buchsDecided]);
      expect(counts().slice(1, 3)).toEqual([
        ['Unrecognised places', '1'],
        ['No place', '1'],
      ]);
    });

    it('takes the focus along when it was the last unrecognised one', async () => {
      await open(PLACES, [WAITING[1]]);
      button('Set the place of Buchs').focus();

      await decideOnBuchs();
      await rereadSpellings([], [buchsDecided]);

      expect(sections()).not.toContain('Unrecognised places');
      expect(document.activeElement).toBe(button('Set the place of Buchs', section('No place')));
    });

    it('stays unrecognised when the server refuses, and the dialog says why', async () => {
      await open();
      await click(button('Set the place of Buchs'));
      await click(option('No place'));

      await send(button('Save', dialog()));
      flushProblem(http.expectOne('/api/places/resolve'), 400, 'No spelling buchs');
      await reread();

      expect(words(dialog().querySelector('[role=alert]'))).toBe('No spelling buchs');
      expect(option('No place').getAttribute('aria-selected')).toBe('true');
      expect(rows()).toHaveLength(2);
    });

    it('opens the dialog with No place ticked and leaves the block once it gets a place', async () => {
      await open(PLACES, WAITING, [NICE, OPPORTUNITY]);
      button('Set the place of Nice').focus();
      await click(button('Set the place of Nice'));
      const ticked = [...dialog().querySelectorAll('[role=option][aria-selected=true]')].map(words);

      await click(option('Bern'));
      await send(button('Save', dialog()));
      const request = http.expectOne('/api/places/resolve');
      request.flush(spelling('Nice', ['bern'], { by: 'user' }));
      await rereadSpellings(WAITING, [OPPORTUNITY]);

      expect(ticked).toEqual([expect.stringContaining('No place')]);
      expect(request.request.body).toEqual({ key: 'nice', paths: [[{ id: 'bern' }]] });
      expect(rows()).toHaveLength(2);
      expect(rows('No place').map((row) => row[0])).toEqual(['Opportunity']);
      expect(document.activeElement).toBe(button('Set the place of Opportunity'));
    });

    it('closes the block with its last spelling set to Remote, the focus on Add a place', async () => {
      await open(PLACES, WAITING, [NICE]);
      button('Set the place of Nice').focus();
      await click(button('Set the place of Nice'));

      await click(option('Remote'));
      await send(button('Save', dialog()));
      const request = http.expectOne('/api/places/resolve');
      request.flush(spelling('Nice', [], { state: 'remote', by: 'user' }));
      await rereadSpellings(WAITING, []);

      expect(request.request.body).toEqual({ key: 'nice', remote: true });
      expect(sections()).not.toContain('No place');
      expect(document.activeElement).toBe(element.querySelector('.add'));
    });

    it('is unrecognised again without a question once the decision is taken off', async () => {
      const nice = spelling('Nice', [], { state: 'pending', by: 'user' });
      await open(PLACES, WAITING, [NICE]);
      button('Take the decision off Nice').focus();

      await send(button('Take the decision off Nice'));
      const request = http.expectOne('/api/place-aliases/nice');
      expect(request.request.method).toBe('DELETE');
      request.flush(nice);
      await turn();

      expect(sections()).not.toContain('No place');
      expect(rows()[2]).toEqual(['Nice', 'you removed its marking', 'Set the place of Nice']);
      expect(document.activeElement).toBe(button('Set the place of Nice'));
      await rereadSpellings([{ ...NICE, spelling: nice }, ...WAITING], []);
      expect(rows()).toHaveLength(3);
    });

    it('stays in the block when the decision cannot be taken off, which says why', async () => {
      await open(PLACES, WAITING, [NICE]);

      await send(button('Take the decision off Nice'));
      flushProblem(http.expectOne('/api/place-aliases/nice'), 400, 'No spelling nice');
      await reread();

      expect(words(section('No place').querySelector('[role=alert]'))).toBe('No spelling nice');
      expect(rows('No place')).toHaveLength(1);
    });
  });

  describe('Add a place', () => {
    it('stores a place the server knows, opens it in the list and says what was added', async () => {
      await open();
      await click(button('+ Add a place'));
      await search('Mäg', FOUND_MAGENWIL);

      await send(option('Mägenwil'));

      const request = http.expectOne('/api/places');
      expect(request.request.body).toEqual({ path: MAGENWIL.path });
      const created = place('magenwil', 'Mägenwil', { parentId: 'ch', by: 'user' });
      request.flush(created);
      await reread({
        places: [...TREE, { place: created, spellings: [], heldBy: FREE, towns: null }],
      });
      expect(element.querySelector('dialog')).toBeNull();
      expect(shown).toEqual(['magenwil']);
      expect(words(element.querySelector('.prow.is-current .open'))).toBe('Mägenwil');
      expect(words(element.querySelector('.msg'))).toBe(
        'Added Mägenwil and, above it, Aargau (CH-AG).',
      );
    });

    it('opens the line of a place there is', async () => {
      await open();
      await click(button('+ Add a place'));
      await search('Bern', { known: [], found: [], more: 0 });

      await click(option('Bern'));

      expect(element.querySelector('dialog')).toBeNull();
      expect(shown).toEqual(['bern']);
    });

    it('creates a place of one’s own in a place there is', async () => {
      await open();
      await click(button('+ Add a place'));
      await search('Baar', { known: [], found: [], more: 0 });
      await click(option('+ Create'));
      await click(option('Zug'));

      await send(button('Create', dialog()));

      const request = http.expectOne('/api/places');
      expect(request.request.body).toEqual({
        path: [{ id: 'zg' }, { kind: 'city', name: 'Baar' }],
      });
      request.flush(place('baar', 'Baar', { parentId: 'zg', by: 'user' }));
      await reread();
      expect(words(element.querySelector('.msg'))).toBe('Added Baar in Zug.');
    });

    it('keeps the dialog and says why when the server refuses the place', async () => {
      await open();
      await click(button('+ Add a place'));
      await search('Mäg', FOUND_MAGENWIL);

      await send(option('Mägenwil'));
      flushProblem(
        http.expectOne('/api/places'),
        400,
        'No region of ISO 3166-2 has the code CH-AG',
      );
      await reread();

      expect(words(dialog().querySelector('[role=alert]'))).toBe(
        'No region of ISO 3166-2 has the code CH-AG',
      );
    });
  });

  describe('the open place', () => {
    it('is renamed with the version read', async () => {
      await open();
      await show('winterthur');
      await click(button('Rename'));
      await type('Name', 'Winterthur ZH');

      await send(button('Save'));

      const request = http.expectOne('/api/places/winterthur');
      expect(request.request.method).toBe('PATCH');
      expect(request.request.body).toEqual({ name: 'Winterthur ZH', version: 0 });
      request.flush(place('winterthur', 'Winterthur ZH', { version: 1 }));
      await reread();
      expect(element.querySelector('.edit')).toBeNull();
    });

    it('renames a city and its region with one request, the code shown and not edited', async () => {
      await open();
      await show('zurich');
      await click(button('Rename'));
      const code = words(element.querySelector('.rncode'));
      await type('Name', 'Zurich');

      await send(button('Save'));

      const city = http.expectOne('/api/places/zurich');
      expect(city.request.body).toEqual({ name: 'Zurich', version: 3 });
      city.flush(place('zurich', 'Zurich', { version: 4 }));
      await reread();
      http.expectNone('/api/places/zh');
      expect(code).toBe('Code CH-ZH is not edited');
    });

    it('says why the second of a city and its region could not be renamed', async () => {
      await open();
      await show('zug');
      await click(button('Rename'));
      await type('Name', 'Luzern');

      await send(button('Save'));
      flushProblem(
        http.expectOne('/api/places/zug'),
        409,
        "A place like 'Luzern' is already stored",
      );
      await reread();

      expect(words(element.querySelector('.pdetail [role=alert]'))).toBe(
        "A place like 'Luzern' is already stored. The page shows the places as stored now; make your change again.",
      );
    });

    it('keeps the fields, says why and reads the places again after a 409', async () => {
      await open();
      await show('winterthur');
      await click(button('Rename'));
      await type('Name', 'Zürich');

      await send(button('Save'));
      flushProblem(
        http.expectOne('/api/places/winterthur'),
        409,
        "A place like 'Zürich' is already stored",
      );
      await reread();

      expect(words(element.querySelector('.pdetail [role=alert]'))).toBe(
        "A place like 'Zürich' is already stored. The page shows the places as stored now; make your change again.",
      );
      expect(element.querySelector<HTMLInputElement>('.edit input')?.value).toBe('Zürich');
    });

    it('reads the places again after a save made while the read after a 409 is still open', async () => {
      await open();
      await show('winterthur');
      await click(button('Rename'));
      await type('Name', 'Winti');
      await send(button('Save'));
      flushProblem(http.expectOne('/api/places/winterthur'), 409, 'Winterthur was changed');
      await turn();
      const readBeforeTheSave = http.expectOne('/api/places');

      await send(button('Save'));
      http.expectOne('/api/places/winterthur').flush(place('winterthur', 'Winti', { version: 2 }));
      await turn();
      readBeforeTheSave.flush(PLACES);
      await reread(RENAMED_WINTI);

      expect(listNames()).toContain('Winti');
    });

    it('moves into the place picked in the dialog', async () => {
      await open();
      await show('cham2');
      await click(button('Move…'));
      const offered = [
        words(dialog().querySelector('h2')),
        ...[...dialog().querySelectorAll('[role=option] .name')].map(words),
      ];

      await send(option('Zürich'));

      const request = http.expectOne('/api/places/cham2');
      expect(request.request.body).toEqual({ parentId: 'zh', version: 7 });
      request.flush(place('cham2', 'Cham', { parentId: 'zh', version: 8 }));
      await reread();
      expect(offered).toEqual(['Move Cham into…', 'Vaud', 'Zug', 'Zürich']);
      expect(element.querySelector('dialog')).toBeNull();
    });

    it('is merged into the place picked after a question, and that place opens', async () => {
      await open();
      await show('cham2');
      await click(button('Merge into…'));
      const title = words(dialog().querySelector('h2'));

      await click(option('Cham'));
      const asked = question();
      await answer(true);

      expect(title).toBe('Merge Cham into…');
      expect(asked).toEqual({
        title: 'Merge Cham into Cham?',
        text: 'Cham will be removed. Its vacancies, its spellings, the source locations linked to it and the places in it move to Cham. This cannot be taken back.',
        confirm: 'Merge',
      });
      const request = http.expectOne('/api/places/cham/merge');
      expect(request.request.body).toEqual({ placeId: 'cham2' });
      request.flush(place('cham', 'Cham'));
      await reread({ ...PLACES, places: TREE.filter((entry) => entry.place.id !== 'cham2') });
      expect(shown).toEqual(['cham2', 'cham']);
    });

    it('loses a spelling after a question that says what follows', async () => {
      await open();
      await show('zurich');

      await click(button('Remove spelling 8005 Zürich'));
      const asked = question();
      await answer(true);

      expect(asked).toEqual({
        title: 'Remove the spelling “8005 Zürich”?',
        text: 'Its vacancies have no place again. Set it under Unrecognised places, or wait for the next evaluation.',
        confirm: 'Remove',
      });
      const request = http.expectOne('/api/place-aliases/8005%20z%C3%BCrich');
      expect(request.request.method).toBe('DELETE');
      request.flush(spelling('8005 Zürich', [], { state: 'pending', by: 'user' }));
      await turn();
      http.expectOne('/api/places/unresolved').flush([takenOff, ...WAITING]);
      await reread();

      expect(rows()[2]).toEqual([
        '8005 Zürich',
        'you removed its marking',
        'Set the place of 8005 Zürich',
      ]);
    });

    it('reads the spellings again after a removal made while their read is still open', async () => {
      await open();
      await show('zurich');
      await send(button('Remove spelling 8005 Zürich'));
      await answer(true);
      http
        .expectOne('/api/place-aliases/8005%20z%C3%BCrich')
        .flush(spelling('8005 Zürich', [], { state: 'pending', by: 'user' }));
      await turn();
      const firstRead = http.expectOne('/api/places/unresolved');
      http.expectOne('/api/places').flush(PLACES);
      await turn();

      await send(button('Remove spelling Zürich'));
      await answer(true);
      http
        .expectOne('/api/place-aliases/z%C3%BCrich')
        .flush(spelling('Zürich', [], { state: 'pending', by: 'user' }));
      await turn();
      http.expectOne('/api/places').flush(PLACES);
      firstRead.flush([takenOff, ...WAITING]);
      await turn();
      http.expectOne('/api/places/unresolved').flush([zurichTakenOff, takenOff, ...WAITING]);
      await settle();

      expect(rows().map((row) => row[0])).toEqual([
        'Zürich und/oder Mägenwil',
        'Buchs',
        '8005 Zürich',
        'Zürich',
      ]);
    });

    it('keeps the row marked in this visit when the spellings are read again', async () => {
      await open();
      await click(button('Set the place of Buchs'));
      await click(option('Zürich'));
      await send(button('Save', dialog()));
      http.expectOne('/api/places/resolve').flush(spelling('Buchs', ['zurich'], { by: 'user' }));
      await reread();
      await show('zurich');

      await click(button('Remove spelling 8005 Zürich'));
      await answer(true);
      http
        .expectOne('/api/place-aliases/8005%20z%C3%BCrich')
        .flush(spelling('8005 Zürich', [], { state: 'pending', by: 'user' }));
      await turn();
      expect(rows()).toHaveLength(2);
      http.expectOne('/api/places/unresolved').flush([takenOff, WAITING[0]]);
      await reread();

      expect(rows().map((row) => row.slice(0, 2))).toEqual([
        ['Zürich und/oder Mägenwil', ''],
        ['Buchs', 'Zürich'],
        ['8005 Zürich', 'you removed its marking'],
      ]);
    });

    it('keeps a spelling when the question is answered with Cancel', async () => {
      await open();
      await show('zurich');

      await click(button('Remove spelling 8005 Zürich'));
      await answer(false);

      http.expectNone('/api/place-aliases/8005%20z%C3%BCrich');
      expect(element.querySelectorAll('.pdetail li')).toHaveLength(3);
    });

    it('is deleted after a question when nothing holds it, and a line says so', async () => {
      await open();
      await show('winterthur');

      await click(button('Delete'));
      const asked = question();
      await answer(true);

      expect(asked).toEqual({
        title: 'Delete Winterthur?',
        text: 'Winterthur has no vacancies, no spellings and no places in it. Zürich and Switzerland stay. This cannot be taken back.',
        confirm: 'Delete',
      });
      const request = http.expectOne((r) => r.url === '/api/places/winterthur');
      expect([request.request.method, request.request.params.get('version')]).toEqual([
        'DELETE',
        '0',
      ]);
      request.flush(null);
      await reread({ places: TREE.filter((entry) => entry.place.id !== 'winterthur') });
      expect(words(element.querySelector('.msg'))).toBe('Deleted Winterthur.');
      expect(listNames()).not.toContain('Winterthur');
    });

    it('says what holds it on Delete and asks nothing', async () => {
      await open();
      await show('ch');

      const delete_ = button('Delete');
      await click(delete_);

      expect(delete_.getAttribute('aria-disabled')).toBe('true');
      expect(delete_.getAttribute('aria-description')).toBe(
        'Switzerland cannot be deleted: it has places in it and is used by a location of LinkedIn',
      );
      expect(words(element.querySelector('.whynot'))).toBe(
        'Switzerland cannot be deleted: it has places in it and is used by a location of LinkedIn.',
      );
      expect(question()).toBeNull();
    });

    it('of a country has Delete alone', async () => {
      await open();

      const detail = await show('ch');

      expect([...detail.querySelectorAll('.bar button')].map(words)).toEqual(['Delete']);
    });
  });

  describe('a repeated press', () => {
    const settle409 = () => reread();

    async function pressedTwice(label: string, request: { method: string; url: string }) {
      await open();
      const control = () => button(label);
      control().focus();
      const last = await expectOneRequestPerPress({
        http,
        request,
        press: () => control().click(),
        settle: settle409,
      });
      TestBed.tick();
      expect(document.activeElement).toBe(control());
      return { last, control };
    }

    it('sends one request for Different places, keeps the focus and works again after a refusal', async () => {
      const { last, control } = await pressedTwice('Different places', {
        method: 'PATCH',
        url: '/api/places/cham2',
      });

      expectBusy(control(), button('Merge into Cham, Zug'));
      last.flush(place('cham2', 'Cham'));
      await reread();
      expectIdle(control());
    });

    it('sends one request for Update of the towns, keeps the focus and works again after a refusal', async () => {
      const { last, control } = await pressedTwice('Update the towns of Switzerland', {
        method: 'POST',
        url: '/api/places/ch/towns',
      });

      expectBusy(control());
      last.flush(null, { status: 202, statusText: 'Accepted' });
      await reread();
    });
  });

  describe('the towns of a country', () => {
    it('are downloaded again on Update', async () => {
      await open();

      await send(button('Update the towns of Switzerland'));

      const request = http.expectOne('/api/places/ch/towns');
      expect(request.request.method).toBe('POST');
      request.flush(null, { status: 202, statusText: 'Accepted' });
      await reread();
    });

    it('are asked for every few seconds while they download, and no longer once they are in', async () => {
      vi.useFakeTimers({ toFake: ['setInterval', 'clearInterval'] });
      const loading: Places = {
        places: TREE.map((entry) =>
          entry.towns ? { ...entry, towns: { ...entry.towns, state: 'loading' as const } } : entry,
        ),
      };
      await open(loading);
      const said = townsLine();

      vi.advanceTimersByTime(3000);
      await reread();
      vi.advanceTimersByTime(3000);
      await turn();
      vi.useRealTimers();

      expect(said).toBe('Downloading its towns… Until then only its larger cities are found.');
      http.expectNone('/api/places');
      http.expectNone('/api/places/no-place');
    });

    it('say why they failed and offer Retry', async () => {
      const failed: Places = {
        places: TREE.map((entry) =>
          entry.towns
            ? {
                ...entry,
                towns: {
                  state: 'failed' as const,
                  at: '2026-11-24T09:12:00Z',
                  count: null,
                  reason: 'download.geonames.org did not answer',
                },
              }
            : entry,
        ),
      };
      await open(failed);

      expect(townsLine()).toBe(
        'Its towns were not downloaded: download.geonames.org did not answer. Only its larger cities are found. Retry',
      );
    });
  });

  it('reads only the unrecognised spellings again when only they failed', async () => {
    start();
    http.expectOne('/api/places').flush(PLACES);
    http.expectOne('/api/places/unresolved').flush(null, { status: 503, statusText: 'Down' });
    http.expectOne('/api/places/no-place').flush([]);
    await settle();

    element.querySelector<HTMLButtonElement>('app-load-problem button')!.click();
    TestBed.tick();
    http.expectOne('/api/places/unresolved').flush(WAITING);
    http.expectNone('/api/places');
    http.expectNone('/api/places/no-place');
    await settle();

    expect(element.querySelector('app-load-problem')).toBeNull();
    expect(element.textContent).toContain('Zürich und/oder Mägenwil');
  });
});
