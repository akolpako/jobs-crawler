import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ApplicationInitStatus } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { OnboardingGate } from '../onboarding/onboarding-gate';
import { I18n } from './i18n';
import { provideI18n } from './provide-i18n';

const DOWN = { status: 503, statusText: 'Down' };

describe('The language the app starts in', () => {
  let http: HttpTestingController;
  let start: ApplicationInitStatus;
  let i18n: I18n;

  beforeEach(() => {
    localStorage.setItem('jobs.language', 'ru');
    TestBed.configureTestingModule({ providers: [provideHttpClientTesting(), provideI18n()] });
    http = TestBed.inject(HttpTestingController);
    start = TestBed.inject(ApplicationInitStatus);
    i18n = TestBed.inject(I18n);
  });

  afterEach(() => {
    http.verify();
    document.documentElement.setAttribute('lang', 'en');
    localStorage.clear();
  });

  const settingsRead = () => vi.waitFor(() => http.expectOne('/api/settings'));

  it('is English on a database without settings, which are not asked for', async () => {
    http.expectOne('/api/onboarding').flush({ needed: true, vacancies: 0 });
    await start.donePromise;

    http.expectNone('/api/settings');
    expect(i18n.language()).toBe('en');
  });

  it('is that of the settings, loaded before the app is drawn', async () => {
    http.expectOne('/api/onboarding').flush({ needed: false, vacancies: 12 });
    const settings = await settingsRead();
    expect(start.done).toBe(false);

    settings.flush({ language: 'de' });
    await start.donePromise;

    expect(i18n.language()).toBe('de');
  });

  it('leaves the answer about Onboarding to the routes, so the server is asked once', async () => {
    http.expectOne('/api/onboarding').flush({ needed: false, vacancies: 12 });
    (await settingsRead()).flush({ language: 'de' });
    await start.donePromise;

    expect(await TestBed.inject(OnboardingGate).read()).toEqual({ needed: false, vacancies: 12 });
  });

  it('is that of the settings when the question about Onboarding fails', async () => {
    http.expectOne('/api/onboarding').flush(null, DOWN);
    (await settingsRead()).flush({ language: 'de' });
    await start.donePromise;

    expect(i18n.language()).toBe('de');
  });

  it('is the one last read when the server answers neither', async () => {
    http.expectOne('/api/onboarding').flush(null, DOWN);
    (await settingsRead()).flush(null, DOWN);
    await start.donePromise;

    expect(i18n.language()).toBe('ru');
  });
});
