import { TestBed } from '@angular/core/testing';
import { CvCheck } from '../../api/vacancy';
import { CvCheckSection } from './cv-check';

const FILE = '/Users/me/Documents/applications/Aareblick Health/CV_Andrea_Muster.pdf';
const GAPS: CvCheck = {
  method: 'resume_matcher',
  file: FILE,
  checkedAt: '2026-11-21T09:12:40Z',
  extractability: 'full',
  parseIssues: ['The photo is skipped.'],
  gaps: ['Kafka Streams', 'Terraform', 'On-call'],
};

function render(check: CvCheck | null): HTMLElement {
  const fixture = TestBed.createComponent(CvCheckSection);
  fixture.componentRef.setInput('check', check);
  fixture.detectChanges();
  return fixture.nativeElement;
}

/** The text a reader gets: the icons are hidden from readers. */
function text(element: Element | null): string {
  const shown = element?.cloneNode(true) as Element | undefined;
  shown?.querySelectorAll('[aria-hidden="true"]').forEach((hidden) => hidden.remove());
  return shown?.textContent?.replace(/\s+/g, ' ').trim() ?? '';
}

function texts(element: HTMLElement, selector: string): string[] {
  return [...element.querySelectorAll(selector)].map(text);
}

describe('CvCheckSection', () => {
  it('says how and when the CV was checked', () => {
    const element = render(GAPS);

    expect(text(element.querySelector('h4'))).toBe('CV check Resume-Matcher · 21 Nov');
  });

  it('read in full with words missing: the note of the parser and a chip per word', () => {
    const element = render(GAPS);

    expect(text(element.querySelector('.cv-line'))).toBe(
      'Reads in full. A parser gets all the text of CV_Andrea_Muster.pdf. Worth a look: The photo is skipped.',
    );
    expect(element.querySelector('.cv-line .mono')?.textContent).toBe('CV_Andrea_Muster.pdf');
    expect(text(element.querySelector('.cv-gaps p'))).toBe(
      'Not in the CV: words of the vacancy the CV as built does not use.',
    );
    expect(texts(element, '.cv-gaps .chip')).toEqual(['Kafka Streams', 'Terraform', 'On-call']);
    expect(element.querySelector('.no-gaps')).toBeNull();
  });

  it('read in full with no word missing says so', () => {
    const element = render({ ...GAPS, parseIssues: [], gaps: [] });

    expect(texts(element, '.cv-line')).toEqual([
      'Reads in full. A parser gets all the text of CV_Andrea_Muster.pdf.',
      'No word missing. Every keyword the agent took from the vacancy is in the CV.',
    ]);
    expect(element.querySelector('.cv-issues')).toBeNull();
    expect(element.querySelector('.cv-gaps')).toBeNull();
  });

  it('read in part lists what the parser lost', () => {
    const element = render({
      ...GAPS,
      extractability: 'partial',
      parseIssues: [
        'Two columns on page 1: the right one is read after the left one.',
        'The photo is skipped.',
      ],
      gaps: ['Terraform'],
    });

    expect(text(element.querySelector('.cv-line b'))).toBe('Reads in part.');
    expect(element.querySelector('.cv-line app-status-icon .st')?.classList).toContain('warn');
    expect(texts(element, '.cv-issues li')).toEqual([
      'Two columns on page 1: the right one is read after the left one.',
      'The photo is skipped.',
    ]);
    expect(text(element.querySelector('.cv-line > div'))).toMatch(
      /^Reads in part\. A parser loses some of CV_Andrea_Muster\.pdf: Two columns/,
    );
  });

  it('not read warns that an ATS sees an empty file', () => {
    const element = render({
      ...GAPS,
      extractability: 'none',
      parseIssues: ['No text layer: the pages are images.'],
    });

    expect(text(element.querySelector('.cv-line'))).toBe(
      'Does not read. A parser gets no text from CV_Andrea_Muster.pdf; an ATS sees an empty file: ' +
        'No text layer: the pages are images.',
    );
    expect(element.querySelector('.cv-line app-status-icon .st')?.classList).toContain('fail');
  });

  it('not read with no word missing says only the text was compared, not in green', () => {
    const element = render({
      ...GAPS,
      extractability: 'none',
      parseIssues: ['No text layer: the pages are images.'],
      gaps: [],
    });

    expect(text(element.querySelector('.no-gaps'))).toBe(
      'No word missing in the text. The agent compared the words of the vacancy with the text of the CV ' +
        'variant, not with the PDF.',
    );
    expect(element.querySelector('.no-gaps app-status-icon .st')?.classList).toContain('idle');
    expect(element.querySelector('.no-gaps app-status-icon .st')?.classList).not.toContain('ok');
  });

  it('not read with words missing lists them as when read', () => {
    const element = render({ ...GAPS, extractability: 'none', gaps: ['Terraform'] });

    expect(texts(element, '.cv-gaps .chip')).toEqual(['Terraform']);
    expect(element.querySelector('.no-gaps')).toBeNull();
  });

  it('by the words only says the file was not parsed', () => {
    const element = render({
      method: 'keywords',
      file: FILE,
      checkedAt: '2026-11-21T09:12:40Z',
      extractability: null,
      parseIssues: [],
      gaps: ['Kotlin', 'Azure'],
    });

    expect(text(element.querySelector('h4'))).toBe('CV check words only · 21 Nov');
    expect(text(element.querySelector('.cv-line'))).toBe(
      'Not parsed. Resume-Matcher is off, so the agent compared the words of the vacancy with the text of ' +
        'CV_Andrea_Muster.pdf only.',
    );
    expect(element.querySelector('.cv-line app-status-icon .st')?.classList).toContain('idle');
    expect(texts(element, '.chip')).toEqual(['Kotlin', 'Azure']);
  });

  it('without a check says none is recorded', () => {
    const element = render(null);

    expect(text(element.querySelector('h4'))).toBe('CV check');
    expect(text(element.querySelector('.none'))).toBe('No check of the CV recorded yet.');
    expect(element.querySelector('.cv-line')).toBeNull();
  });

  it('hides the icons from readers, whose bold words say the same', () => {
    const element = render({ ...GAPS, gaps: [] });

    const icons = [...element.querySelectorAll('app-status-icon')];
    expect(icons).toHaveLength(2);
    expect(icons.map((icon) => icon.getAttribute('aria-hidden'))).toEqual(['true', 'true']);
    expect(element.querySelector('.cv-line app-status-icon .st')?.getAttribute('title')).toBe(
      'Read in full',
    );
  });

  it('names the list of missing words for readers', () => {
    const element = render(GAPS);

    expect(element.querySelector('.cv-gaps ul')?.getAttribute('aria-label')).toBe(
      'Words not in the CV',
    );
  });
});
