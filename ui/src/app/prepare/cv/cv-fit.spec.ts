import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { CvFit } from '../../api/cv';
import { flushProblem } from '../../api/problem-testing';
import { de } from '../../i18n/de';
import { en } from '../../i18n/en';
import { Formats } from '../../i18n/formats';
import { ru } from '../../i18n/ru';
import { CvFitPart } from './cv-fit';
import { fitLines } from './cv-fit-view';
import { ADVICE_POLL_MS } from './cv-panel';
import { CAN_RUN, cvFit, finding, FIT_NOT_ASKED } from './test-data';

const URL = '/api/vacancies/v1/cv-fit';

const MODEL_WORDS = finding({
  key: 'keywords',
  severity: 'info',
  source: 'model',
  keywords: [
    { term: 'Terraform', importance: 'preferred', found: false },
    { term: 'Kafka', importance: 'required', found: true },
    { term: 'Kotlin', importance: 'required', found: false },
  ],
});

const DONE: CvFit['fit'] = {
  ...FIT_NOT_ASKED,
  state: 'done',
  runId: 'run-2',
  at: '2026-12-06T09:00:00Z',
  by: 'built_in',
  model: 'claude-sonnet-5-5',
  costUsd: 0.05,
  recommendations: [
    {
      kind: 'add_if_true',
      priority: 'high',
      vacancyQuote: 'Terraform; on-call about one week in six',
      cvQuote: '',
      suggestion: 'Have you run Terraform in production? Then name it.',
    },
  ],
};

describe('CvFitPart', () => {
  let fixture: ComponentFixture<CvFitPart>;
  let http: HttpTestingController;
  let element: HTMLElement;

  async function render(answer: CvFit): Promise<void> {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(CvFitPart);
    fixture.componentRef.setInput('vacancyId', 'v1');
    TestBed.tick();
    http.expectOne(URL).flush(answer);
    await fixture.whenStable();
    element = fixture.nativeElement;
  }

  function texts(selector: string): string[] {
    return [...element.querySelectorAll(selector)].map(
      (el) => el.textContent?.replace(/\s+/g, ' ').trim() ?? '',
    );
  }

  afterEach(() => {
    vi.useRealTimers();
    http.verify();
  });

  it('shows the words of the vacancy found and not found, the language and the headline', async () => {
    await render(cvFit());

    expect(texts('h4')).toEqual([
      'CV for this vacancytechnical words of the vacancy',
      'Recommendations for this vacancy',
    ]);
    expect(texts('.chip.found')).toEqual(['Kafka']);
    expect(texts('.chip.gap')).toEqual(['Terraform']);
    expect(texts('.words-head')).toEqual([
      'In your CV',
      'Not in your CV: add a word only if you have the experience behind it.',
    ]);
    expect(texts('.lines app-cv-line .words')).toEqual([
      'Both in English.',
      'Your headline names the role.',
    ]);
    expect(element.textContent).not.toMatch(/\d+ ?%|\d+ of \d+/);
  });

  it('puts the required words of the model first and names who picked them', async () => {
    await render(cvFit({ findings: [MODEL_WORDS], fit: DONE }));

    expect(texts('h4')[0]).toBe('CV for this vacancywords picked by Claude');
    expect(texts('.chip.found')).toEqual(['Kafka']);
    expect(texts('.chip.gap')).toEqual(['Kotlin', 'Terraform']);
  });

  it('groups the words of the model by importance under a head, each group named for a screen reader', async () => {
    await render(cvFit({ findings: [MODEL_WORDS], fit: DONE }));

    expect(texts('.group-head')).toEqual(['Required', 'Required', 'Preferred']);
    expect(
      [...element.querySelectorAll('ul.chips')].map((list) => list.getAttribute('aria-label')),
    ).toEqual(['In your CV, required', 'Not in your CV, required', 'Not in your CV, preferred']);
  });

  it('shows words without importance as one list without heads', async () => {
    await render(cvFit());

    expect(texts('.group-head')).toEqual([]);
    expect(
      [...element.querySelectorAll('ul.chips')].map((list) => list.getAttribute('aria-label')),
    ).toEqual(['In your CV', 'Not in your CV']);
  });

  it('says the languages differ and the top of the CV does not name the role', async () => {
    await render(
      cvFit({
        findings: [
          finding({
            key: 'language_match',
            severity: 'info',
            vacancyLanguage: 'de',
            language: 'en',
          }),
          finding({ key: 'headline', severity: 'info', role: 'Senior Java Engineer' }),
        ],
      }),
    );

    expect(texts('.lines app-cv-line .words')).toEqual([
      'The vacancy is in German, your CV in English.',
      'The top of your CV does not name the role “Senior Java Engineer”.',
    ]);
  });

  it.each([
    ['ru', 'Начало резюме не называет роль «Senior Java Engineer».'],
    ['de', 'Der Anfang Ihres Lebenslaufs nennt die Rolle nicht „Senior Java Engineer“.'],
  ] as const)('quotes the role the headline misses in %s', (language, line) => {
    const [headline] = fitLines({ ru, de }[language], new Formats(language), [
      finding({ key: 'headline', severity: 'info', role: 'Senior Java Engineer' }),
    ]);

    expect(`${headline.head} ${headline.rest}`).toBe(line);
  });

  it('marks an unrecognised language as information, not as passed', () => {
    const [language] = fitLines(en, new Formats('en'), [
      finding({ key: 'language_match', severity: 'info', vacancyLanguage: null, language: 'en' }),
    ]);

    expect(language.kind).toBe('info');
  });

  it('gives no headline line for an empty role', () => {
    expect(
      fitLines(en, new Formats('en'), [finding({ key: 'headline', severity: 'info', role: '' })]),
    ).toEqual([]);
  });

  it('leads to Your CV without a CV', async () => {
    await render(
      cvFit({
        cv: false,
        text: false,
        findings: [],
        fit: null,
        advice: { ...CAN_RUN, canRun: false },
      }),
    );

    expect(texts('p.lead')).toEqual([
      'Add your CV to see which words of this vacancy it has and what to stress.',
    ]);
    expect(element.querySelector('a.btn.primary')?.getAttribute('href')).toBe('/prepare?list=cv');
    expect(element.querySelector('app-cv-advice')).toBeNull();
  });

  it('says no text was read and offers no recommendations for a scan', async () => {
    await render(
      cvFit({
        text: false,
        findings: [],
        advice: { canRun: false, blockedBy: 'no_text', estimateUsd: null },
      }),
    );

    expect(texts('app-cv-line .words')).toEqual([
      'No text read from your CV, so it cannot be compared with the vacancy. Your CV says why.',
    ]);
    expect(element.querySelector('app-cv-advice')).toBeNull();
  });

  it('says no text was read for a scan when recommendations lack a key', async () => {
    await render(
      cvFit({
        text: false,
        findings: [],
        advice: { canRun: false, blockedBy: 'key_missing', estimateUsd: null },
      }),
    );

    expect(texts('app-cv-line .words')).toEqual([
      'No text read from your CV, so it cannot be compared with the vacancy. Your CV says why.',
    ]);
    expect(element.querySelector('.chips')).toBeNull();
    expect(element.querySelector('app-cv-advice')).toBeNull();
  });

  it('asks for a key in Settings → AI and keeps the checks', async () => {
    await render(cvFit({ advice: { canRun: false, blockedBy: 'key_missing', estimateUsd: null } }));

    expect(texts('app-cv-advice app-cv-line .words')).toEqual([
      'Recommendations need an API key in Settings → AI. The checks above work without one.',
    ]);
    expect(element.querySelector('app-cv-advice button')).toBeNull();
    expect(texts('.chip.found')).toEqual(['Kafka']);
  });

  it('offers Get recommendations with its price before the first call', async () => {
    await render(cvFit());

    expect(texts('app-cv-advice app-cv-line .words')).toEqual([
      'Claude reads the vacancy next to your CV and says what to stress, reorder or ask yourself.',
    ]);
    const start = element.querySelector('app-cv-advice button') as HTMLButtonElement;
    expect(start.textContent?.trim()).toBe('Get recommendations');
    expect(start.title).toBe('About $0.04 (Settings → AI)');
  });

  it('starts the call and shows that Claude reads the CV', async () => {
    await render(cvFit());

    (element.querySelector('app-cv-advice button') as HTMLButtonElement).click();
    http.expectOne({ method: 'POST', url: URL }).flush({ runId: 'run-2' });
    await vi.waitFor(() =>
      http.expectOne(URL).flush(cvFit({ fit: { ...FIT_NOT_ASKED, state: 'running' } })),
    );
    await fixture.whenStable();

    expect(texts('app-cv-advice app-cv-line .words')[0]).toContain('Claude is reading your CV…');
    expect((element.querySelector('app-cv-advice button') as HTMLButtonElement).disabled).toBe(
      true,
    );
  });

  it('reads the vacancy again every 2 seconds while the call runs', async () => {
    vi.useFakeTimers();
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(CvFitPart);
    fixture.componentRef.setInput('vacancyId', 'v1');
    TestBed.tick();
    http.expectOne(URL).flush(cvFit({ fit: { ...FIT_NOT_ASKED, state: 'running' } }));
    await vi.advanceTimersByTimeAsync(0);
    TestBed.tick();
    element = fixture.nativeElement;

    await vi.advanceTimersByTimeAsync(ADVICE_POLL_MS);
    TestBed.tick();
    http.expectOne(URL).flush(cvFit({ fit: DONE }));
    await vi.advanceTimersByTimeAsync(0);
    TestBed.tick();
    await vi.advanceTimersByTimeAsync(ADVICE_POLL_MS * 2);
    TestBed.tick();
    http.expectNone(URL);
    vi.useRealTimers();
    await fixture.whenStable();

    expect(texts('.recs .meta')).toEqual(['highAdd if true']);
    expect(texts('.recs q')).toEqual(['The vacancyTerraform; on-call about one week in six']);
    expect(texts('.recs .suggestion')).toEqual([
      'Have you run Terraform in production? Then name it.',
    ]);
    expect(texts('app-cv-advice .foot span')).toEqual(['Sonnet 5.5 · $0.05 · 6 Dec']);
    expect(texts('app-cv-advice button')).toEqual(['Check again']);
  });

  it('shows the call of another tab when the start meets one', async () => {
    await render(cvFit());

    (element.querySelector('app-cv-advice button') as HTMLButtonElement).click();
    flushProblem(
      await vi.waitFor(() => http.expectOne({ method: 'POST', url: URL })),
      409,
      'Claude is already reading your CV.',
      { runIds: ['run-1'] },
    );
    await vi.waitFor(() =>
      http.expectOne(URL).flush(cvFit({ fit: { ...FIT_NOT_ASKED, state: 'running' } })),
    );
    await fixture.whenStable();

    expect(texts('app-cv-advice app-cv-line .words')[0]).toContain('Started in another tab.');
  });

  it('shows the refusal under the button when the vacancy left Prepare in another tab', async () => {
    await render(cvFit());

    (element.querySelector('app-cv-advice button') as HTMLButtonElement).click();
    flushProblem(
      await vi.waitFor(() => http.expectOne({ method: 'POST', url: URL })),
      409,
      'Recommendations for a vacancy are written only in Prepare; status: Rejected',
    );
    await vi.waitFor(() => http.expectOne(URL).flush(cvFit()));
    await fixture.whenStable();

    expect(texts('app-cv-advice').join(' ')).toContain(
      'Recommendations for a vacancy are written only in Prepare; status: Rejected',
    );
    expect(texts('app-cv-advice').join(' ')).not.toContain('Started in another tab.');
  });

  it('says why the provider failed and offers Try again', async () => {
    await render(cvFit({ fit: { ...FIT_NOT_ASKED, state: 'failed', reason: 'rate_limited' } }));

    expect(texts('app-cv-advice app-cv-line .words')).toEqual([
      'Anthropic limits the requests of this key now. Try again in a minute.',
    ]);
    expect(texts('app-cv-advice button')).toEqual(['Try again']);
  });

  it('says it could not compare and offers Try again when the read fails', async () => {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(CvFitPart);
    fixture.componentRef.setInput('vacancyId', 'v1');
    TestBed.tick();
    http.expectOne(URL).flush(null, { status: 503, statusText: 'Down' });
    await fixture.whenStable();
    element = fixture.nativeElement;

    expect(texts('app-cv-line .words')[0]).toContain('Could not compare your CV with the vacancy.');
    (element.querySelector('button.retry') as HTMLButtonElement).click();
    TestBed.tick();
    http.expectOne(URL).flush(cvFit());
    await fixture.whenStable();

    expect(texts('.chip.found')).toEqual(['Kafka']);
  });
});
