import { TestBed } from '@angular/core/testing';
import { ScreenNav } from './screen-nav';

describe('ScreenNav', () => {
  it('shows items with counts, labels and indented items, the selected one current', () => {
    const fixture = TestBed.createComponent(ScreenNav);
    fixture.componentRef.setInput('entries', [
      { id: 'runs', name: 'Runs', count: 6 },
      { label: 'Filtered out' },
      { id: 'language', name: 'Language', count: 0, level: 2 },
      { id: 'raw', name: 'Raw vacancies' },
    ]);
    fixture.componentRef.setInput('selected', 'raw');
    const selected: string[] = [];
    fixture.componentInstance.picked.subscribe((id) => selected.push(id));
    fixture.detectChanges();
    const element: HTMLElement = fixture.nativeElement;
    const buttons = [...element.querySelectorAll('button')];

    expect(
      buttons.map((b) => [
        b.querySelector('.name')?.textContent,
        b.querySelector('.n')?.textContent,
      ]),
    ).toEqual([
      ['Runs', '6'],
      ['Language', '0'],
      ['Raw vacancies', ''],
    ]);
    expect(element.querySelector('.label')?.textContent).toBe('Filtered out');
    expect(buttons[1].classList).toContain('sub-item');
    expect(buttons[1].querySelector('.n')?.classList).toContain('zero');
    expect(buttons[2].getAttribute('aria-current')).toBe('page');
    expect(buttons[0].hasAttribute('aria-current')).toBe(false);

    buttons[0].click();
    expect(selected).toEqual(['runs']);
  });

  it('shows the note of an item under its name and a wanted item as a violet button', () => {
    const fixture = TestBed.createComponent(ScreenNav);
    fixture.componentRef.setInput('entries', [
      { id: 'cv', name: 'Add CV', count: null, want: true },
      { id: 'file', name: 'Your file', count: null, note: 'CV_Mira_Beispiel.pdf' },
    ]);
    fixture.componentRef.setInput('twoLevels', true);
    fixture.componentRef.setInput('selected', 'file');
    const selected: string[] = [];
    fixture.componentInstance.picked.subscribe((id) => selected.push(id));
    fixture.detectChanges();
    const element: HTMLElement = fixture.nativeElement;

    const wanted = element.querySelector<HTMLButtonElement>('.rows button.btn.primary.want')!;
    expect(wanted.textContent?.trim()).toBe('Add CV');
    expect(element.querySelector('.rows .tab .note')?.textContent).toBe('CV_Mira_Beispiel.pdf');
    expect(element.querySelector('.segments button.want')?.textContent?.trim()).toBe('Add CV');

    wanted.click();
    expect(selected).toEqual(['cv']);
  });

  describe('in two levels', () => {
    const ENTRIES = [
      { id: 'filtered', name: 'Filtered out', short: 'Filtered', count: 31 },
      { id: 'filtered:language', name: 'Language', count: 12, level: 2 as const },
      { id: 'rated', name: 'Rated', count: 14 },
      { id: 'rated:green', name: 'Green', count: 5, level: 2 as const, dot: 'var(--plus)' },
      { id: 'waiting', name: 'Waiting for the agent', short: 'Waiting', count: 9 },
      { label: 'History' },
      { id: 'runs', name: 'Runs', count: null },
    ];

    function render(selected: string) {
      const fixture = TestBed.createComponent(ScreenNav);
      fixture.componentRef.setInput('entries', ENTRIES);
      fixture.componentRef.setInput('selected', selected);
      fixture.componentRef.setInput('twoLevels', true);
      const picked: string[] = [];
      fixture.componentInstance.picked.subscribe((id) => picked.push(id));
      fixture.detectChanges();
      const element: HTMLElement = fixture.nativeElement;
      return { element, picked };
    }

    function texts(buttons: NodeListOf<Element>): string[] {
      return [...buttons].map((b) => b.textContent?.replace(/\s+/g, ' ').trim() ?? '');
    }

    it('shows the first level as segments with short names, the open one current', () => {
      const { element } = render('rated');
      const segments = element.querySelectorAll('.segments button');

      expect(texts(segments)).toEqual(['Filtered 31', 'Rated 14', 'Waiting 9', 'Runs']);
      expect(segments[1].getAttribute('aria-current')).toBe('page');
      expect(segments[0].hasAttribute('aria-current')).toBe(false);
      expect(element.querySelector('.rows')?.classList).toContain('wide-only');
    });

    it('shows All and the items under the open segment as chips, with the dot of a band', () => {
      const { element } = render('rated:green');
      const chips = element.querySelectorAll('.chips button');

      expect(texts(chips)).toEqual(['All 14', 'Green 5']);
      expect(chips[1].getAttribute('aria-current')).toBe('page');
      expect(chips[0].hasAttribute('aria-current')).toBe(false);
      expect(element.querySelector('.segments [aria-current]')?.getAttribute('aria-current')).toBe(
        'true',
      );
      expect((chips[1].querySelector('.dot') as HTMLElement).style.background).toBe('var(--plus)');
    });

    it('has no chips under a segment without items', () => {
      expect(render('waiting').element.querySelector('.chips')).toBeNull();
    });

    it('sends the id of a segment and of a chip', () => {
      const { element, picked } = render('filtered');

      (element.querySelectorAll('.segments button')[3] as HTMLButtonElement).click();
      (element.querySelectorAll('.chips button')[1] as HTMLButtonElement).click();

      expect(picked).toEqual(['runs', 'filtered:language']);
    });
  });

  it('draws no second navigation without two levels', () => {
    const fixture = TestBed.createComponent(ScreenNav);
    fixture.componentRef.setInput('entries', [{ id: 'runs', name: 'Runs' }]);
    fixture.componentRef.setInput('selected', 'runs');
    fixture.detectChanges();
    const element: HTMLElement = fixture.nativeElement;

    expect(element.querySelector('.levels')).toBeNull();
    expect(element.querySelector('.rows')?.classList).not.toContain('wide-only');
  });

  describe('with a phone menu', () => {
    const ENTRIES = [
      { id: 'filtered', name: 'Filtered', count: 31, menuLabel: 'Filtered by rule' },
      { id: 'filtered:language', name: 'Language', count: 12, level: 2 as const },
      { id: 'rated', name: 'Rated', count: 14 },
      { id: 'waiting', name: 'To evaluate', count: null },
      { label: 'History' },
      { id: 'runs', name: 'Runs', count: null },
    ];

    function render(selected: string) {
      const fixture = TestBed.createComponent(ScreenNav);
      fixture.componentRef.setInput('entries', ENTRIES);
      fixture.componentRef.setInput('selected', selected);
      fixture.componentRef.setInput('phoneMenu', true);
      const picked: string[] = [];
      fixture.componentInstance.picked.subscribe((id) => picked.push(id));
      fixture.detectChanges();
      return { element: fixture.nativeElement as HTMLElement, picked };
    }

    it('shows the first level as tiles and the rest in one menu by sections', () => {
      const { element } = render('rated');

      expect(
        [...element.querySelectorAll('.menu-mode .tile:not(.other)')].map((tile) =>
          tile.textContent?.replace(/\s+/g, ' ').trim(),
        ),
      ).toEqual(['Filtered 31', 'Rated 14', 'To evaluate']);
      expect(element.querySelector('.tile[aria-current]')?.textContent).toContain('Rated');
      expect(
        [...element.querySelectorAll('.menu .menu-label')].map((label) => label.textContent),
      ).toEqual(['Filtered by rule', 'History']);
      expect(element.querySelector('.tile.other .sr-only')?.textContent).toBe('Other lists');
    });

    it('names the item picked from the menu on its button and picks from it', () => {
      const { element, picked } = render('filtered:language');

      const other = element.querySelector('.tile.other')!;
      expect(other.getAttribute('aria-current')).toBe('page');
      expect(other.querySelector('.name')?.textContent).toBe('Language');
      const items = [...element.querySelectorAll<HTMLButtonElement>('[role=menuitemradio]')];
      expect(items.map((item) => item.getAttribute('aria-checked'))).toEqual(['true', 'false']);

      const menu = element.querySelector<HTMLElement>('.menu')!;
      menu.hidePopover = vi.fn();
      items[1].click();
      expect(picked).toEqual(['runs']);
      expect(menu.hidePopover).toHaveBeenCalled();
    });

    it('heads the menu by a label the side panel does not print', () => {
      const fixture = TestBed.createComponent(ScreenNav);
      fixture.componentRef.setInput('entries', [
        { id: 'apply', name: 'To apply', count: 2 },
        { label: 'Other', menuOnly: true },
        { id: 'closed', name: 'Closed by the employer', count: 1 },
      ]);
      fixture.componentRef.setInput('selected', 'apply');
      fixture.componentRef.setInput('phoneMenu', true);
      fixture.detectChanges();
      const element = fixture.nativeElement as HTMLElement;

      expect(element.querySelector('.rows .label')).toBeNull();
      expect(element.querySelectorAll('.rows button')).toHaveLength(2);
      expect(element.querySelector('.menu .menu-label')?.textContent).toBe('Other');
    });
  });

  it('offers every item in one select on a phone and a button for each other item where something waits', () => {
    const fixture = TestBed.createComponent(ScreenNav);
    fixture.componentRef.setInput('entries', [
      { id: 'proposals', name: 'Proposals', count: 2 },
      { label: 'Data' },
      { id: 'places', name: 'Places', count: 3 },
      { id: 'export', name: 'Export', count: 0 },
    ]);
    fixture.componentRef.setInput('phoneSelect', true);
    fixture.componentRef.setInput('selected', 'proposals');
    const selected: string[] = [];
    fixture.componentInstance.picked.subscribe((id) => selected.push(id));
    fixture.detectChanges();
    const element: HTMLElement = fixture.nativeElement;
    const select = element.querySelector<HTMLSelectElement>('.select-mode select')!;

    expect([...select.options].map((option) => option.textContent?.trim())).toEqual([
      'Proposals · 2',
      'Places · 3',
      'Export',
    ]);
    expect(select.querySelector('optgroup')?.getAttribute('label')).toBe('Data');
    expect(select.value).toBe('proposals');
    const waits = [...element.querySelectorAll<HTMLButtonElement>('.waits button')];
    expect(waits.map((button) => button.textContent?.trim())).toEqual(['Places3']);

    select.value = 'export';
    select.dispatchEvent(new Event('change'));
    waits[0].click();
    expect(selected).toEqual(['export', 'places']);
  });

  describe('in one select on a phone', () => {
    function phoneSelect(): {
      fixture: ReturnType<typeof TestBed.createComponent<ScreenNav>>;
      select: HTMLSelectElement;
      picked: string[];
    } {
      const fixture = TestBed.createComponent(ScreenNav);
      fixture.componentRef.setInput('entries', [
        { id: 'sources', name: 'Sources' },
        { id: 'schedule', name: 'Schedule' },
        { id: 'language', name: 'Language' },
      ]);
      fixture.componentRef.setInput('phoneSelect', true);
      fixture.componentRef.setInput('selected', 'sources');
      const picked: string[] = [];
      fixture.componentInstance.picked.subscribe((id) => picked.push(id));
      fixture.detectChanges();
      const select = (fixture.nativeElement as HTMLElement).querySelector<HTMLSelectElement>(
        '.select-mode select',
      )!;
      return { fixture, select, picked };
    }

    function pick(select: HTMLSelectElement, id: string): void {
      select.value = id;
      select.dispatchEvent(new Event('change'));
    }

    it('keeps naming the open item when the parent does not follow a pick, so the same pick works again', () => {
      const { fixture, select, picked } = phoneSelect();

      pick(select, 'schedule');
      fixture.detectChanges();

      expect(select.value).toBe('sources');
      pick(select, 'schedule');
      expect(picked).toEqual(['schedule', 'schedule']);
    });

    it('names the item the parent opens after a pick', () => {
      const { fixture, select } = phoneSelect();

      pick(select, 'language');
      fixture.componentRef.setInput('selected', 'language');
      fixture.detectChanges();

      expect(select.value).toBe('language');
    });
  });
});
