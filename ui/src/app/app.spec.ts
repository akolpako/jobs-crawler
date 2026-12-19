import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ApplicationRef, Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, ResolveEnd, Route, Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { filter, firstValueFrom } from 'rxjs';
import { App } from './app';
import { appWhenConfigured, onboardingWhenNeeded } from './onboarding/onboarding-gate';
import { I18n } from './i18n/i18n';
import { attention, PIPELINE } from './pipeline/test-data';
import { discardUnsavedChanges, HasUnsavedChanges } from './routing/unsaved-changes';
import { Confirmation } from './shared/confirm/confirmation';
import { Question } from './shared/confirm/question';
import { tipOf } from './shared/tip/tip-testing';

@Component({ template: '' })
class Blank {}

@Component({ template: '' })
class EditedCompany implements HasUnsavedChanges {
  readonly unsavedChanges = signal(1);
}

describe('App', () => {
  let http: HttpTestingController;

  async function open(url: string): Promise<HTMLElement> {
    TestBed.configureTestingModule({
      providers: [provideHttpClientTesting(), provideRouter([{ path: '**', component: Blank }])],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(App);
    await TestBed.inject(Router).navigateByUrl(url);
    TestBed.tick();
    flushLogos();
    http
      .match('/api/pipeline')
      .forEach((request) => request.flush(null, { status: 503, statusText: 'Down' }));
    await fixture.whenStable();
    return fixture.nativeElement;
  }

  /** The shell reads once which companies have a logo; none here. */
  function flushLogos(): void {
    http.match('/api/companies/logos').forEach((request) => request.flush([]));
  }

  afterEach(() => http.verify());

  it('puts the screen in the main landmark and moves the focus there from the first link', async () => {
    const element = await open('/settings/title-rules');
    document.body.append(element);

    const skip = element.querySelector('a') as HTMLAnchorElement;
    skip.click();

    expect(skip.textContent?.trim()).toBe('Skip to content');
    expect(document.activeElement).toBe(element.querySelector('[role=main]'));
    expect(element.querySelector('[role=main] ng-component')).not.toBeNull();
    element.remove();
  });

  it('links Digest, Companies and Settings from the rail', async () => {
    const element = await open('/settings/title-rules');

    const links = [...element.querySelectorAll('app-rail a:not(.logo)')].map((link) => [
      link.textContent?.trim(),
      link.getAttribute('href'),
    ]);
    expect(links).toEqual([
      ['Digest', '/digest'],
      ['Companies', '/companies'],
      ['Settings', '/settings'],
    ]);
    expect(element.querySelector('app-rail [aria-current]')?.textContent?.trim()).toBe('Settings');
    expect(element.querySelector('app-rail .rail-n')).toBeNull();
  });

  it('shows on Settings how many places wait for the user', async () => {
    TestBed.configureTestingModule({
      providers: [provideHttpClientTesting(), provideRouter([{ path: '**', component: Blank }])],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(App);
    await TestBed.inject(Router).navigateByUrl('/digest');
    TestBed.tick();
    flushLogos();
    http.expectOne('/api/pipeline').flush({
      ...PIPELINE,
      attention: [attention({ kind: 'places_waiting', unrecognisedPlaces: 2, duplicatePlaces: 1 })],
    });
    await fixture.whenStable();
    const settings = (fixture.nativeElement as HTMLElement).querySelector(
      'app-rail a[href="/settings"]',
    );

    expect(settings?.querySelector('.rail-n')?.textContent).toBe('3');
    expect(tipOf(settings!)).toBe('Settings: 3 wait for you: 3 places');
  });

  it('shows on Settings the places and the proposals that wait, together', async () => {
    TestBed.configureTestingModule({
      providers: [provideHttpClientTesting(), provideRouter([{ path: '**', component: Blank }])],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(App);
    await TestBed.inject(Router).navigateByUrl('/digest');
    TestBed.tick();
    flushLogos();
    http.expectOne('/api/pipeline').flush({
      ...PIPELINE,
      attention: [
        attention({ kind: 'places_waiting', unrecognisedPlaces: 3, duplicatePlaces: 1 }),
        attention({ kind: 'proposals_waiting', waiting: 2 }),
      ],
    });
    await fixture.whenStable();
    const settings = (fixture.nativeElement as HTMLElement).querySelector(
      'app-rail a[href="/settings"]',
    );

    expect(settings?.querySelector('.rail-n')?.textContent).toBe('6');
    expect(tipOf(settings!)).toBe('Settings: 6 wait for you: 4 places, 2 proposals');
  });

  it('names the rail and what waits in the language of the interface', async () => {
    TestBed.configureTestingModule({
      providers: [provideHttpClientTesting(), provideRouter([{ path: '**', component: Blank }])],
    });
    http = TestBed.inject(HttpTestingController);
    await TestBed.inject(I18n).use('ru');
    const fixture = TestBed.createComponent(App);
    await TestBed.inject(Router).navigateByUrl('/review');
    TestBed.tick();
    flushLogos();
    http.expectOne('/api/pipeline').flush({
      ...PIPELINE,
      attention: [
        attention({ kind: 'places_waiting', unrecognisedPlaces: 1, duplicatePlaces: 0 }),
        attention({ kind: 'proposals_waiting', waiting: 2 }),
      ],
    });
    await fixture.whenStable();
    const element: HTMLElement = fixture.nativeElement;

    expect(tipOf(element.querySelector('app-rail a[href="/settings"]')!)).toBe(
      'Настройки: ждут вас: 3 (1 место, 2 предложения)',
    );
    expect(element.querySelector('app-rail')?.getAttribute('aria-label')).toBe('Главное меню');
    expect(element.querySelector('[aria-current=page] .word')?.textContent).toBe('Просмотр');
    document.documentElement.setAttribute('lang', 'en');
  });

  it('shows Onboarding alone: no rail, no strip', async () => {
    const element = await open('/onboarding');

    expect(element.querySelector('app-rail')).toBeNull();
    expect(element.querySelector('app-pipeline')).toBeNull();
    expect(element.querySelector('.app')?.classList).toContain('bare');
    expect(element.querySelector('router-outlet')).not.toBeNull();
  });

  it('builds Onboarding once, also while the next screen loads', async () => {
    let built = 0;
    @Component({ selector: 'app-counted-onboarding', template: '' })
    class CountedOnboarding {
      constructor() {
        built++;
      }
    }
    let loaded!: () => void;
    const chunk = new Promise<typeof Blank>((resolve) => (loaded = () => resolve(Blank)));
    TestBed.configureTestingModule({
      providers: [
        provideHttpClientTesting(),
        provideRouter([
          { path: 'onboarding', component: CountedOnboarding },
          { path: 'digest', loadComponent: () => chunk },
        ]),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const router = TestBed.inject(Router);
    const fixture = TestBed.createComponent(App);
    const element: HTMLElement = fixture.nativeElement;
    await router.navigateByUrl('/onboarding');
    TestBed.tick();
    flushLogos();

    const resolved = firstValueFrom(router.events.pipe(filter((e) => e instanceof ResolveEnd)));
    const opened = router.navigateByUrl('/digest');
    await resolved;
    TestBed.tick();
    const railAroundOnboarding = element.querySelector('app-rail');
    loaded();
    await opened;
    TestBed.tick();
    http.match('/api/pipeline').forEach((request) => request.flush(PIPELINE));
    await fixture.whenStable();

    expect(built).toBe(1);
    expect(railAroundOnboarding).toBeNull();
    expect(element.querySelector('app-rail')).not.toBeNull();
    expect(element.querySelector('[role=main] ng-component')).not.toBeNull();
  });

  it('shows the strip with the open stage on a stage screen', async () => {
    const element = await open('/collect/raw');

    const stages = [...element.querySelectorAll('app-pipeline li.stage a')].map((a) =>
      a.getAttribute('href'),
    );
    expect(stages).toEqual(['/collect', '/evaluate', '/review', '/prepare', '/applied']);
    expect(element.querySelector('app-pipeline [aria-current=page]')?.getAttribute('href')).toBe(
      '/collect',
    );
    expect(element.querySelector('app-rail [aria-current]')).toBeNull();
  });

  it('shows the open question over the screen and passes the answer on', async () => {
    const element = await open('/collect');
    const confirmation = TestBed.inject(Confirmation);
    const answer = confirmation.ask({
      title: 'Merge the two vacancies?',
      text: '',
      confirm: 'Merge',
    });
    await TestBed.inject(ApplicationRef).whenStable();

    expect(element.querySelector('app-confirm h2')?.textContent).toBe('Merge the two vacancies?');
    element.querySelectorAll<HTMLButtonElement>('app-confirm button')[1].click();
    await TestBed.inject(ApplicationRef).whenStable();

    expect(await answer).toBe(true);
    expect(element.querySelector('app-confirm')).toBeNull();
  });

  it('shows the frame only once the first screen is known', async () => {
    TestBed.configureTestingModule({
      providers: [provideHttpClientTesting(), provideRouter([{ path: '**', component: Blank }])],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(App);
    TestBed.tick();
    const frame = fixture.nativeElement.querySelector('.app') as HTMLElement;

    expect(frame.classList).toContain('pending');

    await TestBed.inject(Router).navigateByUrl('/onboarding');
    TestBed.tick();

    expect(frame.classList).not.toContain('pending');
    expect(frame.classList).toContain('bare');
    flushLogos();
    http.match('/api/pipeline').forEach((request) => request.flush(PIPELINE));
  });

  it('has no strip on the Digest', async () => {
    const element = await open('/digest');

    expect(element.querySelector('app-pipeline')).toBeNull();
    expect(element.querySelector('.work')?.classList).toContain('no-top');
  });
});

describe('routes', () => {
  let asked: string[];

  beforeEach(() => {
    asked = [];
  });

  function cancel(question: Question): Promise<boolean> {
    asked.push(question.title);
    return Promise.resolve(false);
  }

  it('open on the Digest and send unknown addresses there', async () => {
    const { screens } = await import('./app.routes');

    expect(screens[0]).toMatchObject({ path: '', redirectTo: 'digest' });
    expect(screens.at(-1)).toMatchObject({ path: '**', redirectTo: 'digest' });
  });

  it('open Onboarding outside the shell, and the screens only past its gate', async () => {
    const { routes, screens } = await import('./app.routes');

    expect(routes).toEqual([
      expect.objectContaining({ path: 'onboarding', canMatch: [onboardingWhenNeeded] }),
      { path: '', canMatch: [appWhenConfigured], children: screens },
    ]);
  });

  it('ask before a page with drafts goes', async () => {
    const { screens } = await import('./app.routes');
    const guarded = (list: readonly Route[], prefix = ''): string[] =>
      list.flatMap((route) => [
        ...(route.canDeactivate?.includes(discardUnsavedChanges) ? [prefix + route.path] : []),
        ...guarded(route.children ?? [], `${prefix}${route.path}/`),
      ]);

    expect(guarded(screens)).toEqual([
      'companies',
      'settings/criteria',
      'settings/sources',
      'settings/schedule',
      'settings/title-rules',
      'settings/ai',
    ]);
  });

  it('ask before the edited company gives way to another one', async () => {
    const { screens } = await import('./app.routes');
    const companies = screens.find((route) => route.path === 'companies')!;
    TestBed.configureTestingModule({
      providers: [
        provideRouter([{ ...companies, loadComponent: undefined, component: EditedCompany }]),
        { provide: Confirmation, useValue: { ask: cancel } },
      ],
    });
    const harness = await RouterTestingHarness.create('/companies?id=a');

    await harness.navigateByUrl('/companies?id=b');

    expect(asked).toEqual(['Discard 1 unsaved change?']);
    expect(TestBed.inject(Router).url).toBe('/companies?id=a');
  });
});
