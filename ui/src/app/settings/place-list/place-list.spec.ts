import { Component, signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { TREE } from '../../api/place-testing';
import { CountryGroup, countryGroups, placeLines, SpellingLine } from '../places-view';
import { PlaceList } from './place-list';
import { CATALOGS, formatsIn } from '../../i18n/i18n-testing';
import { expectBusy } from '../../api/write-testing';

@Component({
  imports: [PlaceList],
  template: `
    <app-place-list
      [groups]="groups()"
      [openId]="openId()"
      [busy]="busy()"
      [problem]="problem()"
      emptyText="No place or spelling “Paris”."
      [(renaming)]="renaming"
      (toggled)="toggled.push($event)"
      (renamed)="renamed.push($event)"
      (move)="moves = moves + 1"
      (merge)="merges = merges + 1"
      (remove)="removes = removes + 1"
      (removeSpelling)="removed.push($event)"
      (towns)="towns.push($event)"
    />
  `,
})
class Host {
  readonly groups = signal<readonly CountryGroup[]>(
    countryGroups(
      placeLines({ w: CATALOGS.en.settings.places, formats: formatsIn('en') }, TREE),
      '',
    ),
  );
  readonly openId = signal<string | null>(null);
  readonly busy = signal(false);
  readonly problem = signal<string | null>(null);
  readonly renaming = signal(false);
  readonly toggled: string[] = [];
  readonly renamed: string[] = [];
  readonly removed: SpellingLine[] = [];
  readonly towns: string[] = [];
  moves = 0;
  merges = 0;
  removes = 0;
}

describe('PlaceList', () => {
  let fixture: ComponentFixture<Host>;
  let host: Host;
  let element: HTMLElement;

  beforeEach(async () => {
    fixture = TestBed.createComponent(Host);
    host = fixture.componentInstance;
    element = fixture.nativeElement;
    await fixture.whenStable();
  });

  function words(part: Element | null): string {
    return part?.textContent?.replace(/\s+/g, ' ').trim() ?? '';
  }

  function button(text: string): HTMLButtonElement {
    const found = [...element.querySelectorAll<HTMLButtonElement>('button')].find(
      (b) => words(b) === text || b.getAttribute('aria-label') === text,
    );
    if (!found) throw new Error(`No button ${text}`);
    return found;
  }

  async function click(target: HTMLElement): Promise<void> {
    target.click();
    await fixture.whenStable();
  }

  async function opened(id: string): Promise<HTMLElement> {
    host.openId.set(id);
    await fixture.whenStable();
    return element.querySelector<HTMLElement>('.pdetail')!;
  }

  it('heads the places of a country with its line, code and towns', () => {
    const country = element.querySelector('.prow.country')!;

    expect(words(country.querySelector('.open'))).toBe('Switzerland');
    expect(words(country.querySelector('code'))).toBe('CH');
    expect(
      [...country.querySelectorAll('.cstate > :not(app-status-icon)')].map(words).join(' '),
    ).toBe('13 200 towns Update');
    expect(country.querySelector('.cstate > span')?.getAttribute('aria-description')).toMatch(
      /^13 200 towns of Switzerland are known, downloaded/,
    );
    expect(element.querySelectorAll('.prow:not(.country)')).toHaveLength(9);
  });

  it('asks to open a line on a click', async () => {
    await click(element.querySelector<HTMLElement>('[data-place=bern] .open')!);

    expect(host.toggled).toEqual(['bern']);
  });

  it('asks for the towns of a country again without opening it', async () => {
    await click(button('Update the towns of Switzerland'));

    expect([host.towns, host.toggled]).toEqual([['ch'], []]);
  });

  describe('a country without a file', () => {
    const download = 'Download the towns of Switzerland';
    const groupsOf = (entries: typeof TREE) =>
      countryGroups(
        placeLines({ w: CATALOGS.en.settings.places, formats: formatsIn('en') }, entries),
        '',
      );

    beforeEach(async () => {
      host.groups.set(groupsOf(TREE.map((entry) => ({ ...entry, towns: null }))));
      await fixture.whenStable();
    });

    it('says so and asks for the download', async () => {
      expect(words(element.querySelector('.cstate > span'))).toBe(
        'Its towns are not downloaded. Only its larger cities are found.',
      );

      await click(button(download));

      expect([host.towns, host.toggled]).toEqual([['ch'], []]);
    });

    it('moves the focus to the country when the pressed button goes away', async () => {
      button(download).focus();
      await click(button(download));

      host.groups.set(groupsOf(TREE.map((entry) => ({ ...entry, towns: null }))));
      await fixture.whenStable();
      expect(document.activeElement).toBe(button(download));

      host.groups.set(
        groupsOf(
          TREE.map((entry) => ({
            ...entry,
            towns: entry.towns && { ...entry.towns, state: 'loading', count: null },
          })),
        ),
      );
      await fixture.whenStable();

      expect(document.activeElement).toBe(element.querySelector('[data-place=ch] .open'));
    });
  });

  it('says when nothing is listed', async () => {
    host.groups.set([]);
    await fixture.whenStable();

    expect(words(element.querySelector('.pnone'))).toBe('No place or spelling “Paris”.');
  });

  describe('the open place', () => {
    it('shows what it stands in, who created it, its spellings and its actions', async () => {
      const detail = await opened('zurich');

      expect(words(detail.querySelector('.bar .meta'))).toMatch(
        /^city in ZH · CH, created by the agent on/,
      );
      expect(detail.querySelectorAll('li')).toHaveLength(3);
      expect([...detail.querySelectorAll('.bar button')].map(words)).toEqual([
        'Rename',
        'Move…',
        'Merge into…',
        'Delete',
      ]);
    });

    it('asks to move, merge and remove a spelling', async () => {
      await opened('cham');

      await click(button('Move…'));
      await click(button('Merge into…'));
      await click(button('Remove spelling Cham'));

      expect([host.moves, host.merges, host.removed.map((it) => it.raw)]).toEqual([1, 1, ['Cham']]);
    });

    it('takes no press while a change runs, and keeps the focus', async () => {
      await opened('cham');
      button('Rename').focus();
      host.busy.set(true);
      await fixture.whenStable();

      await click(button('Rename'));
      await click(button('Move…'));
      await click(button('Merge into…'));
      await click(button('Delete'));
      await click(button('Remove spelling Cham'));

      expectBusy(
        button('Rename'),
        button('Move…'),
        button('Merge into…'),
        button('Delete'),
        button('Remove spelling Cham'),
      );
      expect(document.activeElement).toBe(button('Rename'));
      expect([host.moves, host.merges, host.removes, host.removed]).toEqual([0, 0, 0, []]);
    });

    it('says a place held by vacancies is inactive and still answers why', async () => {
      await opened('bern');

      expect(button('Delete').getAttribute('aria-disabled')).toBe('true');
      expect(button('Delete').getAttribute('aria-busy')).toBeNull();
      await click(button('Delete'));
      expect(element.querySelector('.whynot')).not.toBeNull();
    });

    it('asks to delete a place nothing holds', async () => {
      await opened('winterthur');

      await click(button('Delete'));

      expect(host.removes).toBe(1);
    });

    it('says what holds a place on Delete instead of asking', async () => {
      await opened('bern');

      await click(button('Delete'));

      expect(host.removes).toBe(0);
      expect(words(element.querySelector('.whynot'))).toBe(
        'Bern cannot be deleted: it has vacancies.',
      );
    });

    it('renames in a field in place, the code shown and not edited', async () => {
      await opened('zug');
      await click(button('Rename'));
      const field = element.querySelector<HTMLInputElement>('.edit input')!;
      field.value = 'Zoug';
      field.dispatchEvent(new Event('input'));
      await fixture.whenStable();

      await click(button('Save'));

      expect(words(element.querySelector('.rncode'))).toBe('Code CH-ZG is not edited');
      expect(host.renamed).toEqual(['Zoug']);
    });

    it('does not save a name that did not change', async () => {
      await opened('zug');

      await click(button('Rename'));

      expect(button('Save').disabled).toBe(true);
    });

    it('shows why the last action failed', async () => {
      host.problem.set('Place cham changed since it was read');

      const detail = await opened('cham');

      expect(words(detail.querySelector('[role=alert]'))).toBe(
        'Place cham changed since it was read',
      );
    });
  });
});
