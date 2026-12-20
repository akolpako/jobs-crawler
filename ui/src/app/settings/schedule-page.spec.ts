import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Settings } from '../api/settings';
import { SchedulePage } from './schedule-page';
import { I18n } from '../i18n/i18n';
import { flushProblem } from '../api/problem-testing';
import { questionOnLeaving } from '../routing/unsaved-changes-testing';
import {
  expectFocusInSaveBar,
  expectSaveBarIdle,
  pressSaveTwice,
  saveButtonOf,
} from '../shared/save-bar/save-bar-testing';

const SETTINGS: Settings = {
  titleRules: { pass: ['java'], fail: [], overrides: [] },
  companySuffixes: [],
  reevaluateDays: 30,
  dedupThreshold: 0.9,
  dedupLevelWords: ['senior'],
  dedupReferenceLabels: ['Job ID'],
  schedule: { enabled: false, cron: '0 0 6 * * *', zone: 'Europe/Zurich' },
  scheduleRuns: true,
  language: 'en',
  version: 4,
};

describe('SchedulePage', () => {
  let fixture: ComponentFixture<SchedulePage>;
  let http: HttpTestingController;
  let element: HTMLElement;

  async function open(
    cron = SETTINGS.schedule.cron,
    server: Partial<Settings> = {},
  ): Promise<void> {
    TestBed.configureTestingModule({ providers: [provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(SchedulePage);
    element = fixture.nativeElement;
    TestBed.tick();
    http
      .expectOne('/api/settings')
      .flush({ ...SETTINGS, schedule: { ...SETTINGS.schedule, cron }, ...server });
    await fixture.whenStable();
  }

  function choice(name: string): HTMLButtonElement {
    const buttons = Array.from(element.querySelectorAll<HTMLButtonElement>('.seg button'));
    const button = buttons.find((b) => b.textContent?.trim() === name);
    if (!button) throw new Error(`No choice ${name}`);
    return button;
  }

  function pressedChoice(): string | undefined {
    return element.querySelector('.seg button[aria-pressed=true]')?.textContent?.trim();
  }

  function enter(selector: string, value: string): Promise<void> {
    const field = element.querySelector(selector) as HTMLInputElement | HTMLSelectElement;
    field.value = value;
    field.dispatchEvent(new Event('input'));
    field.dispatchEvent(new Event('change'));
    return fixture.whenStable();
  }

  async function choose(name: string): Promise<void> {
    choice(name).click();
    await fixture.whenStable();
  }

  function saveButton(): HTMLButtonElement {
    return element.querySelector<HTMLButtonElement>('app-save-bar button.primary')!;
  }

  async function savedSchedule(): Promise<unknown> {
    saveButton().click();
    const put = await vi.waitFor(() => http.expectOne({ method: 'PUT', url: '/api/settings' }));
    put.flush({ ...SETTINGS, schedule: put.request.body.schedule, version: 5 });
    await fixture.whenStable();
    return put.request.body.schedule;
  }

  afterEach(() => {
    document.documentElement.setAttribute('lang', 'en');
    http.verify();
  });

  it('shows the switch off, no next run and no save bar as saved', async () => {
    await open();

    expect((element.querySelector('input[role=switch]') as HTMLInputElement).checked).toBe(false);
    expect(element.querySelector('.server-off')).toBeNull();
    expect(element.querySelector('#cron-hint')?.textContent?.trim()).toBe('');
    expect(saveButton()).toBeNull();
  });

  it('says why the schedule could not be read and reads it again on Retry', async () => {
    TestBed.configureTestingModule({ providers: [provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(SchedulePage);
    element = fixture.nativeElement;
    TestBed.tick();
    http.expectOne('/api/settings').flush(null, { status: 503, statusText: 'Down' });
    await fixture.whenStable();

    expect(element.querySelector('app-load-problem .text')?.textContent).toBe(
      'The server failed; its log says why.',
    );
    expect(element.querySelector('form')).toBeNull();

    element.querySelector<HTMLButtonElement>('app-load-problem button')!.click();
    TestBed.tick();
    http.expectOne('/api/settings').flush(SETTINGS);
    await fixture.whenStable();

    expect(element.querySelector('app-load-problem')).toBeNull();
    expect(element.querySelector('input[role=switch]')).not.toBeNull();
  });

  it('reads in Russian when the interface is Russian', async () => {
    await open();

    await TestBed.inject(I18n).use('ru');
    await fixture.whenStable();

    expect(element.querySelector('h2')?.textContent).toBe('Расписание');
    expect(pressedChoice()).toBe('Каждый день');
    await enter('input[type=time]', '07:30');
    expect(saveButton().textContent?.trim()).toBe('Сохранить');
  });

  it.each([
    ['0 30 6 * * *', 'Every day', 'input[type=time]', '06:30'],
    ['0 0 7 * * MON-FRI', 'Weekdays', 'input[type=time]', '07:00'],
    ['0 0 */4 * * *', 'Every N hours', 'select', '4'],
    ['0 0 7 * * MON,WED', 'Custom', '.mono-in', '0 0 7 * * MON,WED'],
  ])('opens the saved cron %s as %s', async (cron, name, selector, value) => {
    await open(cron);

    expect(pressedChoice()).toBe(name);
    expect((element.querySelector(selector) as HTMLInputElement).value).toBe(value);
  });

  it.each([
    ['Every day', 'input[type=time]', '07:30', '0 30 7 * * *'],
    ['Weekdays', 'input[type=time]', '07:30', '0 30 7 * * MON-FRI'],
    ['Every N hours', 'select', '6', '0 0 */6 * * *'],
    ['Custom', '.mono-in', '0 0 7 * * MON,WED', '0 0 7 * * MON,WED'],
  ])('saves %s as its cron', async (name, selector, value, cron) => {
    await open('0 0 */2 * * *');
    await choose(name);
    await enter(selector, value);

    expect(await savedSchedule()).toEqual({ ...SETTINGS.schedule, cron });
  });

  it('keeps the cron of the choice in the field of Custom', async () => {
    await open();
    await choose('Weekdays');
    await choose('Custom');

    expect((element.querySelector('.mono-in') as HTMLInputElement).value).toBe('0 0 6 * * MON-FRI');
  });

  it('spells out the choice with its next run', async () => {
    await open('0 0 */6 * * *');
    (element.querySelector('input[type=checkbox]') as HTMLInputElement).click();
    await fixture.whenStable();

    const next = element.querySelector('#cron-hint span')!;
    expect(next.textContent).toMatch(/^Next run (today|tomorrow) \d\d:00$/);
    expect(next.getAttribute('aria-description')).toBe(
      'Collects every 6 hours (00:00, 06:00, 12:00, 18:00) · cron 0 0 */6 * * *',
    );
  });

  it('asks for the time while it is empty and saves nothing', async () => {
    await open();
    await enter('input[type=time]', '');

    expect(element.querySelector('#cron-hint')?.textContent?.trim()).toBe(
      'Give the time of the runs.',
    );
    expect(saveButton().disabled).toBe(true);
  });

  it('turns the schedule on and saves it with the rest of the settings', async () => {
    await open();
    (element.querySelector('input[type=checkbox]') as HTMLInputElement).click();
    await enter('input[type=time]', '07:30');
    saveButton().click();

    const put = await vi.waitFor(() => http.expectOne({ method: 'PUT', url: '/api/settings' }));
    expect(put.request.body).toEqual({
      ...SETTINGS,
      schedule: { enabled: true, cron: '0 30 7 * * *', zone: 'Europe/Zurich' },
      language: 'en',
    });
    put.flush({ ...SETTINGS, schedule: put.request.body.schedule, version: 5 });
    await fixture.whenStable();

    expect(element.querySelector('.notice-ok')?.textContent).toBe(
      'Saved. Collections follow the new schedule.',
    );
  });

  describe('on a server without the schedule', () => {
    const NO_SCHEDULE = { scheduleRuns: false };
    const scheduleOn = { ...SETTINGS.schedule, enabled: true };
    const line = () => element.querySelector('.server-off')?.textContent?.trim();
    const hint = () =>
      element.querySelector('#cron-hint')?.textContent?.replace(/\s+/g, ' ').trim();

    async function saved(): Promise<unknown> {
      saveButton().click();
      const put = await vi.waitFor(() => http.expectOne({ method: 'PUT', url: '/api/settings' }));
      put.flush({ ...SETTINGS, ...NO_SCHEDULE, schedule: put.request.body.schedule, version: 5 });
      await fixture.whenStable();
      return element.querySelector('.notice-ok')?.textContent;
    }

    it.each([true, false])(
      'says it and shows no next run, the schedule on: %s',
      async (enabled) => {
        await open(undefined, { ...NO_SCHEDULE, schedule: { ...SETTINGS.schedule, enabled } });

        expect(line()).toBe(
          'This server runs without the schedule (JOBS_SCHEDULE_ENABLED=false): ' +
            'what is set here is kept but starts nothing.',
        );
        expect(hint()).toBe('');
      },
    );

    it('reads a custom cron as off, though the schedule is on', async () => {
      await open(undefined, {
        ...NO_SCHEDULE,
        schedule: { ...scheduleOn, cron: '0 0 7 * * MON,WED' },
      });

      expect(hint()).toContain('Now: cron 0 0 7 * * MON,WED, off.');
    });

    it('saves the schedule switched on without saying that collections follow it', async () => {
      await open(undefined, NO_SCHEDULE);
      (element.querySelector('input[type=checkbox]') as HTMLInputElement).click();
      await fixture.whenStable();

      expect(await saved()).toBe('Saved. This server starts no collection on its own.');
    });

    it('saves the schedule switched off as off', async () => {
      await open(undefined, { ...NO_SCHEDULE, schedule: scheduleOn });
      (element.querySelector('input[type=checkbox]') as HTMLInputElement).click();
      await fixture.whenStable();

      expect(await saved()).toBe('Saved. The schedule is off.');
    });
  });

  describe('a save that runs', () => {
    const PUT = { method: 'PUT', url: '/api/settings' };
    const sent = () => vi.waitFor(() => http.expectOne(PUT));

    async function typed(): Promise<void> {
      await open();
      document.body.appendChild(element);
      await enter('input[type=time]', '07:30');
    }

    afterEach(() => element.remove());

    it('sends one request for two presses, keeps the focus on Save and the time typed', async () => {
      await typed();

      const put = await pressSaveTwice(element, sent);
      put.flush(null, { status: 500, statusText: 'Down' });
      await fixture.whenStable();

      await expectSaveBarIdle(element);
      expect(element.querySelector<HTMLInputElement>('input[type=time]')!.value).toBe('07:30');
      saveButtonOf(element).click();
      (await sent()).flush(null, { status: 500, statusText: 'Down' });
    });

    it('leaves the focus in the bar after a 409', async () => {
      await typed();

      const put = await pressSaveTwice(element, sent);
      flushProblem(put, 409, 'Settings changed since it was read, or is gone');
      await fixture.whenStable();

      expectFocusInSaveBar(element);
      expect(element.querySelector<HTMLInputElement>('input[type=time]')!.value).toBe('07:30');
    });
  });

  describe('a save refused as stale', () => {
    const THEIRS: Settings = {
      ...SETTINGS,
      schedule: { ...SETTINGS.schedule, zone: 'Europe/Berlin' },
      version: 5,
    };

    async function refused(): Promise<void> {
      await open();
      document.body.appendChild(element);
      await enter('input[type=time]', '07:30');
      saveButton().click();
      flushProblem(
        await vi.waitFor(() => http.expectOne({ method: 'PUT', url: '/api/settings' })),
        409,
        'Settings changed since it was read, or is gone',
      );
      await fixture.whenStable();
    }

    const line = () => element.querySelector<HTMLElement>('app-save-bar app-save-conflict')!;
    const time = () => element.querySelector<HTMLInputElement>('input[type=time]')!;
    const zone = () => element.querySelector<HTMLInputElement>('.fields input[spellcheck]')!;

    async function reload(): Promise<void> {
      line().querySelector('button')!.click();
      await vi.waitFor(() => http.expectOne('/api/settings').flush(THEIRS));
      await fixture.whenStable();
    }

    afterEach(() => element.remove());

    it('keeps the typed time and shows the server text in the focused line', async () => {
      await refused();

      expect(time().value).toBe('07:30');
      expect(line().querySelector('.text')?.textContent).toBe(
        'Settings changed since it was read, or is gone',
      );
      expect(document.activeElement).toBe(line());
      expect(saveButton().disabled).toBe(true);
    });

    it('puts the typed time on top of the stored settings, and saves over their version', async () => {
      await refused();
      await reload();

      expect([time().value, zone().value]).toEqual(['07:30', 'Europe/Berlin']);
      expect(line()).toBeNull();
      expect(document.activeElement).toBe(element.querySelector('.notice-ok'));
      expect(await savedSchedule()).toEqual({
        enabled: false,
        cron: '0 30 7 * * *',
        zone: 'Europe/Berlin',
      });
      expect(document.activeElement).toBe(element.querySelector('.notice-ok'));
    });

    it('keeps the typed time when the stored settings cannot be read', async () => {
      await refused();
      line().querySelector('button')!.click();
      await vi.waitFor(() =>
        http.expectOne('/api/settings').flush(null, { status: 503, statusText: 'Down' }),
      );
      await fixture.whenStable();

      expect(time().value).toBe('07:30');
      expect(line().querySelector('button')).not.toBeNull();
    });

    it('reads the stored settings on Discard and leaves the focus on the title', async () => {
      await refused();
      element.querySelector<HTMLButtonElement>('app-save-bar button:not(.primary)')!.click();
      await vi.waitFor(() => {
        TestBed.tick();
        http.expectOne('/api/settings').flush(THEIRS);
      });
      await fixture.whenStable();

      expect([time().value, zone().value]).toEqual(['06:00', 'Europe/Berlin']);
      expect(document.activeElement).toBe(element.querySelector('h2'));
    });
  });

  describe('leaving the page', () => {
    async function edit(): Promise<void> {
      await open();
      (element.querySelector('input[type=checkbox]') as HTMLInputElement).click();
      await enter('input[type=time]', '07:30');
    }

    it('goes without a question when nothing is changed', async () => {
      await open();

      expect(questionOnLeaving(fixture.componentInstance)).toBeNull();
    });

    it('goes without a question when a saved cron is written another way', async () => {
      await open('0 30 6 * * ?');

      expect(questionOnLeaving(fixture.componentInstance)).toBeNull();
    });

    it('asks to discard the changed fields', async () => {
      await edit();

      expect(questionOnLeaving(fixture.componentInstance)).toBe('Discard 2 unsaved changes?');
    });

    it('goes without a question after the save', async () => {
      await edit();
      await savedSchedule();

      expect(questionOnLeaving(fixture.componentInstance)).toBeNull();
    });
  });
});
