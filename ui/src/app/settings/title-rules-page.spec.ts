import {
  HttpTestingController,
  provideHttpClientTesting,
  TestRequest,
} from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Settings, TitleAudit } from '../api/settings';
import { toWords } from './rebase';
import { TitleRulesPage } from './title-rules-page';
import { I18n } from '../i18n/i18n';
import { flushProblem } from '../api/problem-testing';
import { questionOnLeaving } from '../routing/unsaved-changes-testing';
import {
  expectFocusInSaveBar,
  expectSaveBarIdle,
  pressSaveTwice,
} from '../shared/save-bar/save-bar-testing';

const SETTINGS: Settings = {
  titleRules: { pass: ['java', 'entwickler'], fail: ['junior', 'praktik*'], overrides: ['java'] },
  companySuffixes: ['AG', 'GmbH'],
  reevaluateDays: 60,
  dedupThreshold: 0.9,
  dedupLevelWords: ['senior'],
  dedupReferenceLabels: ['Job ID'],
  schedule: { enabled: true, cron: '0 0 7 * * *', zone: 'Europe/Zurich' },
  scheduleRuns: true,
  language: 'en',
  version: 3,
};

const AUDIT: TitleAudit = {
  titles: 3,
  passing: 1,
  pass: [
    {
      word: 'java',
      passed: 1,
      unique: 1,
      outcomes: { green: 1, yellow: 0, red: 0, filtered: 0, unrated: 0 },
    },
  ],
  fail: [{ word: 'junior', rejected: 1, sole: 1 }],
  nearPasses: [
    { id: 'vacancy-2', title: 'Junior Java Developer', passWords: ['java'], failWords: ['junior'] },
  ],
};

describe('toWords', () => {
  it('drops blank lines and surrounding spaces', () => {
    expect(toWords('  java \n\n entwickler\n')).toEqual(['java', 'entwickler']);
  });
});

describe('TitleRulesPage', () => {
  let fixture: ComponentFixture<TitleRulesPage>;
  let http: HttpTestingController;
  let element: HTMLElement;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(TitleRulesPage);
    element = fixture.nativeElement;
    TestBed.tick();
  });

  afterEach(() => {
    document.documentElement.setAttribute('lang', 'en');
    http.verify();
  });

  async function load(): Promise<void> {
    http.expectOne('/api/settings').flush(SETTINGS);
    http.expectOne('/api/title-rules/audit').flush(AUDIT);
    await fixture.whenStable();
  }

  /** `whenStable` would wait for the request of the count, so the caller answers it first. */
  function leave(area: HTMLTextAreaElement): void {
    area.dispatchEvent(new Event('change'));
    TestBed.tick();
  }

  function previewRequest(): Promise<TestRequest> {
    return vi.waitFor(() => {
      TestBed.tick();
      return http.expectOne({ method: 'POST', url: '/api/title-rules/preview' });
    });
  }

  async function answerAuditAgain(): Promise<void> {
    const request = await vi.waitFor(() => {
      TestBed.tick();
      return http.expectOne('/api/title-rules/audit');
    });
    request.flush(AUDIT);
    await fixture.whenStable();
  }

  function textareas(): HTMLTextAreaElement[] {
    return [...element.querySelectorAll('textarea')];
  }

  async function type(area: HTMLTextAreaElement, text: string): Promise<void> {
    area.value = text;
    area.dispatchEvent(new Event('input'));
    await fixture.whenStable();
  }

  /** `whenStable` waits for open requests, so the caller answers the request first. */
  function save(): Promise<TestRequest> {
    element.querySelector<HTMLButtonElement>('app-save-bar button.primary')!.click();
    return vi.waitFor(() => http.expectOne({ method: 'PUT', url: '/api/settings' }));
  }

  it('shows one word per line', async () => {
    await load();

    expect(textareas().map((area) => area.value)).toEqual([
      'java\nentwickler',
      'junior\npraktik*',
      'java',
    ]);
  });

  it('reads in Russian when the interface is Russian', async () => {
    await load();

    await TestBed.inject(I18n).use('ru');
    await fixture.whenStable();

    expect(element.querySelector('h2')?.textContent).toBe('Фильтр названий');
    expect([...element.querySelectorAll('.field-label')].map((l) => l.textContent)).toEqual([
      'Слова пропуска',
      'Слова отказа',
      'Исключения',
    ]);
    expect(element.querySelector('app-title-audit h3')?.textContent).toBe('Что делают слова');
    expect(element.querySelector('app-title-audit .sum')?.textContent?.trim()).toBe(
      'Сохранённые слова сейчас судят 3 сохранённых заголовка, проходят: 1. Заголовок засчитывается слову отказа, только если в нём есть слово пропуска.',
    );
  });

  it('saves the edited words with the other settings unchanged', async () => {
    await load();
    await type(textareas()[1], 'junior\n\n  intern \npraktik*');

    const request = await save();

    expect(request.request.body).toEqual({
      titleRules: {
        pass: ['java', 'entwickler'],
        fail: ['junior', 'intern', 'praktik*'],
        overrides: ['java'],
      },
      companySuffixes: ['AG', 'GmbH'],
      reevaluateDays: 60,
      dedupThreshold: 0.9,
      dedupLevelWords: ['senior'],
      dedupReferenceLabels: ['Job ID'],
      schedule: { enabled: true, cron: '0 0 7 * * *', zone: 'Europe/Zurich' },
      scheduleRuns: true,
      language: 'en',
      version: 3,
    });
    request.flush(request.request.body);
    await answerAuditAgain();
  });

  describe('pressed twice while it runs', () => {
    const sent = () => vi.waitFor(() => http.expectOne({ method: 'PUT', url: '/api/settings' }));

    async function typedInDocument(): Promise<void> {
      await load();
      document.body.appendChild(element);
      await type(textareas()[1], 'junior\nintern');
    }

    afterEach(() => element.remove());

    it('sends one request, keeps the focus on Save and the words after a 500', async () => {
      await typedInDocument();

      const put = await pressSaveTwice(element, sent);
      put.flush(null, { status: 500, statusText: 'Down' });

      await expectSaveBarIdle(element);
      expect(textareas()[1].value).toBe('junior\nintern');
    });

    it('leaves the focus in the bar after a 409', async () => {
      await typedInDocument();

      const put = await pressSaveTwice(element, sent);
      flushProblem(put, 409, 'Settings changed since it was read, or is gone');
      await fixture.whenStable();

      expectFocusInSaveBar(element);
      expect(textareas()[1].value).toBe('junior\nintern');
    });
  });

  it('shows why the server refused the words', async () => {
    await load();
    await type(textareas()[0], 'ja*va');
    flushProblem(await save(), 400, "Invalid settings: Invalid word in pass: 'ja*va'.");
    await fixture.whenStable();

    expect(element.querySelector('[aria-live]')?.textContent).toContain(
      "Invalid word in pass: 'ja*va'.",
    );
  });

  it('keeps the typed words over a stale save and puts them on top of the stored ones', async () => {
    await load();
    await type(textareas()[0], 'java\nentwickler\nkotlin');
    flushProblem(await save(), 409, 'Settings changed since it was read, or is gone');
    await fixture.whenStable();

    expect(textareas()[0].value).toBe('java\nentwickler\nkotlin');
    const line = element.querySelector('app-save-bar app-save-conflict')!;
    expect(line.querySelector('.text')?.textContent).toBe(
      'Settings changed since it was read, or is gone',
    );

    line.querySelector('button')!.click();
    const theirs = {
      pass: ['java', 'developer'],
      fail: ['junior'],
      overrides: ['java'],
    };
    await vi.waitFor(() =>
      http.expectOne('/api/settings').flush({ ...SETTINGS, titleRules: theirs, version: 4 }),
    );
    const preview = await previewRequest();
    preview.flush({ returns: 0, rejects: 0 });
    await answerAuditAgain();

    expect(textareas().map((area) => area.value)).toEqual([
      'java\ndeveloper\nkotlin',
      'junior',
      'java',
    ]);
    const request = await save();
    expect(request.request.body.version).toBe(4);
    request.flush(request.request.body);
    await answerAuditAgain();
  });

  it('keeps the way to the stored words when the typed ones are undone after a stale save', async () => {
    await load();
    await type(textareas()[0], 'java\nentwickler\nkotlin');
    flushProblem(await save(), 409, 'Settings changed since it was read, or is gone');
    await fixture.whenStable();

    await type(textareas()[0], 'java\nentwickler');

    expect(element.querySelector('app-save-bar app-save-conflict button')).not.toBeNull();
    expect(element.querySelector('app-save-bar .what')).toBeNull();
  });

  it('says when the database has no settings', async () => {
    flushProblem(http.expectOne('/api/settings'), 404, 'Settings are not configured yet');
    flushProblem(http.expectOne('/api/title-rules/audit'), 409, 'Settings are not configured');
    await fixture.whenStable();

    expect(element.querySelector('[role=alert]')?.textContent).toContain(
      'Settings are not configured yet',
    );
  });

  describe('audit', () => {
    it('shows what the saved words do', async () => {
      await load();

      expect(element.querySelector('app-title-audit')?.textContent).toContain(
        'Junior Java Developer',
      );
    });

    it('counts what the draft changes once a field is left', async () => {
      await load();
      await type(textareas()[1], 'praktik*');
      leave(textareas()[1]);
      const request = await previewRequest();

      expect(request.request.body).toEqual({
        pass: ['java', 'entwickler'],
        fail: ['praktik*'],
        overrides: ['java'],
      });
      request.flush({ returns: 1, rejects: 0 });
      await fixture.whenStable();
      expect(element.querySelector('[aria-live]')?.textContent).toContain(
        'Saving lets through 1 stored title the saved words drop, and drops 0 stored titles',
      );
    });

    it('drops the count once the draft changes again', async () => {
      await load();
      await type(textareas()[1], 'praktik*');
      leave(textareas()[1]);
      (await previewRequest()).flush({ returns: 1, rejects: 0 });
      await fixture.whenStable();
      await type(textareas()[1], 'praktik*\nintern');

      expect(element.querySelector('[aria-live]')?.textContent?.trim()).toBe('');
    });

    it('asks nothing when the draft is as saved', async () => {
      await load();
      await type(textareas()[0], 'java\nentwickler\n');
      leave(textareas()[0]);
      await fixture.whenStable();

      http.expectNone('/api/title-rules/preview');
      expect(element.querySelector('[aria-live]')?.textContent?.trim()).toBe('');
    });

    it('shows why the server refused to count the draft', async () => {
      await load();
      await type(textareas()[0], 'ja*va');
      leave(textareas()[0]);
      flushProblem(await previewRequest(), 400, "Invalid word in pass: 'ja*va'.");
      await fixture.whenStable();

      expect(element.querySelector('[aria-live]')?.textContent).toContain(
        "Invalid word in pass: 'ja*va'.",
      );
    });
  });

  describe('leaving the page', () => {
    it('goes without a question when only blank lines are added', async () => {
      await load();
      await type(textareas()[0], 'java\n\n  entwickler \n');

      expect(questionOnLeaving(fixture.componentInstance)).toBeNull();
    });

    it('asks to discard the changed lists', async () => {
      await load();
      await type(textareas()[0], 'kotlin');

      expect(questionOnLeaving(fixture.componentInstance)).toBe('Discard 1 unsaved change?');
    });

    it('goes without a question after the save', async () => {
      await load();
      await type(textareas()[0], 'kotlin');
      const request = await save();
      request.flush({ ...request.request.body, version: 4 });
      await answerAuditAgain();

      expect(questionOnLeaving(fixture.componentInstance)).toBeNull();
    });
  });
});
