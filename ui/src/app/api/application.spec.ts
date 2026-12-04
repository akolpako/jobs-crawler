import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ApplicationQuery } from './application';
import { JobsApi } from './jobs-api';

describe('JobsApi.applications', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  function asked(query: ApplicationQuery): string {
    TestBed.runInInjectionContext(() => TestBed.inject(JobsApi).applications(() => query));
    TestBed.tick();
    const read = http.expectOne((request) => request.url === '/api/applications');
    return read.request.urlWithParams;
  }

  it.each<[ApplicationQuery, string]>([
    [{ segment: 'open', q: '', page: 0 }, '/api/applications?segment=open&page=0'],
    [
      { segment: 'all', q: '  brisago ', page: 2 },
      '/api/applications?segment=all&q=brisago&page=2',
    ],
    [
      { segment: 'follow_up', q: 'pay', around: 'a1' },
      '/api/applications?segment=follow_up&q=pay&around=a1',
    ],
    [
      { segment: 'open', q: '', aroundVacancy: 'v1' },
      '/api/applications?segment=open&aroundVacancy=v1',
    ],
  ])('asks %o as %s', (query, url) => {
    expect(asked(query)).toBe(url);
  });
});
