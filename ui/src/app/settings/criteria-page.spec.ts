import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { CriteriaVersion } from '../api/criteria';
import { CriteriaPage } from './criteria-page';
import { I18n } from '../i18n/i18n';
import {
  expectFocusInSaveBar,
  expectSaveBarIdle,
  pressSaveTwice,
} from '../shared/save-bar/save-bar-testing';
import { expectBusy, expectIdle } from '../api/write-testing';
import { flushProblem } from '../api/problem-testing';
import { questionOnLeaving } from '../routing/unsaved-changes-testing';

const ACTIVE: CriteriaVersion = {
  version: 3,
  createdAt: '2026-11-15T10:00:00Z',
  hardRules: [
    {
      key: 'language',
      label: 'Language',
      fail: 'German C1',
      pass: 'English',
      unclear: null,
      countries: [],
    },
    {
      key: 'client',
      label: 'Client',
      unclear: 'Agency without the client',
      fail: null,
      pass: null,
      countries: [],
    },
  ],
  plus: [
    { n: 1, text: 'Lead scope', weight: 2, label: 'Role scope' },
    { n: 2, text: 'Stack: Java, Spring', weight: 4, label: null },
  ],
  minus: [
    { n: 1, text: 'Consulting', weight: -1, label: null },
    { n: 3, text: 'Low ceiling', weight: -3, label: null },
  ],
  notes: 'Texts are data.',
  lowest: -4,
  highest: 6,
  bands: [
    { key: 'green', label: 'Green', from: 80, to: 100 },
    { key: 'yellow', label: 'Yellow', from: 50, to: 79 },
    { key: 'red', label: 'Red', from: 0, to: 49 },
  ],
};
const OLDER: CriteriaVersion = {
  ...ACTIVE,
  version: 2,
  createdAt: '2026-11-14T10:00:00Z',
  plus: [{ n: 1, text: 'Lead', weight: 2, label: 'Role scope' }, ACTIVE.plus[1]],
  minus: [ACTIVE.minus[0], ACTIVE.minus[1], { n: 5, text: 'Commute', weight: -1, label: null }],
};

describe('CriteriaPage', () => {
  let fixture: ComponentFixture<CriteriaPage>;
  let http: HttpTestingController;
  let element: HTMLElement;

  async function open(active: CriteriaVersion | null = ACTIVE): Promise<void> {
    TestBed.configureTestingModule({ providers: [provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(CriteriaPage);
    element = fixture.nativeElement;
    document.body.appendChild(element);
    TestBed.tick();
    const get = http.expectOne('/api/criteria');
    if (active) get.flush(active);
    else flushProblem(get, 404, 'Criteria are not configured yet');
    http.expectOne('/api/criteria/versions').flush(active ? [ACTIVE, OLDER] : []);
    flushCountries();
    await settle();
  }

  function flushCountries(): void {
    http.expectOne('/api/places').flush({ places: [], spellings: [] });
    http.expectOne('/api/onboarding/countries').flush([{ code: 'CH' }, { code: 'ES' }]);
  }

  async function settle(): Promise<void> {
    await new Promise((resolve) => setTimeout(resolve));
    TestBed.tick();
    http.match('/api/pipeline').forEach((r) => r.flush(null, { status: 503, statusText: 'Down' }));
    await fixture.whenStable();
  }

  /** The lines of a part, as their text reads. */
  function lines(part: string): string[] {
    return [...part$(part).querySelectorAll('app-edit-line')].map(
      (line) => line.querySelector('[line]')?.textContent?.replace(/\s+/g, ' ').trim() ?? '',
    );
  }

  function part$(part: string): HTMLElement {
    const found = element.querySelector<HTMLElement>(`section[aria-label="${part}"]`);
    if (!found) throw new Error(`No part ${part}`);
    return found;
  }

  function item(part: string, text: string): HTMLElement {
    const found = [...part$(part).querySelectorAll<HTMLElement>('app-edit-line')].find((line) =>
      line.querySelector('[line]')?.textContent?.includes(text),
    );
    if (!found) throw new Error(`No item ${text} in ${part}`);
    return found;
  }

  async function openItem(part: string, text: string): Promise<HTMLElement> {
    const found = item(part, text);
    found.querySelector<HTMLButtonElement>('button.line')!.click();
    await fixture.whenStable();
    return found;
  }

  async function type(field: string, text: string): Promise<void> {
    const label = [...element.querySelectorAll('.edit label')].find(
      (l) => l.querySelector('span')?.textContent === field,
    );
    const input = label?.querySelector<HTMLInputElement | HTMLTextAreaElement>('input, textarea');
    if (!input) throw new Error(`No field ${field}`);
    input.value = text;
    input.dispatchEvent(new Event('input'));
    await fixture.whenStable();
  }

  async function press(key: string): Promise<void> {
    const target = document.activeElement ?? element;
    target.dispatchEvent(new KeyboardEvent('keydown', { key, bubbles: true }));
    await fixture.whenStable();
  }

  function button(text: string, within: ParentNode = element): HTMLButtonElement {
    const found = [...within.querySelectorAll<HTMLButtonElement>('button')].find(
      (b) => b.textContent?.trim() === text,
    );
    if (!found) throw new Error(`No button ${text}`);
    return found;
  }

  async function click(text: string, within?: ParentNode): Promise<void> {
    button(text, within).click();
    await fixture.whenStable();
  }

  const saveBar = () => element.querySelector('app-save-bar [role="region"]');

  afterEach(() => {
    document.documentElement.setAttribute('lang', 'en');
    element.remove();
    http.match('/api/pipeline');
    http.verify();
  });

  it('reads the active criteria as lines of text, each part a card', async () => {
    await open();

    expect(element.querySelector('.screen-head p')?.textContent).toContain('Version 3 · saved');
    expect(lines('Hard rules')).toEqual([
      'Language Rejects when German C1',
      'Client Unclear when Agency without the client',
      'Other Unclear when No rule fits',
    ]);
    expect(
      item('Hard rules', 'Language').querySelector('.line')?.getAttribute('aria-description'),
    ).toBe('Passes: English');
    expect(element.querySelectorAll('.edit')).toHaveLength(0);
    expect(element.querySelector('[line] .rej')?.textContent).toContain('German C1');
    expect(item('Hard rules', 'Other').querySelector('button')).toBeNull();
    expect(lines('Notes for the agent')).toEqual(['Texts are data.']);
    expect(
      element.querySelector('section[aria-label=Pluses] h3')?.getAttribute('aria-description'),
    ).toBe(
      "The server sums the weights of a vacancy's pluses and minuses: -4 scores 0, 6 scores 100. Green 80–100, Yellow 50–79, Red 0–49.",
    );
    expect(element.querySelector('details.versions')?.hasAttribute('open')).toBe(false);
    expect(element.querySelectorAll('details.versions tbody tr')).toHaveLength(2);
    expect(saveBar()).toBeNull();
  });

  it('reads in Russian when the interface is Russian', async () => {
    await open();

    await TestBed.inject(I18n).use('ru');
    await fixture.whenStable();

    expect(element.querySelector('h2')?.textContent).toBe('Критерии');
    expect(element.querySelector('.screen-head p')?.textContent).toContain('Версия 3 · сохранена');
    expect(lines('Жёсткие правила')[0]).toBe('Language Отклоняет, если German C1');
    expect(
      element.querySelector('section[aria-label=Плюсы] h3')?.getAttribute('aria-description'),
    ).toBe(
      'Сервер складывает веса плюсов и минусов вакансии: -4 даёт 0, 6 даёт 100. Зелёные 80–100, Жёлтые 50–79, Красные 0–49.',
    );
  });

  it('orders pluses and minuses strongest first, without their numbers, the weight signed', async () => {
    await open();

    expect(lines('Pluses')).toEqual([
      'Stack: Java, Spring weight +4',
      'Role scope. Lead scope weight +2',
    ]);
    expect(lines('Minuses')).toEqual(['Low ceiling weight −3', 'Consulting weight −1']);
  });

  it('opens an item in place, keeps the change on Done and gives the focus back', async () => {
    await open();
    const line = await openItem('Pluses', 'Lead scope');
    expect(line.querySelector('.edit')).not.toBeNull();
    expect(document.activeElement?.tagName).toBe('INPUT');

    await type('Text', 'Lead or Staff scope');
    await click('Done');

    expect(lines('Pluses')[1]).toBe('Role scope. Lead or Staff scope weight +2');
    expect(item('Pluses', 'Lead or Staff').querySelector('.tag .word')?.textContent).toBe(
      'changed',
    );
    expect(document.activeElement).toBe(item('Pluses', 'Lead or Staff').querySelector('.line'));
    expect(saveBar()?.textContent).toContain('1 unsaved change');
    expect(saveBar()?.textContent).toContain('1 changed, from version 3');
  });

  it('cancels the change of the item on Esc', async () => {
    await open();
    await openItem('Hard rules', 'Language');
    await type('Name', 'Languages');
    await press('Escape');

    expect(lines('Hard rules')[0]).toBe('Language Rejects when German C1');
    expect(element.querySelector('.edit')).toBeNull();
    expect(saveBar()).toBeNull();
  });

  it('keeps the change in the draft when the focus leaves the fields', async () => {
    await open();
    await openItem('Hard rules', 'Client');
    await type('Rejects when', 'Agency only');

    (element.querySelector('summary') as HTMLElement).focus();
    await new Promise((resolve) => setTimeout(resolve));
    await fixture.whenStable();

    expect(element.querySelector('.edit')).toBeNull();
    expect(lines('Hard rules')[1]).toContain('Rejects when Agency only');
    expect(saveBar()?.textContent).toContain('1 changed');
  });

  it('moves a plus whose weight changed when its fields close', async () => {
    await open();
    await openItem('Pluses', 'Lead scope');
    await type('Weight', '5');
    expect(lines('Pluses')[0]).toContain('Stack');

    await click('Done');
    expect(lines('Pluses')).toEqual([
      'Role scope. Lead scope weight +5',
      'Stack: Java, Spring weight +4',
    ]);
  });

  it('gives a weight typed among the minuses the minus sign', async () => {
    await open();
    await openItem('Minuses', 'Consulting');
    await type('Weight', '5');
    await click('Done');

    expect(lines('Minuses')[0]).toBe('Consulting weight −5');
  });

  it('adds a rule with a key made from its name, and drops a new one left blank', async () => {
    await open();
    await click('+ Add a rule');
    expect(element.querySelector('.keynote')?.textContent).toContain(
      'made from the name at the first save',
    );
    await type('Name', 'Office days');
    expect(element.querySelector('.keynote code')?.textContent).toBe('office_days');
    await type('Unclear when', 'Office days not stated');
    await click('Done');

    expect(lines('Hard rules')[2]).toContain('Office days Unclear when Office days not stated');
    expect(item('Hard rules', 'Office days').querySelector('.tag .word')?.textContent).toBe('new');

    await click('+ Add a plus');
    await press('Escape');
    expect(lines('Pluses')).toHaveLength(2);
    expect(document.activeElement).toBe(button('+ Add a plus'));
    expect(saveBar()?.textContent).toContain('1 new');
  });

  it('numbers a new minus after every number any version used', async () => {
    await open();
    await click('+ Add a minus');
    await type('Text', 'Long commute');
    await click('Done');

    await click('Save as version 4');
    (await vi.waitFor(() => http.expectOne('/api/criteria/reevaluation'))).flush({ count: 0 });
    await settle();
    await click('Save', element.querySelector('.confirm')!);
    const put = await vi.waitFor(() => http.expectOne((r) => r.method === 'PUT'));
    expect(put.request.body.minus).toEqual([
      { n: 1, text: 'Consulting', weight: -1, label: null },
      { n: 3, text: 'Low ceiling', weight: -3, label: null },
      { n: 6, text: 'Long commute', weight: -1, label: null },
    ]);
    put.flush({ version: { ...ACTIVE, version: 4 }, reevaluated: 0, rescored: 0 });
    await vi.waitFor(() => http.expectOne('/api/criteria/versions').flush([]));
    await settle();
  });

  it('strikes a removed item through until Undo', async () => {
    await open();
    await openItem('Minuses', 'Consulting');
    await click('Remove');

    const removed = item('Minuses', 'Consulting');
    expect(removed.querySelector('.item')?.classList).toContain('removed');
    expect(removed.querySelector<HTMLButtonElement>('.line')?.disabled).toBe(true);
    expect(document.activeElement).toBe(removed.querySelector('.undo'));
    expect(saveBar()?.textContent).toContain('1 removed');

    await click('Undo');
    expect(item('Minuses', 'Consulting').querySelector('.item')?.classList).not.toContain(
      'removed',
    );
    expect(saveBar()).toBeNull();
  });

  it('discards the draft', async () => {
    await open();
    await openItem('Notes for the agent', 'Texts are data.');
    await type('Notes for the agent', 'Other notes');
    await click('Done');
    expect(lines('Notes for the agent')).toEqual(['Other notes']);

    await click('Discard');
    expect(lines('Notes for the agent')).toEqual(['Texts are data.']);
    expect(saveBar()).toBeNull();
  });

  it('asks before the save and saves with evaluating again', async () => {
    await open();
    await openItem('Pluses', 'Lead scope');
    await type('Text', 'Lead or Staff scope');

    await click('Save as version 4');
    expect(element.querySelector('.edit')).toBeNull();
    (await vi.waitFor(() => http.expectOne('/api/criteria/reevaluation'))).flush({ count: 12 });
    await settle();
    expect(element.querySelector('.confirm')?.textContent).toContain('12 evaluated vacancies');
    expect(button('Save as version 4').disabled).toBe(true);

    await click('Save and evaluate again');
    const put = await vi.waitFor(() =>
      http.expectOne((r) => r.method === 'PUT' && r.url === '/api/criteria'),
    );
    expect(put.request.params.get('reevaluate')).toBe('true');
    expect(put.request.body.plus).toEqual([
      { n: 1, text: 'Lead or Staff scope', weight: 2, label: 'Role scope' },
      { n: 2, text: 'Stack: Java, Spring', weight: 4, label: null },
    ]);
    put.flush({ version: { ...ACTIVE, version: 4 }, reevaluated: 12, rescored: 0 });
    await vi.waitFor(() => http.expectOne('/api/criteria/versions').flush([]));
    await settle();

    expect(element.querySelector('.notice-ok')?.textContent).toBe(
      'Saved as version 4. 12 vacancies go back to evaluation.',
    );
    expect(saveBar()).toBeNull();
  });

  it('saves a change of wording without evaluating again, and shows an error', async () => {
    await open();
    await openItem('Hard rules', 'Language');
    await type('Passes, optional', 'English at work');
    await click('Done');

    await click('Save as version 4');
    (await vi.waitFor(() => http.expectOne('/api/criteria/reevaluation'))).flush({ count: 3 });
    await settle();
    await click('Save, a change of wording only');
    const put = await vi.waitFor(() => http.expectOne((r) => r.method === 'PUT'));
    expect(put.request.params.get('reevaluate')).toBe('false');
    flushProblem(put, 400, 'Invalid criteria: plus[].weight is required');
    await settle();

    expect(element.querySelector('.notice-error')?.textContent).toBe(
      'Invalid criteria: plus[].weight is required',
    );
    expect(saveBar()?.textContent).toContain('1 changed');
  });

  it('saves a change of weights at once', async () => {
    await open();
    await openItem('Pluses', 'Lead scope');
    await type('Weight', '5');

    await click('Save as version 4');
    const put = await vi.waitFor(() =>
      http.expectOne((r) => r.method === 'PUT' && r.url === '/api/criteria'),
    );
    expect(put.request.body.plus[0]).toEqual({
      n: 1,
      text: 'Lead scope',
      weight: 5,
      label: 'Role scope',
    });
    expect(put.request.body.version).toBe(3);
    put.flush({ version: { ...ACTIVE, version: 4 }, reevaluated: 0, rescored: 7 });
    await vi.waitFor(() => http.expectOne('/api/criteria/versions').flush([]));
    await settle();

    expect(element.querySelector('.notice-ok')?.textContent).toBe(
      'Saved as version 4. Only weights or labels changed: 7 evaluated vacancies keep their evaluation with a new score.',
    );
  });

  describe('the allowed countries of a hard rule', () => {
    const ALLOWING: CriteriaVersion = {
      ...ACTIVE,
      hardRules: [{ ...ACTIVE.hardRules[0], countries: ['CH'] }, ACTIVE.hardRules[1]],
    };
    const chips = (line: HTMLElement) =>
      [...line.querySelectorAll('app-chip-picker button')].map(
        (chip) => `${chip.textContent?.trim()} ${chip.getAttribute('aria-pressed')}`,
      );

    async function savedRule(): Promise<{ countries: string[] }> {
      await click('Save as version 4');
      (await vi.waitFor(() => http.expectOne('/api/criteria/reevaluation'))).flush({ count: 3 });
      await settle();
      await click('Save and evaluate again');
      const put = await vi.waitFor(() => http.expectOne((r) => r.method === 'PUT'));
      put.flush({ version: { ...ACTIVE, version: 4 }, reevaluated: 3, rescored: 0 });
      await vi.waitFor(() => http.expectOne('/api/criteria/versions').flush([]));
      await settle();
      return put.request.body.hardRules[0];
    }

    it('saves a country picked on a rule that rejects', async () => {
      await open();
      const line = await openItem('Hard rules', 'Language');
      expect(chips(line)).toEqual(['Spain false', 'Switzerland false']);

      await click('Switzerland', line);
      expect(chips(line)).toEqual(['Spain false', 'Switzerland true']);
      await click('Done');

      expect(lines('Hard rules')[0]).toBe(
        'Language Rejects when German C1 Allowed countries: Switzerland',
      );
      expect((await savedRule()).countries).toEqual(['CH']);
    });

    it('reads the saved countries and saves them cleared', async () => {
      await open(ALLOWING);
      expect(lines('Hard rules')[0]).toContain('Allowed countries: Switzerland');
      const line = await openItem('Hard rules', 'Language');

      await click('Switzerland', line);
      await click('Done');

      expect(lines('Hard rules')[0]).toBe('Language Rejects when German C1');
      expect((await savedRule()).countries).toEqual([]);
    });

    it('offers no countries on a rule that never rejects', async () => {
      await open();
      const line = await openItem('Hard rules', 'Client');
      expect(line.querySelector('app-chip-picker')).toBeNull();

      await type('Rejects when', 'Agency');

      expect(line.querySelector('app-chip-picker')).not.toBeNull();
    });

    it('shows a refusal of the countries as any error of a save', async () => {
      await open();
      const line = await openItem('Hard rules', 'Language');
      await click('Spain', line);
      await click('Done');

      await click('Save as version 4');
      (await vi.waitFor(() => http.expectOne('/api/criteria/reevaluation'))).flush({ count: 0 });
      await settle();
      await click('Save', element.querySelector('.confirm')!);
      flushProblem(
        await vi.waitFor(() => http.expectOne((r) => r.method === 'PUT')),
        400,
        'Countries need a rejecting condition',
      );
      await settle();

      expect(element.querySelector('.notice-error')?.textContent).toBe(
        'Countries need a rejecting condition',
      );
    });

    it('leaves the picker out while the places are not read, and Retry reads them', async () => {
      TestBed.configureTestingModule({ providers: [provideHttpClientTesting()] });
      http = TestBed.inject(HttpTestingController);
      fixture = TestBed.createComponent(CriteriaPage);
      element = fixture.nativeElement;
      document.body.appendChild(element);
      TestBed.tick();
      http.expectOne('/api/criteria').flush(ALLOWING);
      http.expectOne('/api/criteria/versions').flush([ALLOWING]);
      http.expectOne('/api/places').flush(null, { status: 503, statusText: 'Down' });
      http.expectOne('/api/onboarding/countries').flush([{ code: 'CH' }]);
      await settle();

      expect(lines('Hard rules')[0]).toContain('Allowed countries: Switzerland');
      const line = await openItem('Hard rules', 'Language');
      expect(line.querySelector('app-chip-picker')).toBeNull();

      element.querySelector<HTMLButtonElement>('app-load-problem button')!.click();
      TestBed.tick();
      http.expectOne('/api/places').flush({ places: [], spellings: [] });
      await settle();

      expect(element.querySelector('app-load-problem')).toBeNull();
    });
  });

  describe('a save that runs', () => {
    const PUT = (r: { method: string; url: string }) =>
      r.method === 'PUT' && r.url === '/api/criteria';
    const sent = () => vi.waitFor(() => http.expectOne(PUT));

    async function weightChanged(): Promise<void> {
      await open();
      await openItem('Pluses', 'Lead scope');
      await type('Weight', '5');
    }

    it('sends one request for two presses, keeps the focus on Save and the weight after a 500', async () => {
      await weightChanged();

      const put = await pressSaveTwice(element, sent);
      put.flush(null, { status: 500, statusText: 'Down' });
      await settle();

      await expectSaveBarIdle(element);
      expect(saveBar()?.textContent).toContain('1 changed');
    });

    it('leaves the focus in the bar after a 409', async () => {
      await weightChanged();

      const put = await pressSaveTwice(element, sent);
      flushProblem(put, 409, 'Criteria changed since they were read');
      await settle();

      expectFocusInSaveBar(element);
      expect(saveBar()?.textContent).toContain('1 changed');
    });

    describe('after the question', () => {
      async function asked(): Promise<void> {
        await open();
        await openItem('Pluses', 'Lead scope');
        await type('Text', 'Lead or Staff scope');
        await click('Save as version 4');
        (await vi.waitFor(() => http.expectOne('/api/criteria/reevaluation'))).flush({ count: 12 });
        await settle();
      }

      it('sends one request for two presses on a choice and keeps the focus on it', async () => {
        await asked();
        const again = button('Save and evaluate again');
        const wording = button('Save, a change of wording only');
        again.focus();

        again.click();
        again.click();
        const put = await sent();
        TestBed.tick();

        expectBusy(again, wording);
        expect(document.activeElement).toBe(again);
        put.flush(null, { status: 500, statusText: 'Down' });
        await settle();
        expect(element.querySelector('.notice-error')).not.toBeNull();
        expectIdle(button('Save as version 4'));
      });
    });
  });

  it('puts an older version in the draft with its differences marked', async () => {
    await open();
    await click('Edit from it');

    expect(element.querySelector('.notice-ok')?.textContent).toBe(
      'Version 2 is in the draft; its differences from version 3 are marked. Save to make it active.',
    );
    expect(item('Pluses', 'Lead').querySelector('.tag .word')?.textContent).toBe('changed');
    expect(item('Minuses', 'Commute').querySelector('.tag .word')?.textContent).toBe('new');
    expect(saveBar()?.textContent).toContain('1 changed, 1 new, from version 2');
  });

  it('saves an older version in the draft over the active one', async () => {
    await open();
    await click('Edit from it');

    await click('Save as version 4');
    (await vi.waitFor(() => http.expectOne('/api/criteria/reevaluation'))).flush({ count: 3 });
    await settle();
    await click('Save and evaluate again');
    const put = await vi.waitFor(() => http.expectOne((r) => r.method === 'PUT'));

    expect(put.request.body.version).toBe(3);
  });

  it.each([3, 0])(
    'asks with the focus on Cancel, which gives it back to the save button (%i go back)',
    async (count) => {
      await open();
      await openItem('Pluses', 'Lead scope');
      await type('Text', 'Lead or Staff scope');
      await click('Save as version 4');
      (await vi.waitFor(() => http.expectOne('/api/criteria/reevaluation'))).flush({ count });
      await settle();
      const cancel = button('Cancel', element.querySelector('.confirm')!);

      expect(document.activeElement).toBe(cancel);
      await click('Cancel', element.querySelector('.confirm')!);

      expect(element.querySelector('.confirm')).toBeNull();
      expect(document.activeElement).toBe(button('Save as version 4'));
    },
  );

  it('saves the first criteria as made from no version', async () => {
    await open(null);
    await click('+ Add a rule');
    await type('Name', 'Visa');
    await click('Done');

    await click('Save as version 1');
    (await vi.waitFor(() => http.expectOne('/api/criteria/reevaluation'))).flush({ count: 0 });
    await settle();
    await click('Save', element.querySelector('.confirm')!);
    const put = await vi.waitFor(() => http.expectOne((r) => r.method === 'PUT'));

    expect(put.request.body.version).toBe(0);
  });

  it('starts empty before criteria are saved', async () => {
    await open(null);

    expect(element.querySelector('.screen-head p')?.textContent).toContain('No criteria yet.');
    expect(lines('Hard rules')).toHaveLength(1);
    expect(part$('Pluses').querySelector('.empty-list')?.textContent).toBe('No pluses yet.');
    expect(element.querySelector('details.versions')).toBeNull();
  });

  describe('a save refused as stale', () => {
    const THEIRS: CriteriaVersion = { ...ACTIVE, version: 4, notes: 'Their notes.' };
    const line = () => element.querySelector<HTMLElement>('app-save-bar app-save-conflict')!;

    async function refused(): Promise<void> {
      await open();
      await openItem('Pluses', 'Lead scope');
      await type('Text', 'Lead or Staff scope');
      await click('Save as version 4');
      http.expectOne('/api/criteria/reevaluation').flush({ count: 2 });
      await settle();
      await click('Save and evaluate again');
      flushProblem(
        http.expectOne((r) => r.method === 'PUT'),
        409,
        'Criteria changed since they were read',
      );
      await settle();
    }

    async function reload(): Promise<void> {
      await click('Reload and keep my changes', line());
      http.expectOne('/api/criteria').flush(THEIRS);
      http.expectOne('/api/criteria/versions').flush([THEIRS, ACTIVE, OLDER]);
      await settle();
    }

    it('keeps the typed text and shows the server text in the focused line', async () => {
      await refused();

      expect(lines('Pluses')[1]).toContain('Lead or Staff scope');
      expect(line().querySelector('.text')?.textContent).toBe(
        'Criteria changed since they were read',
      );
      expect(document.activeElement).toBe(line());
      expect(button('Save as version 4').disabled).toBe(true);
    });

    it('puts the typed text on top of the stored criteria, and saves over their version', async () => {
      await refused();
      await reload();

      expect(lines('Pluses')[1]).toContain('Lead or Staff scope');
      expect(lines('Notes for the agent')).toEqual(['Their notes.']);
      expect(line()).toBeNull();
      expect(document.activeElement).toBe(element.querySelector('.notice-ok'));
      await click('Save as version 5');
      http.expectOne('/api/criteria/reevaluation').flush({ count: 0 });
      await settle();
      await click('Save', element.querySelector('.confirm')!);
      const put = http.expectOne((r) => r.method === 'PUT');
      expect([put.request.body.version, put.request.body.plus[0].text]).toEqual([
        4,
        'Lead or Staff scope',
      ]);
      put.flush({
        version: { ...THEIRS, version: 5 },
        reevaluated: 0,
        rescored: 0,
      });
      await vi.waitFor(() => http.expectOne('/api/criteria/versions').flush([]));
      await settle();
    });

    it('reads the stored criteria on Discard and leaves the focus on the title', async () => {
      await refused();

      button('Discard').click();
      await vi.waitFor(() => {
        TestBed.tick();
        http.expectOne('/api/criteria').flush(THEIRS);
      });
      http.expectOne('/api/criteria/versions').flush([THEIRS, ACTIVE, OLDER]);
      await settle();

      expect(lines('Notes for the agent')).toEqual(['Their notes.']);
      expect(saveBar()).toBeNull();
      expect(document.activeElement).toBe(element.querySelector('h2'));
    });
  });

  describe('leaving the page', () => {
    it('goes without a question when nothing is changed', async () => {
      await open();

      expect(questionOnLeaving(fixture.componentInstance)).toBeNull();
    });

    it('asks to discard the changes of the draft', async () => {
      await open();
      await openItem('Pluses', 'Lead scope');
      await type('Text', 'Lead or Staff scope');
      await click('Done');
      await click('+ Add a minus');
      await type('Text', 'On call');

      expect(questionOnLeaving(fixture.componentInstance)).toBe('Discard 2 unsaved changes?');
    });

    it('goes without a question after the save', async () => {
      await open();
      await openItem('Pluses', 'Lead scope');
      await type('Weight', '5');
      await click('Save as version 4');
      const put = await vi.waitFor(() =>
        http.expectOne((r) => r.method === 'PUT' && r.url === '/api/criteria'),
      );
      put.flush({ version: { ...ACTIVE, version: 4 }, reevaluated: 0, rescored: 7 });
      await vi.waitFor(() => http.expectOne('/api/criteria/versions').flush([]));
      await settle();

      expect(questionOnLeaving(fixture.componentInstance)).toBeNull();
    });
  });

  it('says that the versions did not load, and Retry reads only them and draws the page', async () => {
    TestBed.configureTestingModule({ providers: [provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(CriteriaPage);
    element = fixture.nativeElement;
    document.body.appendChild(element);
    TestBed.tick();
    http.expectOne('/api/criteria').flush(ACTIVE);
    http.expectOne('/api/criteria/versions').flush(null, { status: 503, statusText: 'Down' });
    flushCountries();
    await settle();
    expect(element.querySelector('h2')?.textContent).toBe('Criteria');
    expect(element.querySelector('app-load-problem .text')).not.toBeNull();
    expect(element.querySelector('app-criteria-part')).toBeNull();

    element.querySelector<HTMLButtonElement>('app-load-problem button')!.click();
    TestBed.tick();
    http.expectOne('/api/criteria/versions').flush([ACTIVE, OLDER]);
    http.expectNone('/api/criteria');
    await settle();

    expect(element.querySelector('app-load-problem')).toBeNull();
    expect(lines('Pluses')).toHaveLength(2);
    element.remove();
  });
});
