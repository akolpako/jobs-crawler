import { TestBed } from '@angular/core/testing';
import { I18n } from '../../i18n/i18n';
import { BriefSource } from './brief-sources';
import { CompanyCard } from './company-card';

describe('CompanyCard', () => {
  afterEach(() => localStorage.clear());

  function render(
    brief: string | null,
    short = false,
    sources: readonly BriefSource[] = [],
  ): HTMLElement {
    const fixture = TestBed.createComponent(CompanyCard);
    fixture.componentRef.setInput('brief', brief);
    fixture.componentRef.setInput('short', short);
    fixture.componentRef.setInput('sources', sources);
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

  it.each([
    ['**Payments** for __Swiss__ banks.', 'Payments for Swiss banks.'],
    ['*Payments* for _Swiss_ banks.', 'Payments for Swiss banks.'],
    ['***Payments*** for **Swiss *private* banks**.', 'Payments for Swiss private banks.'],
    ['## Payments for Swiss banks.', 'Payments for Swiss banks.'],
    ['Builds `pay-core` and `__init__` tools.', 'Builds pay-core and __init__ tools.'],
    [
      '[Annual report](https://example.com/report_(2026)), 2026-03.',
      'Annual report (https://example.com/report_(2026)), 2026-03.',
    ],
    ['**Source: https://example.com/a_b_c?q=x*y**.', 'Source: https://example.com/a_b_c?q=x*y.'],
    ['_https://example.org/_news_', 'https://example.org/_news'],
  ])('shows %j without the signs of Markdown', (brief, shown) => {
    expect(texts(render(brief), 'p')).toEqual([shown]);
  });

  it.each([
    '5 * 3 = 15, 2 * 4 = 8',
    'The snake_case_name and _internal tools.',
    'Writes C# and F#, #1 in Switzerland.',
    '#1 in Switzerland.',
    'Rated 3.9* by staff.',
    'Builds *.java and *.ts files.',
    'See https://example.com/a*b*c and https://example.com/_next_/page.',
  ])('keeps the signs of %j, which are not markup', (brief) => {
    expect(texts(render(brief), 'p')).toEqual([brief]);
  });

  it('shows the lines that start with a star or a plus as one list with the dashed ones', () => {
    const element = render('* **2026-01:** 25 FTE cut.\n+ 2026-06: *new* office.\n- Profitable.');

    expect(element.querySelectorAll('ul')).toHaveLength(1);
    expect(texts(element, 'li')).toEqual([
      '2026-01: 25 FTE cut.',
      '2026-06: new office.',
      'Profitable.',
    ]);
  });

  it.each([
    [
      '**Business.** Payments for Swiss banks. About 900 people.',
      ['Business. Payments for Swiss banks.'],
      ['About 900 people.'],
    ],
    [
      '**Business**. Payments for Swiss banks. About 900 people.',
      ['Business. Payments for Swiss banks.'],
      ['About 900 people.'],
    ],
    [
      '**Payments for Swiss banks.** About 900 people.',
      ['Payments for Swiss banks.'],
      ['About 900 people.'],
    ],
    [
      '# Example Pay\n\n**Business**\nPayments for Swiss banks. About 900 people.',
      ['Example Pay', 'Business', 'Payments for Swiss banks.'],
      ['About 900 people.'],
    ],
    [
      '## Red flags\n* 2026-01: 25 FTE cut.\n\nProfitable.',
      ['Red flags', '2026-01: 25 FTE cut.'],
      ['Profitable.'],
    ],
    ['## Example Pay', ['Example Pay'], []],
  ])('leads the short form of %j with its first sentence', (brief, lead, rest) => {
    const element = render(brief, true);

    expect(texts(element, '.company-card > p, .company-card > ul > li')).toEqual(lead);
    expect(texts(element, 'app-more p, app-more li')).toEqual(rest);
  });

  it('needs no More for a brief of one sentence', () => {
    expect(render('Payments for Swiss banks.', true).querySelector('app-more')).toBeNull();
  });

  const SOURCES = [{ title: 'Annual report', url: 'https://example.com/report' }];

  it.each([
    ['the full brief', 'Payments. About 900 people.', false, false],
    ['a short brief of one sentence', 'Payments.', true, false],
    ['a short brief with a rest, behind More on the company', 'Payments. 900 people.', true, true],
  ])('links the sources under %s', (_, brief, short, closed) => {
    const element = render(brief, short, SOURCES);

    expect(element.querySelectorAll('app-brief-sources a')).toHaveLength(1);
    expect(element.querySelector('app-more app-brief-sources') !== null).toBe(closed);
  });

  it.each([null, '', ' \n '])('says there is no brief yet for %j', (brief) => {
    const element = render(brief);

    expect(element.querySelector('.none')?.textContent).toContain('No brief yet');
    expect(element.querySelector('ul')).toBeNull();
    expect(element.querySelector('dl')).toBeNull();
  });

  it.each([
    ['the full brief', 'Payments. About 900 people.', false],
    ['a short brief with a rest, outside More on the company', 'Payments. 900 people.', true],
  ])('shows the search suggestions of %s', (_, brief, short) => {
    const fixture = TestBed.createComponent(CompanyCard);
    fixture.componentRef.setInput('brief', brief);
    fixture.componentRef.setInput('short', short);
    fixture.componentRef.setInput('suggestions', ['<p>chip</p>']);
    fixture.detectChanges();
    const element: HTMLElement = fixture.nativeElement;

    expect(element.querySelectorAll('iframe')).toHaveLength(1);
    expect(element.querySelector('app-more iframe')).toBeNull();
  });

  it('says why there is no brief where something stopped it', () => {
    const fixture = TestBed.createComponent(CompanyCard);
    fixture.componentRef.setInput('brief', null);
    fixture.componentRef.setInput('missing', 'No web search.');
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent.trim()).toBe('No web search.');
  });
});
