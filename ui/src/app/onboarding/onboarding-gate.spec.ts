import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { appWhenConfigured, OnboardingGate, onboardingWhenNeeded } from './onboarding-gate';

@Component({ template: '' })
class Blank {}

describe('The routes of Onboarding', () => {
  let http: HttpTestingController;
  let router: Router;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClientTesting(),
        provideRouter([
          { path: 'onboarding', canMatch: [onboardingWhenNeeded], component: Blank },
          {
            path: '',
            canMatch: [appWhenConfigured],
            children: [
              { path: 'digest', component: Blank },
              { path: 'review', component: Blank },
              { path: '**', redirectTo: 'digest' },
            ],
          },
        ]),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
  });

  afterEach(() => http.verify());

  async function navigate(url: string, answer?: { needed: boolean; vacancies: number } | 'down') {
    const done = router.navigateByUrl(url);
    await new Promise((resolve) => setTimeout(resolve));
    if (answer === 'down') {
      http.expectOne('/api/onboarding').flush(null, { status: 503, statusText: 'Down' });
    } else if (answer) {
      http.expectOne('/api/onboarding').flush(answer);
    }
    await done;
    return router.url;
  }

  it('opens Onboarding instead of any screen while there are no settings', async () => {
    expect(await navigate('/review', { needed: true, vacancies: 0 })).toBe('/onboarding');
  });

  it('opens the screen asked once there are settings', async () => {
    expect(await navigate('/review', { needed: false, vacancies: 12 })).toBe('/review');
  });

  it('sends Onboarding to Digest once there are settings', async () => {
    expect(await navigate('/onboarding', { needed: false, vacancies: 0 })).toBe('/digest');
  });

  it('asks the server once and keeps the answer for the next routes', async () => {
    await navigate('/onboarding', { needed: true, vacancies: 0 });

    expect(await navigate('/digest')).toBe('/onboarding');
  });

  it('opens the app once Onboarding has finished, without asking again', async () => {
    await navigate('/onboarding', { needed: true, vacancies: 0 });
    TestBed.inject(OnboardingGate).finished();

    expect(await navigate('/digest')).toBe('/digest');
  });

  it('opens the app when the server does not answer, and asks again on the next route', async () => {
    expect(await navigate('/review', 'down')).toBe('/review');

    expect(await navigate('/digest', { needed: true, vacancies: 0 })).toBe('/onboarding');
  });
});
