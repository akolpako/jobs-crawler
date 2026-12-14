import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { Pipeline } from '../api/pipeline';
import { attention, PIPELINE } from '../pipeline/test-data';
import { SettingsPage } from './settings-page';

@Component({ template: '' })
class Blank {}

describe('SettingsPage', () => {
  let fixture: ComponentFixture<SettingsPage>;
  let http: HttpTestingController;
  let element: HTMLElement;

  async function open(url: string, pipeline: Pipeline): Promise<void> {
    TestBed.configureTestingModule({
      providers: [provideHttpClientTesting(), provideRouter([{ path: '**', component: Blank }])],
    });
    http = TestBed.inject(HttpTestingController);
    await TestBed.inject(Router).navigateByUrl(url);
    fixture = TestBed.createComponent(SettingsPage);
    element = fixture.nativeElement;
    TestBed.tick();
    http.expectOne('/api/pipeline').flush(pipeline);
    await fixture.whenStable();
  }

  afterEach(() => http.verify());

  function nav(): string[] {
    return [...element.querySelectorAll('nav > *')].map((entry) =>
      [...(entry.children.length ? entry.children : [entry])]
        .map((part) => part.textContent?.trim() ?? '')
        .filter((text) => text !== '')
        .join(' '),
    );
  }

  it('puts Proposals first, then groups what the search uses, the data, the AI and the language, the open one marked', async () => {
    await open('/settings/sources', PIPELINE);

    expect(nav()).toEqual([
      'Proposals',
      'Search',
      'Criteria',
      'Sources',
      'Title filter',
      'Schedule',
      'Data',
      'Places',
      'Export / import',
      'General',
      'AI',
      'Language',
    ]);
    expect(element.querySelector('[aria-current=page] .name')?.textContent).toBe('Sources');
  });

  it('shows on Places how many of them wait for the user', async () => {
    await open('/settings/places', {
      ...PIPELINE,
      attention: [attention({ kind: 'places_waiting', unrecognisedPlaces: 3, duplicatePlaces: 1 })],
    });

    expect(nav().at(-5)).toBe('Places 4');
    expect(element.querySelector('[aria-current=page] .name')?.textContent).toBe('Places');
  });

  it('shows on Proposals how many of them wait for the answer', async () => {
    await open('/settings/proposals', {
      ...PIPELINE,
      attention: [attention({ kind: 'proposals_waiting', waiting: 2 })],
    });

    expect(nav()[0]).toBe('Proposals 2');
    expect(element.querySelector('[aria-current=page] .name')?.textContent).toBe('Proposals');
  });

  it('goes to the part clicked', async () => {
    await open('/settings/criteria', PIPELINE);

    [...element.querySelectorAll<HTMLButtonElement>('nav button')].at(-1)!.click();
    await fixture.whenStable();

    expect(TestBed.inject(Router).url).toBe('/settings/language');
  });

  it('folds how a part works into one hint, and gives Language none', async () => {
    await open('/settings/sources', PIPELINE);

    const hint = element.querySelector('app-stage-hint')!;
    expect(hint.textContent).toContain('How it works');
    expect(hint.textContent).toContain('The limits of a source are under More.');

    await TestBed.inject(Router).navigateByUrl('/settings/language');
    await fixture.whenStable();

    expect(element.querySelector('app-stage-hint')).toBeNull();
  });
});
