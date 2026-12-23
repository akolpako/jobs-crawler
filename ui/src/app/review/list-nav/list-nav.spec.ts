import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ListNav, ListNavItem } from './list-nav';

const ITEMS: ListNavItem[] = [
  { id: 'A', name: 'Group A', rule: 'Plus 1 and no minuses', mark: 'A', count: 2 },
  { id: 'B', name: 'Group B', rule: 'At most one minus', mark: 'B', count: 0 },
  { id: 'watch', name: 'Watch list', rule: 'Not yet', icon: 'eye', count: 1 },
  { id: 'duplicates', name: 'Possible duplicates', rule: 'Same title', icon: 'copy', count: 2 },
];

describe('ListNav', () => {
  let fixture: ComponentFixture<ListNav>;
  let selected: string[];

  beforeEach(() => {
    fixture = TestBed.createComponent(ListNav);
    fixture.componentRef.setInput('items', ITEMS);
    fixture.componentRef.setInput('selected', 'A');
    selected = [];
    fixture.componentInstance.picked.subscribe((id) => selected.push(id));
    fixture.detectChanges();
  });

  afterEach(() => vi.unstubAllGlobals());

  function windowOfWidth(width: number): void {
    vi.stubGlobal('matchMedia', (query: string) => ({
      matches: width <= Number(/^\(max-width: (\d+)px\)$/.exec(query)![1]),
    }));
  }

  function tabs(): HTMLButtonElement[] {
    return [...fixture.nativeElement.querySelectorAll('[role=tab]')];
  }

  it('shows the groups in one line with their rule in the bubble, then the other lists under a label', () => {
    const element: HTMLElement = fixture.nativeElement;

    expect(tabs().map((tab) => tab.querySelector('.name')?.textContent)).toEqual([
      'Group A',
      'Group B',
      'Watch list',
      'Possible duplicates',
    ]);
    expect(tabs()[0].querySelector('.text')?.textContent?.trim()).toBe('Group A');
    expect(tabs()[0].getAttribute('aria-description')).toBe('Plus 1 and no minuses');
    expect(tabs()[2].getAttribute('aria-description')).toBeNull();
    expect(tabs()[2].querySelector('svg')).not.toBeNull();
    expect(element.querySelector('.label')?.textContent).toBe('Other lists');
  });

  it('marks the selected tab', () => {
    expect(tabs().map((tab) => tab.getAttribute('aria-selected'))).toEqual([
      'true',
      'false',
      'false',
      'false',
    ]);
    expect(tabs().map((tab) => tab.tabIndex)).toEqual([0, -1, -1, -1]);
  });

  it('shows a grey 0 on a band with nothing left, also the selected one', () => {
    fixture.componentRef.setInput('selected', 'B');
    fixture.detectChanges();

    expect(tabs()[1].querySelector('.n')?.textContent?.trim()).toBe('0');
    expect(tabs()[1].querySelector('.n')?.classList).toContain('quiet');
    expect(tabs()[0].querySelector('.n')?.classList).not.toContain('quiet');
  });

  it('prints no count for another list with nothing left', () => {
    fixture.componentRef.setInput(
      'items',
      ITEMS.map((item) => ({ ...item, count: 0 })),
    );
    fixture.detectChanges();

    expect(tabs().map((tab) => tab.querySelector('.n')?.textContent?.trim())).toEqual([
      '0',
      '0',
      undefined,
      undefined,
    ]);
  });

  it('selects a list by a click', () => {
    tabs()[2].click();

    expect(selected).toEqual(['watch']);
  });

  it('moves between the tabs with the arrow keys, around the ends', () => {
    windowOfWidth(1180);

    tabs()[0].dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowDown', bubbles: true }));
    tabs()[0].dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowUp', bubbles: true }));

    expect(selected).toEqual(['B', 'duplicates']);
  });

  describe('Other lists behind one button, for the row of tabs under 1180px', () => {
    function button(): HTMLButtonElement {
      return fixture.nativeElement.querySelector('.other-btn');
    }

    function menu(): HTMLElement {
      return fixture.nativeElement.querySelector('[role=menu]');
    }

    function menuItems(): HTMLButtonElement[] {
      return [...fixture.nativeElement.querySelectorAll('[role=menuitemradio]')];
    }

    it('says Other with the count of all other lists while a group is open', () => {
      expect(button().querySelector('.name')?.textContent).toBe('Other');
      expect(button().querySelector('.n')?.textContent?.trim()).toBe('3');
      expect(button().classList).not.toContain('is-picked');
      expect(button().getAttribute('aria-description')).toBe('Other lists');
      expect(button().getAttribute('popovertarget')).toBe('review-other-lists');
    });

    it('greys the count of a passive list and leaves it out of the count of Other', () => {
      fixture.componentRef.setInput('items', [
        ...ITEMS,
        { id: 'rejected', name: 'Rejected', rule: 'Lately', icon: 'undo', count: 4, passive: true },
      ]);
      fixture.detectChanges();

      expect(button().querySelector('.n')?.textContent?.trim()).toBe('3');
      expect(tabs()[4].querySelector('.n')?.classList).toContain('quiet');
      expect(menuItems()[2].querySelector('.n')?.classList).toContain('quiet');
    });

    it('shows a quiet zero on the open other list once nothing is left in it', () => {
      fixture.componentRef.setInput('items', [...ITEMS.slice(0, 3), { ...ITEMS[3], count: 0 }]);
      fixture.componentRef.setInput('selected', 'duplicates');
      fixture.detectChanges();

      expect(button().querySelector('.n')?.textContent?.trim()).toBe('0');
      expect(button().querySelector('.n')?.classList).toContain('quiet');
      expect(tabs()[3].querySelector('.n')?.textContent?.trim()).toBe('0');
    });

    it('names the open other list with its count', () => {
      fixture.componentRef.setInput('selected', 'duplicates');
      fixture.detectChanges();

      expect(button().querySelector('.name')?.textContent).toBe('Possible duplicates');
      expect(button().querySelector('.n')?.textContent?.trim()).toBe('2');
      expect(button().classList).toContain('is-picked');
      expect(button().getAttribute('aria-description')).toBeNull();
      expect(menuItems().map((item) => item.getAttribute('aria-checked'))).toEqual([
        'false',
        'true',
      ]);
    });

    it('lists the other lists in its menu, selects one by a click and closes the menu', () => {
      const hidePopover = vi.fn();
      Object.defineProperty(menu(), 'hidePopover', { value: hidePopover });

      expect(menuItems().map((item) => item.querySelector('.name')?.textContent)).toEqual([
        'Watch list',
        'Possible duplicates',
      ]);
      expect(menuItems().map((item) => item.querySelector('.n')?.textContent)).toEqual(['1', '2']);

      menuItems()[1].click();

      expect(selected).toEqual(['duplicates']);
      expect(hidePopover).toHaveBeenCalled();
    });

    it('opens no bubble on its button when the menu hands the focus back while it hides', () => {
      Object.defineProperty(menu(), 'hidePopover', {
        value: () => button().dispatchEvent(new FocusEvent('focusin', { bubbles: true })),
      });

      menuItems()[1].click();

      expect(selected).toEqual(['duplicates']);
      expect(document.querySelector<HTMLElement>('.tip-bubble')?.hidden ?? true).toBe(true);
    });

    it('opens the bubble of its button on a later focus', () => {
      button().dispatchEvent(new FocusEvent('focusin', { bubbles: true }));

      expect(document.querySelector<HTMLElement>('.tip-bubble')?.hidden).toBe(false);
    });

    it('moves only between the groups with the arrow keys', () => {
      windowOfWidth(1179);

      tabs()[0].dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowLeft', bubbles: true }));

      expect(selected).toEqual(['B']);
    });
  });
});
