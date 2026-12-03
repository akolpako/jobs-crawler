import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { injectBackLink } from './back-link';

@Component({ template: '' })
class ListStub {}

@Component({ template: '' })
class VacancyStub {
  readonly back = injectBackLink();
}

describe('injectBackLink', () => {
  async function open(...urls: string[]): Promise<{ url: string; screen: string }> {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([
          { path: 'vacancy/:id', component: VacancyStub },
          { path: '**', component: ListStub },
        ]),
      ],
    });
    const harness = await RouterTestingHarness.create();
    let page: VacancyStub | null = null;
    for (const url of urls) page = (await harness.navigateByUrl(url)) as VacancyStub;
    const back = page!.back;
    return { url: TestBed.inject(Router).serializeUrl(back.url), screen: back.screen };
  }

  it('leads to the list the app came from, with its query', async () => {
    expect(await open('/evaluate?view=rated&id=v1', '/vacancy/v1')).toEqual({
      url: '/evaluate?view=rated&id=v1',
      screen: 'Evaluate',
    });
  });

  it('keeps the list when the page moves on to another vacancy', async () => {
    expect(await open('/review?list=b', '/vacancy/v1', '/vacancy/v2')).toEqual({
      url: '/review?list=b',
      screen: 'Review',
    });
  });

  it('leads to Review when the page opened first', async () => {
    expect(await open('/vacancy/v1')).toEqual({ url: '/review', screen: 'Review' });
  });
});
