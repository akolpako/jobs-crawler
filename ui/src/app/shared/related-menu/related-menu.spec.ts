import { TestBed } from '@angular/core/testing';
import { located, vacancyPlace } from '../../api/place-testing';
import { I18n } from '../../i18n/i18n';
import { RelatedMenu, SimilarItem } from './related-menu';

function item(overrides: Partial<SimilarItem>): SimilarItem {
  return {
    id: 'v1',
    site: { name: 'jobs.ch', letter: 'J', color: '#e30613' },
    location: located('Zurich', vacancyPlace('zurich', 'Zürich', 'Zürich')),
    date: '13 Nov',
    role: 'Tech Lead Payments',
    status: 'New',
    section: 'similar',
    kind: null,
    why: null,
    ...overrides,
  };
}

const GROUP: SimilarItem[] = [
  item({ id: 'v1', section: 'this' }),
  item({ id: 'v2', section: 'merged', why: 'Text 95% contained, same title' }),
  item({ id: 'v3', section: 'similar', kind: 'doubtful', date: '11 Nov' }),
];

describe('RelatedMenu', () => {
  function render(items: SimilarItem[]) {
    const fixture = TestBed.createComponent(RelatedMenu);
    fixture.componentRef.setInput('items', items);
    fixture.detectChanges();
    const opened: string[] = [];
    const compared: string[] = [];
    fixture.componentInstance.opened.subscribe((id) => opened.push(id));
    fixture.componentInstance.compared.subscribe((id) => compared.push(id));
    return { element: fixture.nativeElement as HTMLElement, opened, compared };
  }

  it('counts the similar postings on its button', () => {
    const { element } = render(GROUP);

    expect(element.querySelector('.rel-btn')?.textContent?.replace(/\s+/g, ' ').trim()).toBe(
      '2 similar ▾r',
    );
  });

  it('shows nothing without similar postings', () => {
    expect(render([GROUP[0]]).element.querySelector('button')).toBeNull();
  });

  it('marks the vacancy itself and lists the others by section, why under each', () => {
    const { element } = render(GROUP);

    expect(element.querySelector('.is-this .this')?.textContent).toBe('this');
    expect([...element.querySelectorAll('.rel-sec')].map((h) => h.textContent)).toEqual([
      'Merged into this',
      'Similar',
    ]);
    const items = [...element.querySelectorAll('[role=menuitem][data-id]')];
    expect(items[0].querySelector('.why')?.textContent).toBe('Text 95% contained, same title');
    expect(items[1].querySelector('.kind')?.textContent).toBe('possible duplicate');
  });

  it('opens a vacancy picked from the menu', () => {
    const { element, opened } = render(GROUP);

    element.querySelectorAll<HTMLButtonElement>('[role=menuitem][data-id]')[1].click();

    expect(opened).toEqual(['v3']);
  });

  it('compares with the row focused last, the first one by default', () => {
    const { element, compared } = render(GROUP);
    const compare = element.querySelector<HTMLButtonElement>('.rel-foot button')!;

    compare.click();
    element
      .querySelectorAll<HTMLButtonElement>('[role=menuitem][data-id]')[1]
      .dispatchEvent(new FocusEvent('focusin', { bubbles: true }));
    compare.click();

    expect(compared).toEqual(['v2', 'v3']);
  });

  it('keeps the keys inside the menu from the page', () => {
    const { element } = render(GROUP);
    const page = vi.fn();
    document.addEventListener('keydown', page);

    element
      .querySelector('[role=menu]')!
      .dispatchEvent(new KeyboardEvent('keydown', { key: 'j', bubbles: true }));
    document.removeEventListener('keydown', page);

    expect(page).not.toHaveBeenCalled();
  });

  describe('in Russian', () => {
    beforeEach(() => TestBed.inject(I18n).use('ru'));

    afterEach(() => document.documentElement.setAttribute('lang', 'en'));

    it('names a possible duplicate in the language and still marks it', async () => {
      const { element } = render(GROUP);
      await Promise.resolve();
      TestBed.tick();

      const kind = element.querySelectorAll('[role=menuitem][data-id] .kind')[0];
      expect([kind.textContent, kind.classList.contains('doubtful')]).toEqual([
        'возможный дубль',
        true,
      ]);
    });
  });
});
