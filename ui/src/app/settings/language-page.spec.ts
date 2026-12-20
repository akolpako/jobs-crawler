import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { flushProblem } from '../api/problem-testing';
import { expectBusy, expectIdle, expectOneRequestPerPress } from '../api/write-testing';
import { Settings } from '../api/settings';
import { I18n } from '../i18n/i18n';
import { LanguagePage } from './language-page';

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

describe('LanguagePage', () => {
  let fixture: ComponentFixture<LanguagePage>;
  let http: HttpTestingController;
  let element: HTMLElement;

  function create(): void {
    TestBed.configureTestingModule({ providers: [provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(LanguagePage);
    element = fixture.nativeElement;
    TestBed.tick();
  }

  async function open(settings: Settings = SETTINGS): Promise<void> {
    create();
    http.expectOne('/api/settings').flush(settings);
    await fixture.whenStable();
  }

  function radios(): HTMLInputElement[] {
    return [...element.querySelectorAll<HTMLInputElement>('input[type=radio]')];
  }

  function rows(): string[] {
    return [...element.querySelectorAll('.row')].map((row) =>
      (row.textContent ?? '').replace(/\s+/g, ' ').trim(),
    );
  }

  function checked(): string | undefined {
    return radios().find((radio) => radio.checked)?.value;
  }

  async function pick(language: string): Promise<void> {
    const radio = radios().find((candidate) => candidate.value === language)!;
    radio.checked = true;
    radio.dispatchEvent(new Event('change'));
    await fixture.whenStable();
  }

  function saving(): ReturnType<HttpTestingController['expectOne']> {
    return http.expectOne({ method: 'PUT', url: '/api/settings' });
  }

  async function answered(): Promise<void> {
    await vi.waitFor(() => expectIdle(...radios()));
    await fixture.whenStable();
  }

  afterEach(() => {
    http.verify();
    document.documentElement.setAttribute('lang', 'en');
  });

  it('names each language in its own words and in the language of the interface', async () => {
    await open({ ...SETTINGS, language: 'de' });

    expect(rows()).toEqual(['English', 'Deutsch · German', 'Русский · Russian']);
    expect(checked()).toBe('de');
  });

  it('saves a pick at once and redraws the page in the new language', async () => {
    await open();

    await pick('ru');
    expectBusy(...radios());
    const put = saving();
    expect(put.request.body).toEqual({ ...SETTINGS, language: 'ru' });
    put.flush({ ...SETTINGS, language: 'ru', version: 5 });
    await answered();

    expect(TestBed.inject(I18n).language()).toBe('ru');
    expect(document.documentElement.lang).toBe('ru');
    expect(element.querySelector('h2')?.textContent).toBe('Язык');
    expect(rows()).toEqual(['English · Английский', 'Deutsch · Немецкий', 'Русский']);
    expect(element.querySelector('.notice-ok')?.textContent).toBe('Сохранено.');
  });

  describe('a pick pressed twice', () => {
    const GET = { method: 'GET', url: '/api/settings' };
    const german = () => radios().find((radio) => radio.value === 'de')!;

    afterEach(() => element.remove());

    it('sends one request, keeps the focus on the radio and picks again after a refusal', async () => {
      await open();
      document.body.appendChild(element);
      german().focus();

      const last = await expectOneRequestPerPress({
        http,
        request: { method: 'PUT', url: '/api/settings' },
        press: () => german().click(),
        settle: () =>
          vi.waitFor(() => {
            TestBed.tick();
            http.match(GET).forEach((read) => read.flush(SETTINGS));
            expectIdle(...radios());
          }),
      });
      TestBed.tick();

      expectBusy(...radios());
      expect(document.activeElement).toBe(german());
      last.flush({ ...SETTINGS, language: 'de', version: 5 });
      await answered();
    });
  });

  it('reads the settings again after another save and keeps the stored language', async () => {
    await open();

    await pick('de');
    flushProblem(saving(), 409, 'The settings were changed by someone else.');
    const reread = await vi.waitFor(() => {
      TestBed.tick();
      return http.expectOne({ method: 'GET', url: '/api/settings' });
    });
    reread.flush({ ...SETTINGS, version: 6 });
    await answered();

    expect(checked()).toBe('en');
    expect(TestBed.inject(I18n).language()).toBe('en');
    expect(element.querySelector('.notice-error')?.textContent).toBe(
      'The settings were changed by someone else. The page shows the settings as stored now; choose again.',
    );
  });

  it('says why a pick was not saved and puts the stored language back', async () => {
    await open();

    await pick('de');
    saving().flush(null, { status: 503, statusText: 'Down' });
    await answered();

    expect(checked()).toBe('en');
    expect(element.querySelector('.notice-error')?.textContent).toBe(
      'The server failed; its log says why.',
    );
  });

  it('offers nothing to pick without settings', async () => {
    create();
    flushProblem(http.expectOne('/api/settings'), 404, 'Settings are not configured.');
    await fixture.whenStable();

    expect(radios().every((radio) => radio.disabled)).toBe(true);
    expect(element.querySelector('app-load-problem .text')?.textContent).toBe(
      'Nothing to choose: there are no settings yet.',
    );
    expect(element.querySelector('app-load-problem button')?.textContent?.trim()).toBe(
      'Import a configuration',
    );
  });

  it('says when the settings cannot be read and reads them again on Retry', async () => {
    create();
    http.expectOne('/api/settings').flush(null, { status: 0, statusText: '' });
    await fixture.whenStable();

    expect(element.querySelector('[role=alert]')?.textContent).toContain(
      'The server is not reachable.',
    );
    element.querySelector<HTMLButtonElement>('[role=alert] button')!.click();
    TestBed.tick();
    http.expectOne('/api/settings').flush(SETTINGS);
    await fixture.whenStable();

    expect(checked()).toBe('en');
  });
});
