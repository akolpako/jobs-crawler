import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Title } from '@angular/platform-browser';
import { provideRouter, Router, TitleStrategy } from '@angular/router';
import { I18n } from '../i18n/i18n';
import { LanguageTitleStrategy, pageTitle } from './page-title';

@Component({ template: '' })
class Blank {}

describe('LanguageTitleStrategy', () => {
  let title: Title;

  beforeEach(async () => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([
          {
            path: 'runs',
            component: Blank,
            title: pageTitle(
              (t) => t.titles.runs,
              (t) => t.screens.collect,
            ),
          },
          { path: 'plain', component: Blank, title: 'Plain' },
          { path: 'own', component: Blank },
        ]),
        { provide: TitleStrategy, useExisting: LanguageTitleStrategy },
      ],
    });
    title = TestBed.inject(Title);
  });

  afterEach(() => document.documentElement.setAttribute('lang', 'en'));

  async function open(url: string): Promise<void> {
    await TestBed.inject(Router).navigateByUrl(url);
    TestBed.tick();
  }

  it('names the tab after the route', async () => {
    await open('/runs');

    expect(title.getTitle()).toBe('Runs · Collect · jobs-crawler');
  });

  it('names the tab in the new language as soon as the language changes', async () => {
    await open('/runs');

    await TestBed.inject(I18n).use('ru');
    TestBed.tick();

    expect(title.getTitle()).toBe('Запуски · Сбор · jobs-crawler');
  });

  it('leaves a title that is not of the catalog as it is', async () => {
    await open('/plain');

    await TestBed.inject(I18n).use('ru');
    TestBed.tick();

    expect(title.getTitle()).toBe('Plain');
  });

  it('leaves the tab to a page without a route title', async () => {
    await open('/runs');
    await open('/own');
    title.setTitle('Senior Engineer · Vacancy · jobs-crawler');

    await TestBed.inject(I18n).use('de');
    TestBed.tick();

    expect(title.getTitle()).toBe('Senior Engineer · Vacancy · jobs-crawler');
  });
});
