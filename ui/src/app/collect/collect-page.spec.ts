import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { Settings } from '../api/settings';
import { CollectPage } from './collect-page';
import { source } from './test-data';

const SETTINGS: Settings = {
  titleRules: { pass: [], fail: [], overrides: [] },
  companySuffixes: [],
  reevaluateDays: 60,
  dedupThreshold: 0.9,
  dedupLevelWords: ['senior'],
  dedupReferenceLabels: ['Job ID'],
  schedule: { enabled: true, cron: '0 0 6 * * *', zone: 'Europe/Zurich' },
  language: 'en',
  version: 1,
};

describe('CollectPage', () => {
  let fixture: ComponentFixture<CollectPage>;
  let http: HttpTestingController;
  let element: HTMLElement;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClientTesting(), provideRouter([{ path: '**', children: [] }])],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(CollectPage);
    element = fixture.nativeElement;
    TestBed.tick();
  });

  afterEach(() => http.verify());

  async function load(settings: Settings): Promise<void> {
    http.expectOne('/api/sources').flush([
      source('jobsch', {
        badge: { name: 'jobs.ch', letter: 'J', color: '#000' },
        requestsToday: 212,
      }),
      source('swissdevjobs', { enabled: false }),
    ]);
    http.expectOne('/api/settings').flush(settings);
    await fixture.whenStable();
  }

  it('shows the schedule in words with a link to change it', async () => {
    await load(SETTINGS);
    const hint = element.querySelector('app-stage-hint') as HTMLElement;

    expect(hint.querySelector('.note')?.textContent).toBe('on');
    expect(hint.textContent).toContain('Runs every day at 06:00.');
    expect(hint.textContent).toMatch(/Next run (today|tomorrow) 06:00\./);
    expect(hint.querySelector('a')?.getAttribute('href')).toBe('/settings/schedule');
  });

  it('marks an off schedule only in the title of its card, with the link to Settings', async () => {
    await load({ ...SETTINGS, schedule: { ...SETTINGS.schedule, enabled: false } });

    expect(
      [...(element.querySelector('app-stage-hint')?.querySelectorAll('p') ?? [])].map((p) =>
        p.textContent?.trim(),
      ),
    ).toEqual(['Change in Settings']);
  });

  it('shows the requests of each enabled source today', async () => {
    await load(SETTINGS);

    const rows = [...element.querySelectorAll('app-side-card li')];
    expect(
      rows.map((row) => [
        row.querySelector('span')?.textContent,
        row.querySelector('.use')?.getAttribute('title'),
      ]),
    ).toEqual([['jobs.ch', '212 of 400 requests today']]);
  });

  it('switches between runs and raw vacancies', async () => {
    await load(SETTINGS);
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate');

    (element.querySelectorAll('app-screen-nav button')[1] as HTMLButtonElement).click();

    expect(navigate).toHaveBeenCalledWith(['/collect', 'raw']);
  });
});
