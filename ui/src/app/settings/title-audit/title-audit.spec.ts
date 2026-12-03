import { TestBed } from '@angular/core/testing';
import { NearPass, TitleAudit as Audit } from '../../api/settings';
import { NEAR_PASSES_SHOWN, TitleAudit } from './title-audit';

const AUDIT: Audit = {
  titles: 5,
  passing: 2,
  pass: [
    {
      word: 'java',
      passed: 2,
      unique: 1,
      outcomes: { green: 1, yellow: 0, red: 1, filtered: 0, unrated: 0 },
    },
    {
      word: 'kotlin',
      passed: 0,
      unique: 0,
      outcomes: { green: 0, yellow: 0, red: 0, filtered: 0, unrated: 0 },
    },
  ],
  fail: [{ word: 'junior', rejected: 2, sole: 1 }],
  nearPasses: [
    {
      id: 'vacancy-3',
      title: 'Junior Intern Java Developer',
      passWords: ['java'],
      failWords: ['junior', 'intern'],
    },
  ],
};

function nearPass(index: number): NearPass {
  return {
    id: `vacancy-${index}`,
    title: `Title ${index}`,
    passWords: ['java'],
    failWords: ['junior'],
  };
}

describe('TitleAudit', () => {
  function render(audit: Audit): HTMLElement {
    const fixture = TestBed.createComponent(TitleAudit);
    fixture.componentRef.setInput('audit', audit);
    fixture.detectChanges();
    return fixture.nativeElement;
  }

  function cells(element: HTMLElement, caption: string): string[][] {
    const table = [...element.querySelectorAll('table')].find(
      (one) => one.querySelector('caption')?.textContent?.trim() === caption,
    );
    return [...(table?.querySelectorAll('tbody tr') ?? [])].map((row) =>
      [...row.querySelectorAll('td')].map((cell) => cell.textContent?.trim() ?? ''),
    );
  }

  it('says how many stored titles pass', () => {
    const element = render(AUDIT);

    expect(element.querySelector('.sum')?.textContent).toContain(
      'judge 5 stored titles now: 2 pass',
    );
  });

  it('lists each pass word with what it lets through and how those ended', () => {
    const element = render(AUDIT);

    expect(cells(element, 'Pass words')).toEqual([
      ['java', '2', '1', '1', '0', '1', '0', '0'],
      ['kotlin', '0', '0', '0', '0', '0', '0', '0'],
    ]);
  });

  it('greys a word that matched nothing', () => {
    const element = render(AUDIT);

    expect(element.querySelector('code.zero')?.textContent).toBe('kotlin');
  });

  it('lists each fail word with what it drops alone', () => {
    const element = render(AUDIT);

    expect(cells(element, 'Fail words')).toEqual([['junior', '2', '1']]);
  });

  it('lists the near passes with the words that cut them', () => {
    const element = render(AUDIT);

    expect(cells(element, 'Near passes')).toEqual([
      ['Junior Intern Java Developer', 'java', 'junior, intern'],
    ]);
  });

  it('says when no title is a near pass', () => {
    const element = render({ ...AUDIT, nearPasses: [] });

    expect(cells(element, 'Near passes')).toEqual([['No title with a pass word is dropped.']]);
  });

  it('shows the first near passes and the rest on request', () => {
    const many = Array.from({ length: NEAR_PASSES_SHOWN + 3 }, (_, index) => nearPass(index));
    const element = render({ ...AUDIT, nearPasses: many });
    const more = element.querySelector<HTMLButtonElement>('button.more');

    expect(cells(element, 'Near passes')).toHaveLength(NEAR_PASSES_SHOWN);
    expect(more?.textContent?.trim()).toBe(`Show all ${NEAR_PASSES_SHOWN + 3}`);
    more?.click();
    TestBed.tick();
    expect(cells(element, 'Near passes')).toHaveLength(NEAR_PASSES_SHOWN + 3);
  });
});
