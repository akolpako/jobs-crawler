import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Settings } from '../api/settings';
import { SchedulePage } from './schedule-page';
import { I18n } from '../i18n/i18n';
import { flushProblem } from '../api/problem-testing';
import { questionOnLeaving } from '../routing/unsaved-changes-testing';

const SETTINGS: Settings = {
  titleRules: { pass: ['java'], fail: [], overrides: [] },
  companySuffixes: [],
  reevaluateDays: 30,
  dedupThreshold: 0.9,
  dedupLevelWords: ['senior'],
  dedupReferenceLabels: ['Job ID'],
  schedule: { enabled: false, cron: '0 0 6 * * *', zone: 'Europe/Zurich' },
  language: 'en',
  version: 4,
};

describe('SchedulePage', () => {
  let fixture: ComponentFixture<SchedulePage>;
  let http: HttpTestingController;
  let element: HTMLElement;

  async function open(cron = SETTINGS.schedule.cron): Promise<void> {
    TestBed.configureTestingModule({ providers: [provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(SchedulePage);
    element = fixture.nativeElement;
    TestBed.tick();
    http
      .expectOne('/api/settings')
      .flush({ ...SETTINGS, schedule: { ...SETTINGS.schedule, cron } });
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
    expect(element.querySelector('#cron-hint')?.textContent?.trim()).toBe('');
    expect(saveButton()).toBeNull();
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

  it('reads the settings again when they changed in between', async () => {
    await open();
    await enter('input[type=time]', '07:30');
    saveButton().click();
    flushProblem(
      await vi.waitFor(() => http.expectOne({ method: 'PUT', url: '/api/settings' })),
      409,
      'Settings changed',
    );
    await vi.waitFor(() => {
      TestBed.tick();
      http.expectOne('/api/settings').flush(SETTINGS);
    });
    await fixture.whenStable();

    expect(element.querySelector('.notice-error')?.textContent).toContain(
      'changed since you opened them',
    );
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
