import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { Settings } from '../api/settings';
import { flushProblem } from '../api/problem-testing';
import { PIPELINE } from '../pipeline/test-data';
import { PAGE_LOAD } from '../routing/stale-build';
import { Confirmation } from '../shared/confirm/confirmation';
import { expectBusy, expectIdle } from '../api/write-testing';
import { CONFIG_PREVIEW, FULL_PREVIEW, NAMED_SOURCES } from './archive-testing';
import { I18n } from '../i18n/i18n';
import { ExportPage, RELOAD_MS } from './export-page';

@Component({ template: '' })
class Blank {}

const SETTINGS: Settings = {
  titleRules: { pass: ['java'], fail: [], overrides: [] },
  companySuffixes: [],
  reevaluateDays: 30,
  dedupThreshold: 0.9,
  dedupLevelWords: ['senior'],
  dedupReferenceLabels: ['Job ID'],
  schedule: { enabled: true, cron: '0 0 6 * * *', zone: 'Europe/Zurich' },
  scheduleRuns: true,
  language: 'en',
  version: 4,
};

const FULL_FILE = new File(['zip'], 'jobs-full-2026-11-20.zip', { type: 'application/zip' });
const CONFIG_FILE = new File(['zip'], 'jobs-config.zip', { type: 'application/x-zip-compressed' });

describe('ExportPage', () => {
  let fixture: ComponentFixture<ExportPage>;
  let http: HttpTestingController;
  let element: HTMLElement;
  let loads: string[];

  async function open(): Promise<void> {
    loads = [];
    TestBed.configureTestingModule({
      providers: [
        provideHttpClientTesting(),
        provideRouter([{ path: '**', component: Blank }]),
        { provide: PAGE_LOAD, useValue: (url: string) => loads.push(url) },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    await TestBed.inject(Router).navigateByUrl('/settings/export');
    fixture = TestBed.createComponent(ExportPage);
    element = fixture.nativeElement;
    TestBed.tick();
    http.expectOne('/api/pipeline').flush(PIPELINE);
  }

  async function opened(settings: Settings | 'none' | 'down' = SETTINGS): Promise<void> {
    await open();
    const request = http.expectOne('/api/settings');
    if (settings === 'none') flushProblem(request, 404, 'Settings are not configured');
    else if (settings === 'down') request.flush(null, { status: 503, statusText: 'Down' });
    else request.flush(settings);
    await fixture.whenStable();
  }

  async function turn(): Promise<void> {
    await new Promise((resolve) => setTimeout(resolve));
    TestBed.tick();
    await fixture.whenStable();
  }

  afterEach(() => {
    document.documentElement.setAttribute('lang', 'en');
    http
      .match('/api/pipeline')
      .forEach((request) => request.flush(null, { status: 503, statusText: 'Down' }));
    http.verify();
  });

  function words(part: Element | null | undefined): string {
    return part?.textContent?.replace(/\s+/g, ' ').trim() ?? '';
  }

  function button(text: string): HTMLButtonElement {
    const found = [...element.querySelectorAll<HTMLButtonElement>('button')].find(
      (b) => words(b) === text,
    );
    if (!found) throw new Error(`No button ${text}`);
    return found;
  }

  async function choose(file: File): Promise<void> {
    const input = element.querySelector<HTMLInputElement>('input[type=file]')!;
    Object.defineProperty(input, 'files', {
      value: { item: () => file, length: 1 },
      configurable: true,
    });
    input.dispatchEvent(new Event('change'));
    await turn();
  }

  async function previewed(file: File, preview = FULL_PREVIEW): Promise<void> {
    await choose(file);
    http.expectOne('/api/import/preview').flush(preview);
    await turn();
  }

  it('offers both downloads, named as the server names them', async () => {
    await opened();

    const links = [...element.querySelectorAll<HTMLAnchorElement>('a.btn')];
    expect(links.map((link) => link.getAttribute('href'))).toEqual([
      '/api/export?scope=config',
      '/api/export?scope=full',
    ]);
    expect(links.every((link) => link.hasAttribute('download'))).toBe(true);
    expect([...element.querySelectorAll('.file')].map((file) => words(file))).toEqual([
      expect.stringMatching(/^jobs-config-\d{4}-\d{2}-\d{2}\.zip$/),
      expect.stringMatching(/^jobs-full-\d{4}-\d{2}-\d{2}\.zip$/),
    ]);
  });

  it('cannot export a configuration before there are settings, and still imports', async () => {
    await opened('none');

    expect(button('Download').disabled).toBe(true);
    expect(words(element.querySelector('#no-config'))).toBe(
      'Nothing to export yet: there are no settings. Import a configuration below or start the server with a preset.',
    );
    expect(element.querySelector('a.btn')?.getAttribute('href')).toBe('/api/export?scope=full');
    expect(element.querySelector('input[type=file]')).not.toBeNull();
  });

  it('says when the settings cannot be read and reads them again on Try again', async () => {
    await opened('down');

    expect(words(element.querySelector('[role=alert] .text'))).toBe(
      'The server failed; its log says why.',
    );
    button('Try again').click();
    TestBed.tick();
    http.expectOne('/api/settings').flush(SETTINGS);
    await fixture.whenStable();
    expect(element.querySelector('[role=alert]')).toBeNull();
  });

  it('sends the chosen file to be checked as a zip and shows what it holds', async () => {
    await opened();

    await choose(CONFIG_FILE);
    const request = http.expectOne('/api/import/preview');
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toBe(CONFIG_FILE);
    expect(request.request.headers.get('Content-Type')).toBe('application/zip');
    expect(words(element.querySelector('[role=status]'))).toBe('Checking jobs-config.zip…');
    request.flush(CONFIG_PREVIEW);
    await turn();

    expect(words(element.querySelector('.chosen'))).toBe('jobs-config.zip');
    expect(words(element.querySelector('app-import-preview .what'))).toBe(
      'Imports the configuration. Vacancies, runs and places stay as they are.',
    );
  });

  const SWITCHING_ON = {
    ...CONFIG_PREVIEW,
    switchedOnSources: ['jobsch'],
    scheduleEnabled: true,
  };

  it('names the sites the import switches on, in the preview and in the question', async () => {
    await opened();
    await previewed(CONFIG_FILE, SWITCHING_ON);
    expect(element.querySelector('app-import-preview')).toBeNull();
    http.expectOne('/api/sources').flush(NAMED_SOURCES);
    await turn();
    const ask = vi.spyOn(TestBed.inject(Confirmation), 'ask');

    expect(words(element.querySelector('app-import-preview .switched-on'))).toBe(
      'The import switches on jobs.ch. It will be collected on the schedule by itself.',
    );
    button('Import the configuration…').click();
    await turn();
    expect(ask.mock.calls[0][0].text).toMatch(
      /The import switches on jobs\.ch\. It will be collected on the schedule by itself\.$/,
    );
    TestBed.inject(Confirmation).answer(false);
  });

  it('keeps the preview with the ids of the sites when their names cannot be read', async () => {
    await opened();
    await previewed(CONFIG_FILE, SWITCHING_ON);

    flushProblem(http.expectOne('/api/sources'), 503, 'The server failed');
    await turn();

    expect(words(element.querySelector('app-import-preview .switched-on'))).toContain(
      'The import switches on jobsch.',
    );
  });

  it('says why the server refuses a file and changes nothing', async () => {
    await opened();

    await choose(FULL_FILE);
    flushProblem(
      http.expectOne('/api/import/preview'),
      400,
      'towns.jsonl holds 1 documents, the manifest counts 2',
    );
    await turn();

    expect(words(element.querySelector('[role=alert]'))).toBe(
      'This file cannot be imported: towns.jsonl holds 1 documents, the manifest counts 2. Nothing was changed.',
    );
    expect(element.querySelector('app-import-preview')).toBeNull();
  });

  it('checks the same file again after the server did not answer', async () => {
    await opened();
    await choose(FULL_FILE);
    http.expectOne('/api/import/preview').error(new ProgressEvent('error'), { status: 0 });
    await turn();

    expect(words(element.querySelector('[role=alert]'))).toBe(
      'The server did not answer. Nothing was changed. Try again',
    );
    button('Try again').click();
    await turn();
    const again = http.expectOne('/api/import/preview');
    expect(again.request.body).toBe(FULL_FILE);
    again.flush(FULL_PREVIEW);
    await turn();
    expect(element.querySelector('app-import-preview')).not.toBeNull();
  });

  it('asks before a whole database with the counts of the preview', async () => {
    await opened();
    await previewed(FULL_FILE);

    button('Replace the database…').click();
    await turn();

    expect(TestBed.inject(Confirmation).question()?.title).toBe('Replace the whole database?');
    expect(TestBed.inject(Confirmation).question()?.text).toContain(
      'The 1 311 vacancies, 330 companies, 236 runs and everything else stored now are deleted',
    );
  });

  it('sends nothing when the question is answered with Cancel', async () => {
    await opened();
    await previewed(FULL_FILE);

    button('Replace the database…').click();
    await turn();
    TestBed.inject(Confirmation).answer(false);
    await turn();

    http.expectNone('/api/import');
    expect(element.querySelector('app-import-preview')).not.toBeNull();
  });

  it('sends the file again on yes and loads the app anew after a whole database', async () => {
    await opened();
    await previewed(FULL_FILE);
    button('Replace the database…').click();
    await turn();
    TestBed.inject(Confirmation).answer(true);
    await turn();
    vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'] });

    const request = http.expectOne('/api/import');
    expect(request.request.body).toBe(FULL_FILE);
    request.flush({
      scope: 'full',
      schemaVersion: 4,
      written: { vacancies: 1204, companies: 312, runs: 214 },
    });
    await Promise.resolve();
    await Promise.resolve();
    TestBed.tick();

    expect(words(element.querySelector('.notice-ok'))).toMatch(/The app reloads to show it…$/);
    expect(loads).toEqual([]);
    vi.advanceTimersByTime(RELOAD_MS);
    expect(loads).toEqual(['/settings/export']);
    vi.useRealTimers();
  });

  it('asks one question and sends one import for two presses, busy while it runs', async () => {
    await opened();
    await previewed(FULL_FILE);
    const ask = vi.spyOn(TestBed.inject(Confirmation), 'ask');

    button('Replace the database…').click();
    button('Replace the database…').click();
    await turn();
    TestBed.inject(Confirmation).answer(true);
    await turn();
    button('Replacing…').click();
    TestBed.tick();

    expect(ask).toHaveBeenCalledTimes(1);
    expectBusy(button('Replacing…'), button('Cancel'));
    flushProblem(http.expectOne('/api/import'), 409, 'A collection is already running: runs run-1');
    await turn();
    expectIdle(button('Replace the database…'), button('Cancel'));
  });

  it('keeps the preview with the reason when a collection runs', async () => {
    await opened();
    await previewed(FULL_FILE);
    button('Replace the database…').click();
    await turn();
    TestBed.inject(Confirmation).answer(true);
    await turn();

    flushProblem(http.expectOne('/api/import'), 409, 'A collection is already running: runs run-1');
    await turn();

    expect(words(element.querySelector('app-import-preview [role=alert]'))).toBe(
      'A collection is already running: runs run-1. Nothing was changed; import when it has finished.',
    );
    expect(button('Replace the database…').disabled).toBe(false);
  });

  it('says what a configuration import wrote and reads the settings again', async () => {
    await opened();
    await previewed(CONFIG_FILE, CONFIG_PREVIEW);
    button('Import the configuration…').click();
    await turn();
    TestBed.inject(Confirmation).answer(true);
    await turn();

    http.expectOne('/api/import').flush({
      scope: 'config',
      schemaVersion: 4,
      written: { settings: 1, sources: 3, criteria: 1, companies: 2 },
    });
    await new Promise((resolve) => setTimeout(resolve));
    TestBed.tick();
    http.expectOne('/api/settings').flush(SETTINGS);
    http.expectOne('/api/pipeline').flush(PIPELINE);
    await fixture.whenStable();

    expect(words(element.querySelector('.notice-ok'))).toBe(
      'Imported the configuration: the settings and 3 sources replaced, the criteria saved as version 8 (86 evaluated vacancies go back to the checks), 2 companies added.',
    );
    expect(loads).toEqual([]);
  });

  it('switches the interface to the language of an imported configuration', async () => {
    await opened();
    await previewed(CONFIG_FILE, CONFIG_PREVIEW);
    button('Import the configuration…').click();
    await turn();
    TestBed.inject(Confirmation).answer(true);
    await turn();

    http.expectOne('/api/import').flush({
      scope: 'config',
      schemaVersion: 4,
      written: { settings: 1, sources: 3, criteria: 1, companies: 2 },
    });
    await new Promise((resolve) => setTimeout(resolve));
    TestBed.tick();
    http.expectOne('/api/settings').flush({ ...SETTINGS, language: 'de' });
    http.expectOne('/api/pipeline').flush(PIPELINE);
    await vi.waitFor(() => expect(TestBed.inject(I18n).language()).toBe('de'));
    await fixture.whenStable();

    expect(document.documentElement.lang).toBe('de');
    expect(words(element.querySelector('h2'))).toBe('Export / Import');
  });

  it('reads in Russian when the interface is Russian', async () => {
    await opened();

    await TestBed.inject(I18n).use('ru');
    await fixture.whenStable();

    expect(words(element.querySelector('h2'))).toBe('Выгрузка и загрузка');
    expect([...element.querySelectorAll('h4')].map((h) => words(h))).toEqual([
      'Конфигурация',
      'Вся база',
    ]);
    expect(words(element.querySelector('.chosen'))).toBe('Архив .zip из выгрузки');
  });

  it('says what a configuration import wrote in Russian', async () => {
    await opened();
    await TestBed.inject(I18n).use('ru');
    await previewed(CONFIG_FILE, CONFIG_PREVIEW);
    button('Загрузить конфигурацию…').click();
    await turn();
    TestBed.inject(Confirmation).answer(true);
    await turn();

    http.expectOne('/api/import').flush({
      scope: 'config',
      schemaVersion: 4,
      written: { settings: 1, sources: 3, criteria: 1, companies: 2 },
    });
    await new Promise((resolve) => setTimeout(resolve));
    TestBed.tick();
    http.expectOne('/api/settings').flush({ ...SETTINGS, language: 'ru' });
    http.expectOne('/api/pipeline').flush(PIPELINE);
    await fixture.whenStable();

    expect(words(element.querySelector('.notice-ok'))).toBe(
      'Конфигурация загружена: настройки и 3 источника заменены, критерии сохранены как версия 8 (к проверкам возвращаются оценённые вакансии: 86), добавлено компаний: 2.',
    );
  });
});
