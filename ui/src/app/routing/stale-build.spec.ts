import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router, withNavigationErrorHandler } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { isMissingChunk, PAGE_LOAD, reloadOnMissingChunk } from './stale-build';

@Component({ template: '' })
class Runs {}

const CHROMIUM =
  'Failed to fetch dynamically imported module: http://127.0.0.1:8731/chunk-e0qXP41N.js';
const FIREFOX =
  'error loading dynamically imported module: http://127.0.0.1:8731/chunk-e0qXP41N.js';
const SAFARI = 'Importing a module script failed.';

describe('reload on a missing chunk', () => {
  let loads: string[];
  let failure: Error;

  beforeEach(() => {
    loads = [];
    failure = new TypeError(CHROMIUM);
    TestBed.configureTestingModule({
      providers: [
        provideRouter(
          [
            { path: 'collect/runs', component: Runs },
            { path: 'collect/raw', loadComponent: () => Promise.reject(failure) },
          ],
          withNavigationErrorHandler(reloadOnMissingChunk),
        ),
        { provide: PAGE_LOAD, useValue: (url: string) => loads.push(url) },
      ],
    });
  });

  it('loads the target from the server when its chunk is gone', async () => {
    const harness = await RouterTestingHarness.create('/collect/runs');

    await harness.navigateByUrl('/collect/raw?run=L-1').catch(() => undefined);

    expect(loads).toEqual(['/collect/raw?run=L-1']);
  });

  it('stays on a page just loaded when its first navigation misses a chunk', async () => {
    const router = TestBed.inject(Router);

    await router.navigateByUrl('/collect/raw?run=L-1').catch(() => undefined);

    expect(loads).toEqual([]);
  });

  it('does not reload for another navigation error', async () => {
    failure = new Error('route guard failed');
    const harness = await RouterTestingHarness.create('/collect/runs');

    await harness.navigateByUrl('/collect/raw').catch(() => undefined);

    expect(loads).toEqual([]);
  });
});

describe('isMissingChunk', () => {
  it.each([CHROMIUM, FIREFOX, SAFARI])('knows the type error of a browser: %s', (message) => {
    expect(isMissingChunk(new TypeError(message))).toBe(true);
  });

  it('is false for another type error', () => {
    expect(isMissingChunk(new TypeError("Cannot read properties of null (reading 'id')"))).toBe(
      false,
    );
  });
});
