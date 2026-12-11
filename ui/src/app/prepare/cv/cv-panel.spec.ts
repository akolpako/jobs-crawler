import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { CvResponse } from '../../api/cv';
import { flushProblem } from '../../api/problem-testing';
import { Confirmation } from '../../shared/confirm/confirmation';
import { ADVICE_POLL_MS, CvPanel } from './cv-panel';
import { cvResponse, NOT_ASKED, storedCv } from './test-data';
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

    expect(texts('.load-error h3')).toEqual(['Could not read your CV']);
    button('Retry').click();

    expect(reloads).toBe(1);
  });

  describe('without a CV', () => {
    it('offers Add CV in a dashed box', () => {
      render(cvResponse(null));

      expect(texts('.drop h3')).toEqual(['Add your CV']);
      expect(texts('.drop p')).toEqual(['PDF or Word (.docx), up to 5 MB.']);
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
        'This file is not a PDF or a Word document (.docx).',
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
    });

    it('downloads a Word file instead of opening it', () => {
      render(cvResponse(storedCv({ format: 'docx', fileName: 'CV.docx', pages: null })));

      const open = element.querySelector<HTMLAnchorElement>('.acts a')!;
      expect(text(open)).toBe('Download');
      expect(open.hasAttribute('download')).toBe(true);
      expect(texts('.file div span')).toEqual(['Word · 184 KB · added 4 Dec']);
    });

    it('lists what an ATS sees, each with the word of its icon', () => {
      render(cvResponse());

      expect(texts('.findings li .words')).toEqual([
        'Read in full: 4 812 characters.',
        'Phone only in the header or footer, which many ATS skip. In the text: E-mail and LinkedIn.',
      ]);
      expect([...element.querySelectorAll('.findings .st')].map((icon) => tipOf(icon))).toEqual([
        'Text · fine',
        'Contacts · warning',
      ]);
    });

    it('shows the general recommendations with priority, area, quote, problem and advice', () => {
      render(cvResponse());

      const first = element.querySelector('.recs li')!;
      expect(texts('.recs li:first-child app-pill')).toEqual(['high', 'Headline']);
      expect(text(first.querySelector('q .from'))).toBe('Your CV');
      expect(first.querySelector('q')?.lastChild?.textContent).toBe(
        'Software Engineer with a passion for clean code',
      );
      expect(text(first.querySelector('.problem'))).toBe(
        'The headline names no level and no field.',
      );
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

      expect(texts('.changed .words')).toEqual([
        'Your CV changed in another tab; it shows as stored now.',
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

      expect(texts('.error')).toEqual(['The file is larger than 5 MB. Your CV stays as it was.']);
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

      expect(text(element.querySelector('app-cv-advice app-cv-line .words'))).toContain(
        'Started in another tab.',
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

      button('Text').click();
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

      button('Text').click();
      await settle();
      flushProblem(http.expectOne('/api/cv/text'), 404, 'There is no CV.');
      await settle();

      expect(texts('dialog [role=alert]')).toEqual([
        'Could not read the text of your CV. There is no CV.',
      ]);
    });
  });
});
