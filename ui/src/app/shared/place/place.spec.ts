import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { VacancyLocation } from '../../api/place';
import { located, noPlace, remote, unrecognised, vacancyPlace } from '../../api/place-testing';
import { PlaceMode, PlaceName } from './place';

const CHAM = vacancyPlace('cham', 'Cham', 'Zug');
const BERN = vacancyPlace('bern', 'Bern', 'Bern');
const LUZERN = vacancyPlace('luzern', 'Luzern', 'Luzern');
const ZURICH = vacancyPlace('zurich', 'Zürich', 'Zürich');

@Component({
  imports: [PlaceName],
  template: `<app-place
    [location]="location()"
    [mode]="mode()"
    [link]="link()"
    [lead]="lead()"
    (opened)="opened.push($event)"
  />`,
})
class Host {
  readonly location = signal<VacancyLocation>(located('Cham', CHAM));
  readonly mode = signal<PlaceMode>('row');
  readonly link = signal<((id: string) => string) | null>(null);
  readonly lead = signal('');
  readonly opened: string[] = [];
}

/** Says for each click whether the widget left it to the browser, then stops it so the test page stays. */
function keepInTheTest(element: Element): boolean[] {
  const left: boolean[] = [];
  element.addEventListener('click', (event) => {
    left.push(!event.defaultPrevented);
    event.preventDefault();
  });
  return left;
}

const TO_PLACES = (id: string) => `/settings/places?place=${id}`;

describe('PlaceName', () => {
  async function render(
    location: VacancyLocation,
    mode: PlaceMode = 'row',
    options: { link?: (id: string) => string; lead?: string } = {},
  ) {
    const fixture = TestBed.createComponent(Host);
    const host = fixture.componentInstance;
    host.location.set(location);
    host.mode.set(mode);
    host.link.set(options.link ?? null);
    host.lead.set(options.lead ?? '');
    await fixture.whenStable();
    const element = (fixture.nativeElement as HTMLElement).querySelector('app-place')!;
    return { host, element };
  }

  it('names the lowest place alone in a row', async () => {
    const { element } = await render(located('6330 Cham ZG', CHAM));

    expect(element.textContent?.trim()).toBe('Cham');
  });

  it('shows two places and how many more, all names in the bubble', async () => {
    const { element } = await render(located('Bern, Luzern und Zürich', BERN, LUZERN, ZURICH));

    const text = element.querySelector('span')!;
    expect(text.textContent).toBe('Bern, Luzern +1');
    expect(text.getAttribute('aria-description')).toBe('Bern, Luzern, Zürich');
  });

  it.each<PlaceMode>(['row', 'fact'])(
    'shows a spelling given no place as the site wrote it, with no mark, as a %s',
    async (mode) => {
      const { element } = await render(noPlace('Opportunity'), mode, { link: TO_PLACES });

      expect(element.textContent?.trim()).toBe('Opportunity');
      expect(element.querySelector('a, .unrec, .tag, [aria-description]')).toBeNull();
    },
  );

  it('says Remote for a spelling meaning remote work', async () => {
    const { element } = await render(remote('Remote'));

    expect(element.textContent?.trim()).toBe('Remote');
    expect(element.querySelector('app-icon-button')).toBeNull();
  });

  it('shows an unrecognised spelling as the site wrote it, marked not by colour alone', async () => {
    const { element } = await render(unrecognised('Région lémanique'));

    const text = element.querySelector('.unrec') as HTMLElement;
    expect(text.textContent).toBe('Région lémanique');
    expect(text.getAttribute('aria-description')).toBe(
      'Place not recognised yet: determined at the evaluation. If the agent cannot tell, set it in Settings → Places',
    );
    expect(element.querySelector('.tag')).toBeNull();
  });

  it('puts the lead before a place', async () => {
    const { element } = await render(located('Cham', CHAM), 'row', { lead: ', ' });

    expect(element.textContent).toBe(', Cham');
  });

  it('shows no lead without a city', async () => {
    const { element } = await render(unrecognised(null), 'row', { lead: ', ' });

    expect(element.textContent).toBe('');
  });

  it('shows nothing without a city', async () => {
    const { element } = await render(unrecognised(null));

    expect(element.textContent?.trim()).toBe('');
  });

  it('links each place of a fact to Settings → Places', async () => {
    const { element } = await render(located('Bern, Luzern', BERN, LUZERN), 'fact', {
      link: TO_PLACES,
    });

    const links = Array.from(element.querySelectorAll('a'));
    expect(links.map((a) => [a.textContent, a.getAttribute('href')])).toEqual([
      ['Bern', '/settings/places?place=bern'],
      ['Luzern', '/settings/places?place=luzern'],
    ]);
    expect(element.textContent?.replace(/\s+/g, ' ').trim()).toBe('Bern, Luzern');
  });

  it('asks the page to open a place on a plain click', async () => {
    const { host, element } = await render(located('Cham', CHAM), 'fact', { link: TO_PLACES });
    const click = new MouseEvent('click', { bubbles: true, cancelable: true, button: 0 });

    element.querySelector('a')!.dispatchEvent(click);

    expect(host.opened).toEqual(['cham']);
    expect(click.defaultPrevented).toBe(true);
  });

  it('leaves a click with a modifier key to the browser', async () => {
    const { host, element } = await render(located('Cham', CHAM), 'fact', { link: TO_PLACES });
    const click = new MouseEvent('click', { bubbles: true, cancelable: true, metaKey: true });
    const leftToBrowser = keepInTheTest(element);

    element.querySelector('a')!.dispatchEvent(click);

    expect(host.opened).toEqual([]);
    expect(leftToBrowser).toEqual([true]);
  });

  it('tags an unrecognised fact', async () => {
    const { element } = await render(unrecognised('Région lémanique'), 'fact', { link: TO_PLACES });

    expect(element.querySelector('.unrec')?.textContent).toBe('Région lémanique');
    expect(element.querySelector('.tag')?.textContent).toBe('unrecognized');
  });

  it('says Remote in a fact with nothing to click', async () => {
    const { element } = await render(remote('Remote'), 'fact', { link: TO_PLACES });

    expect(element.textContent?.trim()).toBe('Remote');
    expect(element.querySelector('a, button')).toBeNull();
  });
});
