import { TestBed } from '@angular/core/testing';
import { JudgedRule } from '../../shared/score/score';
import { tipOf } from '../../shared/tip/tip-testing';
import { RowCounts } from './row-counts';

const LEAD: JudgedRule = { n: 1, text: 'Lead scope: Lead or Staff', weight: 2, label: null };
const STACK: JudgedRule = { n: 2, text: 'Stack', weight: 3, label: null };
const COMMUTE: JudgedRule = { n: 3, text: 'Commute: 3 office days', weight: -1, label: null };

describe('RowCounts', () => {
  function render(
    plus: JudgedRule[],
    minus: JudgedRule[],
    marks: string[],
    redFlag: boolean | null,
  ): HTMLElement {
    const fixture = TestBed.createComponent(RowCounts);
    fixture.componentRef.setInput('plus', plus);
    fixture.componentRef.setInput('minus', minus);
    fixture.componentRef.setInput('marks', marks);
    fixture.componentRef.setInput('redFlag', redFlag);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  function cells(element: HTMLElement) {
    return [...element.querySelectorAll('.cell')].map((cell) => ({
      text: cell.textContent?.trim(),
      tip: tipOf(cell),
      none: cell.classList.contains('none'),
    }));
  }

  it('shows pluses, minuses, marks and the red flag from top to bottom, the rules in the bubbles', () => {
    const element = render([LEAD, STACK], [COMMUTE], ['Language', 'Office'], true);

    expect(cells(element)).toEqual([
      { text: '+2', tip: 'Lead scope; Stack', none: false },
      { text: '−1', tip: 'Commute', none: false },
      { text: '?2', tip: 'Unclear: Language; Office', none: false },
      { text: '', tip: 'Company red flag', none: false },
    ]);
    expect(element.querySelector('.sr-only')?.textContent).toBe(
      '2 pluses, 1 minus, 2 marks (Language, Office), company red flag',
    );
  });

  it('names a plus or minus in its bubble by what the text shows when the rater found it', () => {
    const element = render(
      [
        { ...LEAD, found: 'Senior with ownership' },
        { ...STACK, found: 'Java, Spring' },
      ],
      [{ ...COMMUTE, found: 'Bern, 3 days' }],
      [],
      false,
    );

    expect(cells(element).slice(0, 2)).toEqual([
      { text: '+2', tip: 'Senior with ownership; Java, Spring', none: false },
      { text: '−1', tip: 'Bern, 3 days', none: false },
    ]);
  });

  it('draws a divider only between two filled cells', () => {
    const element = render([LEAD], [], ['Language'], true);
    document.body.appendChild(element);

    const borders = [...element.querySelectorAll('.cell')].map(
      (cell) => getComputedStyle(cell).borderTopColor,
    );

    expect(borders.slice(1)).toEqual(['rgba(0, 0, 0, 0)', 'rgba(0, 0, 0, 0)', borders[3]]);
    expect(borders[3]).not.toBe('rgba(0, 0, 0, 0)');
    element.remove();
  });

  it('leaves the cells of zeros and of a company without a red flag in place but empty', () => {
    const element = render([], [], [], false);

    expect(cells(element)).toEqual([
      { text: '', tip: null, none: true },
      { text: '', tip: null, none: true },
      { text: '', tip: null, none: true },
      { text: '', tip: null, none: true },
    ]);
    expect(element.querySelector('.flag svg')).toBeNull();
    expect(element.querySelector('.sr-only')?.textContent).toBe(
      '0 pluses, 0 minuses, 0 marks, no red flag',
    );
  });

  it('says nothing about a red flag a row does not tell of', () => {
    const element = render([LEAD], [], [], null);

    expect(cells(element)[3]).toEqual({ text: '', tip: null, none: true });
    expect(element.querySelector('.sr-only')?.textContent).toBe('1 plus, 0 minuses, 0 marks');
  });

  it('fills only the cells that count something', () => {
    const element = render([], [COMMUTE], [], false);

    expect(cells(element)).toEqual([
      { text: '', tip: null, none: true },
      { text: '−1', tip: 'Commute', none: false },
      { text: '', tip: null, none: true },
      { text: '', tip: null, none: true },
    ]);
  });

  it('opens one bubble with everything the cells say from the press of a phone', () => {
    const element = render([LEAD, STACK], [COMMUTE], ['Language'], true);

    expect(tipOf(element.querySelector('.press')!)).toBe(
      '+2: Lead scope; Stack · −1: Commute · Unclear: Language · Company red flag',
    );
  });

  it('opens no bubble from the press when no cell has anything to say', () => {
    const element = render([], [], [], false);

    expect(tipOf(element.querySelector('.press')!)).toBeNull();
  });
});
