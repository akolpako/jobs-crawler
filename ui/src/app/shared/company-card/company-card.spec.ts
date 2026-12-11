import { TestBed } from '@angular/core/testing';
import { I18n } from '../../i18n/i18n';
import { CompanyCard } from './company-card';

describe('CompanyCard', () => {
  afterEach(() => localStorage.clear());

  function render(brief: string | null, short = false): HTMLElement {
    const fixture = TestBed.createComponent(CompanyCard);
    fixture.componentRef.setInput('brief', brief);
    fixture.componentRef.setInput('short', short);
    fixture.componentRef.setInput('size', '300');
    fixture.componentRef.setInput('interviewStyle', 'practical');
    fixture.detectChanges();
    return fixture.nativeElement;
  }

  const texts = (element: HTMLElement, selector: string) =>
    [...element.querySelectorAll(selector)].map((node) => node.textContent?.trim());

  it('shows a brief without a list as its paragraphs, with the known details', () => {
    const element = render('Payments for Swiss banks.\nProfitable since 2022.');

    expect(texts(element, 'p')).toEqual(['Payments for Swiss banks.', 'Profitable since 2022.']);
    expect(element.querySelector('ul')).toBeNull();
    expect(texts(element, 'dt')).toEqual(['Size', 'Interviews']);
  });

  it.each([
    ['en', 'practical'],
    ['ru', 'практические'],
    ['de', 'praxisnah'],
  ] as const)('names the interview style in %s', async (language, word) => {
    await TestBed.inject(I18n).use(language);

    const element = render('Payments.');

    expect(texts(element, 'dd')).toContain(word);
  });

  it('shows the lines of a brief that start with a dash as one list', () => {
    const element = render(
      'Swiss media group.\n- 2026-01: 25 FTE cut.\n- 2026-10: 34 FTE cut.\n\nReviews not checked.',
    );

    expect(texts(element, 'p')).toEqual(['Swiss media group.', 'Reviews not checked.']);
    expect(element.querySelectorAll('ul')).toHaveLength(1);
    expect(texts(element, 'li')).toEqual(['2026-01: 25 FTE cut.', '2026-10: 34 FTE cut.']);
  });

  it('shows its first sentence and the facts at once, the rest behind More on the company', () => {
    const element = render(
      'Payments for Swiss banks. About 900 people.\n- 2026-01: second office.\nProfitable.',
      true,
    );

    expect(element.querySelector('.company-card > p')?.textContent).toBe(
      'Payments for Swiss banks.',
    );
    expect(texts(element, 'dt')).toEqual(['Size', 'Interviews']);
    expect(element.querySelector('app-more summary')?.textContent?.trim()).toBe(
      'More on the company',
    );
    expect(texts(element, 'app-more p, app-more li')).toEqual([
      'About 900 people.',
      '2026-01: second office.',
      'Profitable.',
    ]);
  });

  it('needs no More for a brief of one sentence', () => {
    expect(render('Payments for Swiss banks.', true).querySelector('app-more')).toBeNull();
  });

  it.each([null, '', ' \n '])('says there is no brief yet for %j', (brief) => {
    const element = render(brief);

    expect(element.querySelector('.none')?.textContent).toContain('No brief yet');
    expect(element.querySelector('ul')).toBeNull();
    expect(element.querySelector('dl')).toBeNull();
  });
});
