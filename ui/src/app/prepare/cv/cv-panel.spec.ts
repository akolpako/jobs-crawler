import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { CvResponse } from '../../api/cv';
import { flushProblem } from '../../api/problem-testing';
import { Confirmation } from '../../shared/confirm/confirmation';
import { ADVICE_POLL_MS, CvPanel } from './cv-panel';
import { cvResponse, finding, NOT_ASKED, storedCv } from './test-data';
import { tipOf } from '../../shared/tip/tip-testing';

const NEW_FILE = new File(['%PDF-1.4 invented'], 'CV_Mira_Beispiel_2026.pdf', {
  type: 'application/pdf',
});

describe('CvPanel', () => {
  let fixture: ComponentFixture<CvPanel>;
  let http: HttpTestingController;
  let element: HTMLElement;
  let stored: CvResponse[];
  let reloads: number;

  function render(response: CvResponse | null, loadError: string | null = null): void {
    TestBed.configureTestingModule({
      providers: [provideHttpClientTesting(), provideRouter([])],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(CvPanel);
    fixture.componentRef.setInput('response', response);
    fixture.componentRef.setInput('loadError', loadError);
    stored = [];
    reloads = 0;
    fixture.componentInstance.stored.subscribe((answer) => stored.push(answer));
    fixture.componentInstance.reload.subscribe(() => reloads++);
    fixture.detectChanges();
    element = fixture.nativeElement;
  }

  function text(el: Element | null): string {
    return el?.textContent?.replace(/\s+/g, ' ').trim() ?? '';
  }

  function texts(selector: string): string[] {
    return [...element.querySelectorAll(selector)].map(text);
  }

  function button(label: string): HTMLButtonElement {
    return [...element.querySelectorAll<HTMLButtonElement>('button')].find(
      (candidate) => text(candidate) === label,
    )!;
  }

  /** Chooses a file in the picker the way the browser does. */
  function choose(file: File): void {
    const picker = element.querySelector<HTMLInputElement>('input[type=file]')!;
    Object.defineProperty(picker, 'files', { value: [file], configurable: true });
    picker.dispatchEvent(new Event('change'));
  }

  async function answer(yes: boolean): Promise<void> {
    const confirmation = TestBed.inject(Confirmation);
    await vi.waitFor(() => expect(confirmation.question()).not.toBeNull());
    confirmation.answer(yes);
  }

  async function settle(): Promise<void> {
    await new Promise((resolve) => setTimeout(resolve));
    await fixture.whenStable();
  }

  afterEach(() => {
    http.verify();
    vi.useRealTimers();
  });

  it('says it reads while the CV is read', () => {
    render(null);

    expect(texts('[role=status]')).toContain('Loading…');
  });

  it('says the CV could not be read and reads again on Retry', () => {
    render(null, 'The server is not reachable.');

    expect(texts('h2')).toEqual(['Your CV']);
    expect(texts('app-load-problem .text')).toEqual(['The server is not reachable.']);
    button('Retry').click();

    expect(reloads).toBe(1);
  });

  describe('without a CV', () => {
    it('offers to choose a file in a dashed box', () => {
      render(cvResponse(null));

      expect(texts('.drop h3')).toEqual(['Add your CV']);
      expect(texts('.drop p')).toEqual(['PDF or Word (.docx), up to 5 MB.']);
      expect(texts('.drop button')).toEqual(['Choose file']);
      expect(element.querySelector('input[type=file]')?.getAttribute('accept')).toBe('.pdf,.docx');
      expect(element.querySelector('section')).toBeNull();
    });

    it('uploads the chosen file without a version and hands the stored CV on', async () => {
      render(cvResponse(null));

      choose(NEW_FILE);
      await settle();
      expect(texts('.drop app-cv-line .words')).toEqual(['Reading CV_Mira_Beispiel_2026.pdf…']);
      const post = http.expectOne({ method: 'POST', url: '/api/cv' });
      expect(post.request.params.has('version')).toBe(false);
      expect((post.request.body as FormData).get('file')).toEqual(NEW_FILE);
      post.flush(cvResponse());
      await settle();

      expect(stored).toEqual([cvResponse()]);
      expect(element.querySelector('.drop app-cv-line')).toBeNull();
    });

    it("says the server's sentence when it refuses the file", async () => {
      render(cvResponse(null));

      choose(NEW_FILE);
      await settle();
      flushProblem(
        http.expectOne({ method: 'POST', url: '/api/cv' }),
        400,
        'This file is not a PDF or a Word document (.docx).',
      );
      await settle();

      expect(texts('.drop [role=alert]')).toEqual([
        'Not added: This file is not a PDF or a Word document (.docx).',
      ]);
      expect(stored).toEqual([]);
    });
  });

  describe('with a CV', () => {
    it('names the file, its format, pages, size and day, and opens the PDF in a new tab', () => {
      render(cvResponse());

      expect(texts('.file b')).toEqual(['CV_Mira_Beispiel.pdf']);
      expect(texts('.file div span')).toEqual(['PDF · 2 pages · 184 KB · added 4 Dec']);
      const open = element.querySelector<HTMLAnchorElement>('.acts a')!;
      expect(text(open)).toBe('Open ↗');
      expect(open.getAttribute('href')).toBe('/api/cv/file');
      expect(open.target).toBe('_blank');
      expect(open.hasAttribute('download')).toBe(false);
      expect(open.hasAttribute('title')).toBe(false);
      expect(tipOf(open)).toBe('Opens the PDF in a new tab');
    });

    it('downloads a Word file instead of opening it', () => {
      render(cvResponse(storedCv({ format: 'docx', fileName: 'CV.docx', pages: null })));

      const open = element.querySelector<HTMLAnchorElement>('.acts a')!;
      expect(text(open)).toBe('Download');
      expect(open.hasAttribute('download')).toBe(true);
      expect(texts('.file div span')).toEqual(['Word · 184 KB · added 4 Dec']);
    });

    it('lists what an ATS should know and collapses what passed', () => {
      render(cvResponse());

      expect(texts('app-cv-checks > .lines .words')).toEqual([
        'Phone only in the header or footer, which many ATS skip.',
      ]);
      expect(texts('app-cv-checks summary')).toEqual(['1 check passed']);
      expect(texts('app-cv-checks app-more .words')).toEqual(['Read in full: 4 812 characters.']);
      expect(tipOf(element.querySelector('app-cv-checks > .lines .st')!)).toBe(
        'Contacts: In the text: E-mail and LinkedIn.',
      );
    });

    it('counts a check that only informs as passed and puts the rest of a line in its icon', () => {
      render(
        cvResponse(
          storedCv({
            findings: [
              finding({ key: 'language', severity: 'info', language: 'en' }),
              finding({ key: 'pictures', severity: 'warn', count: 1 }),
              finding({ key: 'dates', severity: 'warn', formats: ['month_number', 'month_name'] }),
            ],
          }),
        ),
      );

      expect(texts('app-cv-checks summary')).toEqual(['1 check passed']);
      expect(texts('app-cv-checks > .lines .words')).toEqual([
        '1 picture. ATS skip pictures; text in a picture is lost.',
        '2 date formats: 03/2021 and March 2018.',
      ]);
      expect(tipOf(element.querySelectorAll('app-cv-checks > .lines .st')[1])).toBe(
        'Dates: Dates newest first.',
      );
    });

    it('says a CV of pictures has no text in one row and offers no recommendations', () => {
      render(
        cvResponse(
          storedCv({
            findings: [finding({ key: 'extraction', severity: 'fail', level: 'none', chars: 0 })],
          }),
          { canRun: false, blockedBy: 'no_text', estimateUsd: null },
        ),
      );

      expect(texts('app-load-problem .text')).toEqual([
        'No text read: the pages are pictures, so an ATS sees an empty file.',
      ]);
      expect(button('Upload a text PDF')).toBeDefined();
      expect(button('Show parsed text')).toBeUndefined();
      expect(element.querySelector('app-cv-advice')).toBeNull();
    });

    it('shows each general recommendation as its area and one sentence, the rest under More', () => {
      render(cvResponse());

      const first = element.querySelector('.recs li')!;
      expect(texts('.recs li > p')).toEqual([
        'Headline Name the role you apply for and your strongest area.',
        'Layout One column keeps the order a parser reads the same as yours.',
      ]);
      expect(first.querySelectorAll('.pill.high .dot')).toHaveLength(1);
      expect(text(first.querySelector('app-more q .from'))).toBe('Your CV');
      expect(first.querySelector('q')?.lastChild?.textContent).toBe(
        'Software Engineer with a passion for clean code',
      );
      expect(texts('.recs li:first-child app-more .said')).toEqual([
        'The headline names no level and no field.',
      ]);
      expect(element.querySelectorAll('.recs li:last-child q')).toHaveLength(0);
    });

    it('replaces the file after the question, sending the version it read', async () => {
      render(cvResponse());

      button('Replace…').click();
      choose(NEW_FILE);
      await answer(true);
      await settle();
      const post = http.expectOne((request) => request.url === '/api/cv');
      expect(post.request.params.get('version')).toBe('3');
      post.flush(cvResponse(storedCv({ fileName: NEW_FILE.name, version: 4 })));
      await settle();

      expect(stored.map((answer) => answer.cv?.fileName)).toEqual([NEW_FILE.name]);
    });

    it('names both files in the question and sends nothing on Cancel', async () => {
      render(cvResponse());

      choose(NEW_FILE);
      const confirmation = TestBed.inject(Confirmation);
      await vi.waitFor(() => expect(confirmation.question()).not.toBeNull());
      expect(confirmation.question()?.text).toContain(
        'CV_Mira_Beispiel_2026.pdf takes the place of CV_Mira_Beispiel.pdf.',
      );
      confirmation.answer(false);
      await settle();

      http.expectNone('/api/cv');
    });

    it('says the CV changed in another tab on a 409 and reads it again', async () => {
      render(cvResponse());

      choose(NEW_FILE);
      await answer(true);
      await settle();
      flushProblem(
        http.expectOne((request) => request.url === '/api/cv'),
        409,
        'The CV changed meanwhile.',
      );
      await settle();

      expect(texts('app-cv-line[role=note] .words')).toEqual([
        'Your CV changed in another tab: this is the stored one.',
      ]);
      expect(reloads).toBe(1);
    });

    it('keeps the CV and says so when a replacement is refused', async () => {
      render(cvResponse());

      choose(NEW_FILE);
      await answer(true);
      await settle();
      flushProblem(
        http.expectOne((request) => request.url === '/api/cv'),
        400,
        'The file is larger than 5 MB.',
      );
      await settle();

      expect(texts('app-load-problem .text')).toEqual([
        'Not replaced: The file is larger than 5 MB.',
      ]);
      expect(texts('.file b')).toEqual(['CV_Mira_Beispiel.pdf']);

      button('Choose another file').click();
      expect(texts('app-load-problem .text')).toEqual([
        'Not replaced: The file is larger than 5 MB.',
      ]);
    });

    it('deletes after the question with the version it read', async () => {
      render(cvResponse());

      button('Delete').click();
      await answer(true);
      await settle();
      http.expectOne({ method: 'DELETE', url: '/api/cv?version=3' }).flush(null, {
        status: 204,
        statusText: 'No Content',
      });
      await settle();

      expect(reloads).toBe(1);
      expect(texts('.sr-only[role=status]')).toEqual(['Your CV is deleted.']);
    });

    it('starts the recommendations and reads the CV again', async () => {
      render(cvResponse(storedCv({ review: NOT_ASKED })));

      button('Get recommendations').click();
      http.expectOne({ method: 'POST', url: '/api/cv/review' }).flush({ runId: 'run-2' });
      await settle();

      expect(reloads).toBe(1);
    });

    it('shows the call of another tab after a 409 at the start', async () => {
      render(cvResponse(storedCv({ review: NOT_ASKED })));

      button('Get recommendations').click();
      flushProblem(
        http.expectOne({ method: 'POST', url: '/api/cv/review' }),
        409,
        'Recommendations are already being made.',
      );
      await settle();
      fixture.componentRef.setInput(
        'response',
        cvResponse(storedCv({ review: { ...NOT_ASKED, state: 'running' } })),
      );
      await settle();

      expect(text(element.querySelector('app-cv-advice app-cv-line .words'))).toBe(
        'Claude is reading your CV, started in another tab…',
      );
    });

    it('reads the CV again every 2 seconds while Claude reads it', async () => {
      vi.useFakeTimers();
      render(cvResponse(storedCv({ review: { ...NOT_ASKED, state: 'running' } })));
      TestBed.tick();

      vi.advanceTimersByTime(ADVICE_POLL_MS);
      expect(reloads).toBe(1);

      fixture.componentRef.setInput('response', cvResponse());
      TestBed.tick();
      vi.advanceTimersByTime(ADVICE_POLL_MS * 2);
      expect(reloads).toBe(1);
    });

    it('shows the text as read in a window, the lost characters marked', async () => {
      render(cvResponse());

      button('Show parsed text').click();
      await settle();
      http
        .expectOne('/api/cv/text')
        .flush({ text: 'Mira Beispiel\nPostgre�QL', pages: 2, pagesWithoutText: [] });
      await settle();

      const dialog = element.querySelector('app-cv-text-dialog dialog')!;
      expect(dialog.hasAttribute('open')).toBe(true);
      expect(dialog.getAttribute('aria-label')).toBe('Text of your CV as a parser reads it');
      expect(dialog.querySelector('pre')?.textContent).toBe('Mira Beispiel\nPostgre�QL');
      expect(texts('dialog mark')).toEqual(['�']);

      button('Close').click();
      await settle();
      expect(element.querySelector('app-cv-text-dialog')).toBeNull();
    });

    it('says in the window when the text cannot be read', async () => {
      render(cvResponse());

      button('Show parsed text').click();
      await settle();
      flushProblem(http.expectOne('/api/cv/text'), 404, 'There is no CV.');
      await settle();

      expect(texts('dialog [role=alert]')).toEqual([
        'Could not read the text of your CV. There is no CV.',
      ]);
    });
  });
});
