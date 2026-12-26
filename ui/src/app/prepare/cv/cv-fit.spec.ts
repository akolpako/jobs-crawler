import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { CvFit } from '../../api/cv';
import { flushProblem } from '../../api/problem-testing';
import { expectOneRequestPerPress } from '../../api/write-testing';
import { de } from '../../i18n/de';
import { en } from '../../i18n/en';
import { Formats } from '../../i18n/formats';
import { ru } from '../../i18n/ru';
import { FOLLOW_UP_MS } from '../../shared/follow-up-clicks';
import { tipOf } from '../../shared/tip/tip-testing';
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

  function button(): HTMLButtonElement {
    return element.querySelector('app-cv-advice button') as HTMLButtonElement;
  }

  function texts(selector: string): string[] {
    return [...element.querySelectorAll(selector)].map(
      (el) => el.textContent?.replace(/\s+/g, ' ').trim() ?? '',
    );
  }

  afterEach(() => {
    vi.useRealTimers();
    vi.restoreAllMocks();
    http.verify();
  });

  it('shows the words of the vacancy in the CV and not in it, and the passed checks collapsed', async () => {
    await render(cvFit());

    expect(texts('h4')).toEqual(['Recommendations']);
    expect(texts('.fit-words dt')).toEqual(['In your CV', 'Not in your CV']);
    expect(texts('.chip.found')).toEqual(['Kafka']);
    expect(texts('.chip.gap')).toEqual(['Terraform']);
    expect(tipOf(element.querySelector('.fit-words dt')!)).toBe(
      'Technical words of the vacancy, found without a model',
    );
    expect(element.querySelector<HTMLElement>('.chip.found')!.tabIndex).toBe(-1);
    expect(tipOf(element.querySelector('.chip.gap')!)).toBe(
      'Add it only if you have the experience behind it',
    );
    expect(texts('app-cv-checks > .lines')).toEqual([]);
    expect(texts('app-cv-checks summary')).toEqual(['2 checks passed']);
    expect(texts('app-cv-checks app-more app-cv-line .words')).toEqual([
      'Both in English.',
      'Your headline names the role.',
    ]);
    expect(element.textContent).not.toMatch(/\d+ ?%|\d+ of \d+/);
  });

  it('puts the required words of the model first with a dot and says it in their bubble', async () => {
    await render(cvFit({ findings: [MODEL_WORDS], fit: DONE }));

    expect(texts('.chip.found')).toEqual(['Kafka']);
    expect(texts('.chip.gap')).toEqual(['Kotlin', 'Terraform']);
    expect(element.querySelectorAll('.chip.gap .dot')).toHaveLength(1);
    expect(tipOf(element.querySelector('.fit-words dt')!)).toBe(
      'Words of the vacancy picked by a model; a dot marks what it requires',
    );
    expect(tipOf(element.querySelector('.chip.found')!)).toBe('Required by the vacancy');
    expect(tipOf(element.querySelectorAll('.chip.gap')[1])).toBe(
      'Preferred by the vacancy. Add it only if you have the experience behind it',
    );
  });

  it('shows the checks with something to say as lines', async () => {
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

    expect(texts('app-cv-checks > .lines app-cv-line .words')).toEqual([
      'The vacancy is in German, your CV in English.',
      'The top of your CV does not name the role “Senior Java Engineer”.',
    ]);
    expect(element.querySelector('app-cv-checks app-more')).toBeNull();
    expect(texts('.lead')).toEqual(['The vacancy names no technical word.']);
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

  it('leads to Your CV in one row should the CV be gone', async () => {
    await render(
      cvFit({
        cv: false,
        text: false,
        findings: [],
        fit: null,
        advice: { ...CAN_RUN, canRun: false },
      }),
    );

    expect(texts('app-attention .text')).toEqual([
      'No CV yet: vacancies are not compared with it.',
    ]);
    expect(element.querySelector('app-attention a.btn')?.getAttribute('href')).toBe(
      '/prepare?list=cv',
    );
    expect(element.querySelector('app-cv-advice')).toBeNull();
  });

  it('says the CV has no text in one row and offers no recommendations', async () => {
    await render(
      cvFit({
        text: false,
        findings: [],
        advice: { canRun: false, blockedBy: 'no_text', provider: 'anthropic', estimateUsd: null },
      }),
    );

    expect(texts('app-attention .text')).toEqual([
      'Your CV has no text: vacancies are not compared with it.',
    ]);
    expect(texts('app-attention a.btn')).toEqual(['Upload a text PDF']);
    expect(element.querySelector('.chips')).toBeNull();
    expect(element.querySelector('app-cv-advice')).toBeNull();
  });

  it('asks for a key in Settings → AI and keeps the words', async () => {
    await render(
      cvFit({
        advice: {
          canRun: false,
          blockedBy: 'key_missing',
          provider: 'anthropic',
          estimateUsd: null,
        },
      }),
    );

    expect(texts('app-cv-advice app-attention .text')).toEqual([
      'Recommendations need a key of Anthropic.',
    ]);
    expect(texts('.chip.found')).toEqual(['Kafka']);
  });

  it('offers Get recommendations, who gets what before it and its price in the bubble', async () => {
    await render(cvFit());

    expect(button().textContent?.trim()).toBe('Get recommendations');
    expect(texts('app-cv-advice .sends')).toEqual([
      'Anthropic gets the vacancy, your name and the text of your CV.',
    ]);
    expect(tipOf(button())).toBe('About $0.04 (Settings → AI)');
  });

  it('starts the call and shows that the provider reads the CV', async () => {
    await render(cvFit());

    button().click();
    http.expectOne({ method: 'POST', url: URL }).flush({ runId: 'run-2' });
    await vi.waitFor(() =>
      http.expectOne(URL).flush(cvFit({ fit: { ...FIT_NOT_ASKED, state: 'running' } })),
    );
    await fixture.whenStable();

    expect(texts('app-cv-advice app-cv-line .words')).toEqual(['Anthropic is reading your CV…']);
    expect(element.querySelector('app-cv-advice button')).toBeNull();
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

    expect(texts('.recs li > p')).toEqual(['Add if true Have you run Terraform in production?']);
    expect(element.querySelectorAll('.recs .pill.high .dot')).toHaveLength(1);
    expect(tipOf(element.querySelector('.recs .pill')!)).toBe('Priority: high');
    expect(texts('.recs app-more q')).toEqual([
      'The vacancyTerraform; on-call about one week in six',
    ]);
    expect(texts('.recs app-more .said')).toEqual(['Then name it.']);
    expect(texts('app-cv-advice .foot .checked')).toEqual(['Checked 6 Dec']);
    expect(texts('app-cv-advice .foot button')).toEqual(['Check again']);
  });

  it.each([
    ['Get recommendations', cvFit()],
    ['Check again', cvFit({ fit: DONE })],
    ['Try again', cvFit({ fit: { ...FIT_NOT_ASKED, state: 'failed', reason: 'rate_limited' } })],
  ])('starts once for %s pressed twice', async (label, answer) => {
    await render(answer);
    let now = 0;
    vi.spyOn(performance, 'now').mockImplementation(() => now);
    const settle = async () => {
      now += FOLLOW_UP_MS;
      await vi.waitFor(() => http.expectOne(URL).flush(structuredClone(answer)));
      await new Promise((resolve) => setTimeout(resolve));
      await fixture.whenStable();
      await new Promise((resolve) => setTimeout(resolve));
    };

    const request = await expectOneRequestPerPress({
      http,
      request: { method: 'POST', url: URL },
      press: () => button().click(),
      settle,
    });
    fixture.detectChanges();

    expect(button().textContent?.trim()).toBe(label);
    expect(button().getAttribute('aria-disabled')).toBe('true');
    expect(button().getAttribute('aria-busy')).toBe('true');
    expect(element.textContent).not.toContain('another tab');
    request.flush({ runId: 'run-2' });
    await vi.waitFor(() => http.expectOne(URL).flush(structuredClone(answer)));
    await new Promise((resolve) => setTimeout(resolve));
    await fixture.whenStable();
    expect(button().hasAttribute('aria-disabled')).toBe(false);
  });

  it('keeps the start busy until the fit is read again', async () => {
    await render(cvFit());

    button().click();
    http.expectOne({ method: 'POST', url: URL }).flush({ runId: 'run-2' });
    const read = await vi.waitFor(() => http.expectOne(URL));
    button().click();

    http.expectNone({ method: 'POST', url: URL });
    expect(button().getAttribute('aria-busy')).toBe('true');
    read.flush(cvFit({ fit: { ...FIT_NOT_ASKED, state: 'running' } }));
    await fixture.whenStable();
  });

  it('shows the call of another tab when the start meets one', async () => {
    await render(cvFit());

    button().click();
    flushProblem(
      await vi.waitFor(() => http.expectOne({ method: 'POST', url: URL })),
      409,
      'The CV is being read already.',
      { runIds: ['run-1'] },
    );
    await vi.waitFor(() =>
      http.expectOne(URL).flush(cvFit({ fit: { ...FIT_NOT_ASKED, state: 'running' } })),
    );
    await fixture.whenStable();

    expect(texts('app-cv-advice app-cv-line .words')).toEqual([
      'Anthropic is reading your CV, started in another tab…',
    ]);
  });

  it('shows the refusal under the button when the vacancy left Prepare in another tab', async () => {
    await render(cvFit());

    button().click();
    flushProblem(
      await vi.waitFor(() => http.expectOne({ method: 'POST', url: URL })),
      409,
      'Recommendations for a vacancy are written only in Prepare; status: Rejected',
    );
    await vi.waitFor(() => http.expectOne(URL).flush(cvFit()));
    await fixture.whenStable();

    expect(texts('app-cv-advice [role=alert]')).toEqual([
      'Recommendations for a vacancy are written only in Prepare; status: Rejected',
    ]);
  });

  it('says why the provider failed and offers Try again', async () => {
    await render(cvFit({ fit: { ...FIT_NOT_ASKED, state: 'failed', reason: 'rate_limited' } }));

    expect(texts('app-cv-advice app-load-problem .text')).toEqual([
      'Recommendations stopped: Anthropic limits the requests of this key.',
    ]);
    expect(texts('app-cv-advice button')).toEqual(['Try again']);
  });

  it('says the read failed and reads again on Retry', async () => {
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

    expect(texts('app-load-problem .text')).toEqual(['The server failed; its log says why.']);
    (element.querySelector('app-load-problem button') as HTMLButtonElement).click();
    TestBed.tick();
    http.expectOne(URL).flush(cvFit());
    await fixture.whenStable();

    expect(texts('.chip.found')).toEqual(['Kafka']);
  });
});
