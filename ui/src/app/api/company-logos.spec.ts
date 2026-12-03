import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ApplicationRef } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { CompanyLogos } from './company-logos';

describe('CompanyLogos', () => {
  let http: HttpTestingController;
  let logos: CompanyLogos;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    logos = TestBed.inject(CompanyLogos);
  });

  afterEach(() => http.verify());

  it('asks nothing until the shell loads it', () => {
    TestBed.tick();

    http.expectNone('/api/companies/logos');
    expect(logos.logo('c1')).toBeNull();
  });

  it('gives the address of the logo of a company that has one', async () => {
    logos.load();
    TestBed.tick();
    http.expectOne('/api/companies/logos').flush(['c1', 'c/7']);
    await TestBed.inject(ApplicationRef).whenStable();

    expect(logos.logo('c1')).toBe('/api/companies/c1/logo');
    expect(logos.logo('c/7')).toBe('/api/companies/c%2F7/logo');
    expect(logos.logo('c2')).toBeNull();
    expect(logos.logo(null)).toBeNull();
  });

  it('leaves every company with its initials when the list does not load', async () => {
    logos.load();
    TestBed.tick();
    http.expectOne('/api/companies/logos').flush(null, { status: 503, statusText: 'Down' });
    await TestBed.inject(ApplicationRef).whenStable();

    expect(logos.logo('c1')).toBeNull();
  });
});
