import { Component, signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { PlaceQuery, PlaceSearch } from '../../api/place';
import { GERMANY, MAGENWIL, TREE } from '../../api/place-testing';
import { NOTHING_CHOSEN, PlaceChoice, PlaceDialog, PlaceToStore } from './place-dialog';
import { placeOptions } from './place-options';
import { I18n } from '../../i18n/i18n';
import { Language } from '../../i18n/language';
import { expectBusy } from '../../api/write-testing';

const NOTHING_FOUND: PlaceSearch = { known: [], found: [], more: 0 };

@Component({
  imports: [PlaceDialog],
  template: `
    <button id="opener" type="button">Open</button>
    @if (open()) {
      <app-place-dialog
        title="Place of “Zürich und/oder Mägenwil”"
        [options]="options"
        [multi]="multi()"
        [spelling]="multi()"
        [add]="add()"
        [beyond]="beyond()"
        [found]="found()"
        [searchFailed]="searchFailed()"
        [busy]="busy()"
        [error]="error()"
        [(chosen)]="chosen"
        [(query)]="query"
        (picked)="picked.push($event)"
        (saved)="saved.push($event)"
        (create)="stored.push($event)"
        (closed)="closed = closed + 1"
      />
    }
  `,
})
class Host {
  readonly options = placeOptions(TREE);
  readonly open = signal(false);
  readonly multi = signal(true);
  readonly add = signal(false);
  readonly beyond = signal(true);
  readonly found = signal<PlaceSearch | null>(null);
  readonly searchFailed = signal(false);
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);
  readonly chosen = signal<PlaceChoice>(NOTHING_CHOSEN);
  readonly query = signal<PlaceQuery>({ text: '', kinds: [] });
  readonly picked: string[] = [];
  readonly saved: PlaceChoice[] = [];
  readonly stored: PlaceToStore[] = [];
  closed = 0;
}

describe('PlaceDialog', () => {
  let fixture: ComponentFixture<Host>;
  let host: Host;
  let element: HTMLElement;

  beforeEach(async () => {
    fixture = TestBed.createComponent(Host);
    host = fixture.componentInstance;
    element = fixture.nativeElement;
    document.body.appendChild(element);
    await fixture.whenStable();
    element.querySelector<HTMLButtonElement>('#opener')!.focus();
  });

  afterEach(() => element.remove());

  async function show(): Promise<HTMLDialogElement> {
    host.open.set(true);
    await fixture.whenStable();
    return element.querySelector('dialog')!;
  }

  function words(part: Element | null): string {
    return part?.textContent?.replace(/\s+/g, ' ').trim() ?? '';
  }

  /** The lines of the list as read: the name, the other name it was found by and where it stands. */
  function items(): string[] {
    return [...element.querySelectorAll('[role=option]')].map((option) => {
      const copy = option.cloneNode(true) as HTMLElement;
      copy.querySelectorAll('.aka, .hint').forEach((part) => part.before(' '));
      return words(copy);
    });
  }

  function ticked(): string[] {
    return [...element.querySelectorAll('[role=option][aria-selected=true] .name')].map(words);
  }

  function hint(): string {
    return words(element.querySelector('.dhint'));
  }

  function option(text: string): HTMLButtonElement {
    const found = [...element.querySelectorAll<HTMLButtonElement>('[role=option]')].find((item) =>
      words(item).startsWith(text),
    );
    if (!found) throw new Error(`No option ${text}`);
    return found;
  }

  function button(text: string): HTMLButtonElement {
    const found = [...element.querySelectorAll<HTMLButtonElement>('button')].find(
      (b) => b.textContent?.trim() === text,
    );
    if (!found) throw new Error(`No button ${text}`);
    return found;
  }

  async function click(target: HTMLElement): Promise<void> {
    target.click();
    await fixture.whenStable();
  }

  async function type(text: string, found: PlaceSearch | null = null): Promise<void> {
    const input = element.querySelector<HTMLInputElement>('input[type=search]')!;
    input.value = text;
    input.dispatchEvent(new Event('input'));
    host.found.set(found);
    await fixture.whenStable();
  }

  async function press(key: string): Promise<void> {
    element
      .querySelector('input[type=search]')!
      .dispatchEvent(new KeyboardEvent('keydown', { key, bubbles: true }));
    await fixture.whenStable();
  }

  describe('with several places', () => {
    it('opens as a modal dialog named by its title, the focus in the search', async () => {
      const dialog = await show();

      expect(dialog.hasAttribute('open')).toBe(true);
      expect(dialog.querySelector('#place-dialog-title')?.textContent).toBe(
        'Place of “Zürich und/oder Mägenwil”',
      );
      expect(document.activeElement?.getAttribute('aria-label')).toBe('Find a place');
    });

    it('lists Remote and No place first, then the places by name with the parent of a shared name, no counts', async () => {
      await show();

      expect(items().slice(0, 5)).toEqual([
        'Remote',
        'No place not a place, or one that does not matter',
        'Bern',
        'Cham Switzerland',
        'Cham Zug',
      ]);
      expect(element.querySelector('[role=listbox]')?.getAttribute('aria-multiselectable')).toBe(
        'true',
      );
    });

    it('lists the ticked places first', async () => {
      host.chosen.set({ placeIds: ['zurich'], remote: false, noPlace: false });
      await show();

      expect(items()[2]).toBe('Zürich');
    });

    it('ticks a place on a click and unticks it on the next', async () => {
      await show();

      await click(option('Zürich'));
      await click(option('Bern'));
      await click(option('Zürich'));

      expect(ticked()).toEqual(['Bern']);
      expect(host.chosen()).toEqual({ placeIds: ['bern'], remote: false, noPlace: false });
    });

    it('takes Remote instead of places and a place instead of Remote', async () => {
      host.chosen.set({ placeIds: ['zurich'], remote: false, noPlace: false });
      await show();

      await click(option('Remote'));
      const remote = host.chosen();
      await click(option('Bern'));

      expect(remote).toEqual({ placeIds: [], remote: true, noPlace: false });
      expect(host.chosen()).toEqual({ placeIds: ['bern'], remote: false, noPlace: false });
    });

    it('takes No place instead of places and Remote, and each of them instead of No place', async () => {
      host.chosen.set({ placeIds: ['zurich'], remote: false, noPlace: false });
      await show();

      await click(option('No place'));
      const noPlace = host.chosen();
      await click(option('Remote'));
      const remote = host.chosen();
      await click(option('No place'));
      await click(option('Bern'));

      expect(noPlace).toEqual({ placeIds: [], remote: false, noPlace: true });
      expect(remote).toEqual({ placeIds: [], remote: true, noPlace: false });
      expect(host.chosen()).toEqual({ placeIds: ['bern'], remote: false, noPlace: false });
    });

    it('saves No place alone and nothing once it is unticked', async () => {
      await show();

      await click(option('No place'));
      await click(button('Save'));
      await click(option('No place'));

      expect(host.saved).toEqual([{ placeIds: [], remote: false, noPlace: true }]);
      expect(button('Save').disabled).toBe(true);
    });

    it('takes on Enter the place typed, not No place that begins alike', async () => {
      await show();
      await type('n', NOTHING_FOUND);

      await press('Enter');

      expect(items()[0]).toContain('No place');
      expect(host.chosen().noPlace).toBe(false);
      expect(host.chosen().placeIds).toHaveLength(1);
    });

    it('takes No place on Enter once its name is typed', async () => {
      await show();
      await type('no place', NOTHING_FOUND);

      await press('Enter');

      expect(host.chosen().noPlace).toBe(true);
    });

    it('takes no press on Save while the save runs, and keeps the focus', async () => {
      await show();
      await click(option('Winterthur'));
      button('Save').focus();
      host.busy.set(true);
      await fixture.whenStable();

      await click(button('Save'));

      expectBusy(button('Save'));
      expect(document.activeElement).toBe(button('Save'));
      expect(host.saved).toEqual([]);
    });

    it('saves what is ticked, not while nothing is', async () => {
      await show();
      const nothing = button('Save').disabled;

      await click(option('Winterthur'));
      await click(button('Save'));

      expect(nothing).toBe(true);
      expect(host.saved).toEqual([{ placeIds: ['winterthur'], remote: false, noPlace: false }]);
    });

    it('says with nothing typed that any place can be added', async () => {
      await show();

      expect(hint()).toBe('Not here? Type its name: any country, region or city can be added.');
    });
  });

  describe('with a text typed', () => {
    const answer: PlaceSearch = {
      known: [{ id: 'zurich', matched: 'Zurich' }],
      found: [MAGENWIL, GERMANY],
      more: 3,
    };

    it('asks the server for the text', async () => {
      await show();

      await type('Mäg');

      expect(host.query()).toEqual({ text: 'Mäg', kinds: [] });
    });

    it('lists the places there are found by another name, then what the server knows beyond them', async () => {
      await show();

      await type('zurich', answer);

      expect(items()).toEqual([
        'Zürich',
        'Mägenwil city · Aargau · CH',
        'Germany (Deutschland) country',
        '+ Create “zurich” as a new place…',
      ]);
      expect(words(element.querySelector('.cap'))).toBe('Not in your places yet');
      expect(words(element.querySelector('.none-hit'))).toBe('3 more: type another letter');
    });

    it('makes the first place the server knows active and says what a click on it does', async () => {
      host.chosen.set({ placeIds: ['zurich'], remote: false, noPlace: false });
      await show();

      await type('Mäg', { known: [], found: [MAGENWIL], more: 0 });

      expect(option('Mägenwil').classList).toContain('is-active');
      expect(hint()).toBe('Adds Mägenwil and, above it, Aargau (CH-AG) and ticks it.');
    });

    it('says that the towns of a new country are downloaded', async () => {
      await show();

      await type('Deu', { known: [], found: [GERMANY], more: 0 });

      expect(hint()).toBe(
        'Adds Germany (DE) and ticks it. The towns of Germany are then downloaded, so its smaller ones are found too.',
      );
    });

    it('moves the active line with the arrows and takes it with Enter', async () => {
      await show();
      await type('x', { known: [], found: [MAGENWIL, GERMANY], more: 0 });

      await press('ArrowDown');
      await press('Enter');

      expect(host.stored).toEqual([{ path: GERMANY.path, added: 'Added Germany (DE).' }]);
    });

    it('asks to store a place the server knows with what stands above it', async () => {
      await show();
      await type('Mäg', { known: [], found: [MAGENWIL], more: 0 });

      await click(option('Mägenwil'));

      expect(host.stored).toEqual([
        { path: MAGENWIL.path, added: 'Added Mägenwil and, above it, Aargau (CH-AG).' },
      ]);
      expect(host.query().text).toBe('');
    });

    it('says when nothing is found that a small town needs the towns of its country', async () => {
      await show();

      await type('Xyz', NOTHING_FOUND);

      expect(words(element.querySelector('.none-hit'))).toBe(
        'No place “Xyz” found. A small town is found once the towns of its country are downloaded.',
      );
    });

    it('ignores an answer for another text', async () => {
      await show();
      await type('Mäg');

      host.query.set({ text: 'Lu', kinds: [] });
      host.found.set({ known: [], found: [MAGENWIL], more: 0 });
      await fixture.whenStable();

      expect(items()).toEqual([]);
      expect(words(element.querySelector('.none-hit'))).toBe('Searching…');
    });

    it('holds the create row and takes no Enter while the search is on its way', async () => {
      await show();
      await type('Spain');

      await press('Enter');

      expect(items()).toEqual([]);
      expect(words(element.querySelector('.none-hit'))).toBe('Searching…');
      expect(host.stored).toEqual([]);
    });

    it('offers the create row once the answer is in', async () => {
      await show();
      await type('Xyz');

      host.found.set(NOTHING_FOUND);
      await fixture.whenStable();

      expect(items()).toEqual(['+ Create “Xyz” as a new place…']);
    });

    it('offers the create row when the search failed', async () => {
      await show();
      host.searchFailed.set(true);
      await type('Xyz');

      expect(items()).toEqual(['+ Create “Xyz” as a new place…']);
    });
  });

  describe('in the language of the interface', () => {
    it.each<[Language, string, string]>([
      ['en', 'remo', 'Remote'],
      ['ru', 'удал', 'Удалённо'],
      ['ru', 'remo', 'Удалённо'],
      ['de', 'Fern', 'Remote'],
      ['de', 'home', 'Remote'],
    ])('in %s finds Remote by “%s”', async (language, typed, remote) => {
      await TestBed.inject(I18n).use(language);
      await show();

      await type(typed, NOTHING_FOUND);

      expect(items()[0]).toBe(remote);
    });

    it.each<[Language, string, string]>([
      ['en', 'no pl', 'No place'],
      ['ru', 'без', 'Без места'],
      ['ru', 'no pl', 'Без места'],
      ['de', 'kein', 'Kein Ort'],
    ])('in %s finds No place by “%s”', async (language, typed, noPlace) => {
      await TestBed.inject(I18n).use(language);
      await show();

      await type(typed, NOTHING_FOUND);

      expect(items()[0].startsWith(noPlace)).toBe(true);
    });

    it('does not offer Remote for a word of another language', async () => {
      await TestBed.inject(I18n).use('de');
      await show();

      await type('удал', NOTHING_FOUND);

      expect(items()).not.toContain('Remote');
    });
  });

  describe('to add a place', () => {
    beforeEach(() => {
      host.multi.set(false);
      host.add.set(true);
    });

    it('lists nothing until a text is typed, and says how to find a place', async () => {
      await show();

      expect(items()).toEqual([]);
      expect(hint()).toBe(
        'Type a few letters of a country, a region or a city. Any of its names finds it: Zurich or Zürich, Geneva, Genève or Genf.',
      );
    });

    it('picks a place there is and says it opens its line', async () => {
      await show();
      await type('Bern', NOTHING_FOUND);

      const said = hint();
      await click(option('Bern'));

      expect(said).toBe('Bern is in your places already: choosing it opens its line.');
      expect(host.picked).toEqual(['bern']);
    });

    it('says that a click stores a place the server knows', async () => {
      await show();

      await type('Mäg', { known: [], found: [MAGENWIL], more: 0 });

      expect(hint()).toBe('Adds Mägenwil and, above it, Aargau (CH-AG).');
    });
  });

  describe('with one place', () => {
    beforeEach(() => {
      host.multi.set(false);
      host.beyond.set(false);
    });

    it('picks a place on a click, without ticks or Save', async () => {
      await show();

      await click(option('Bern'));

      expect(host.picked).toEqual(['bern']);
      expect(element.querySelector('.tickbox')).toBeNull();
      expect(element.textContent).not.toContain('Save');
    });

    it('finds nothing beyond the places there are', async () => {
      await show();

      await type('Paris');

      expect(items()).toEqual([]);
      expect(words(element.querySelector('.none-hit'))).toBe('No known place “Paris”');
    });
  });

  describe('a place of one’s own', () => {
    async function startForm(): Promise<void> {
      await show();
      await type('Suurstoffi', NOTHING_FOUND);
      await click(option('+ Create'));
    }

    it('opens the form with the name typed, a city that stands in a region or a country', async () => {
      await startForm();

      expect(element.querySelector<HTMLInputElement>('.ownplace input')?.value).toBe('Suurstoffi');
      expect(button('City').getAttribute('aria-pressed')).toBe('true');
      expect(host.query()).toEqual({ text: '', kinds: ['country', 'region'] });
      expect(items()).toEqual([
        'Switzerland country',
        'Vaud region · Switzerland',
        'Zug region · Switzerland',
        'Zürich region · Switzerland',
      ]);
    });

    it('offers a district the cities', async () => {
      await startForm();

      await click(button('District'));

      expect(host.query().kinds).toEqual(['city']);
      expect(items()).toContain('Winterthur city · Zürich');
    });

    it('creates a city in the region of a city and region line', async () => {
      await startForm();

      await click(option('Zug'));
      const said = hint();
      await click(button('Create'));

      expect(said).toBe('Adds Suurstoffi in Zug.');
      expect(host.stored).toEqual([
        {
          path: [{ id: 'zg' }, { kind: 'city', name: 'Suurstoffi' }],
          added: 'Added Suurstoffi in Zug.',
        },
      ]);
    });

    it('creates a district in a city the server knows, with what stands above it', async () => {
      await startForm();
      await click(button('District'));
      await type('Mäg', { known: [], found: [MAGENWIL], more: 0 });

      await click(option('Mägenwil'));
      await click(button('Create'));

      expect(host.stored).toEqual([
        {
          path: [...MAGENWIL.path, { kind: 'district', name: 'Suurstoffi' }],
          added: 'Added Suurstoffi and, above it, Mägenwil and Aargau (CH-AG).',
        },
      ]);
    });

    it('takes no press on Create or Back while the place is stored', async () => {
      await startForm();
      await click(option('Zug'));
      host.busy.set(true);
      await fixture.whenStable();

      await click(button('Create'));
      await click(button('Back'));

      expectBusy(button('Create'), button('Back'));
      expect(host.stored).toEqual([]);
    });

    it('waits for a name and a place to stand in', async () => {
      await startForm();

      expect(button('Create').disabled).toBe(true);
    });

    it('goes back to the list', async () => {
      await startForm();

      await click(button('Back'));

      expect(element.querySelector('.ownplace')).toBeNull();
    });
  });

  it('closes on Cancel and gives the focus back', async () => {
    await show();

    await click(button('Cancel'));
    host.open.set(false);
    await fixture.whenStable();

    expect(host.closed).toBe(1);
    expect(document.activeElement?.id).toBe('opener');
  });

  it('shows why the last request failed', async () => {
    host.error.set('A place like Cham is already stored');

    await show();

    expect(words(element.querySelector('[role=alert]'))).toBe(
      'A place like Cham is already stored',
    );
  });
});
