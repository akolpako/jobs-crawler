import { TestBed } from '@angular/core/testing';
import { RuleChange } from '../../api/proposal';
import {
  ADD_WORK_PERMIT,
  DROP_FULLSTACK,
  HEAVIER_COMMUTE,
  STRICTER_LANGUAGE,
} from '../proposal-testing';
import { ProposalChange } from './proposal-change';

describe('ProposalChange', () => {
  function render(change: RuleChange): HTMLElement {
    const fixture = TestBed.createComponent(ProposalChange);
    fixture.componentRef.setInput('change', change);
    fixture.detectChanges();
    return fixture.nativeElement;
  }

  function words(part: Element | null): string {
    return part?.textContent?.replace(/\s+/g, ' ').trim() ?? '';
  }
  /** The texts of the parts of `part`, one space apart, as the page shows them side by side. */
  function parts(part: Element | null | undefined): string {
    return [...(part?.children ?? [])]
      .map((child) => child.textContent?.replace(/\s+/g, ' ').trim() ?? '')
      .join(' ');
  }

  it('shows a removed title word as a struck plaque of its list', () => {
    const element = render(DROP_FULLSTACK);

    expect(parts(element.querySelector('.word'))).toBe(
      'Title filter, pass words: fullstack removed',
    );
    expect(element.querySelector('.chip.removed')?.textContent).toBe('fullstack');
  });

  it('shows an added title word as a green plaque', () => {
    const element = render({ ...DROP_FULLSTACK, op: 'add', before: null, after: 'sap' });

    expect(element.querySelector('.chip.added')?.textContent).toBe('sap');
  });

  it('shows an update as the fields that change, the differing words marked', () => {
    const element = render(STRICTER_LANGUAGE);

    const rows = [...element.querySelectorAll('[role=row]:not(.head)')];
    expect(rows.map((row) => words(row.querySelector('.name')))).toEqual(['Rejects when']);
    expect(element.querySelector('.before del')).toBeNull();
    expect(words(element.querySelector('.after ins'))).toBe(', or listed with no level');
    expect(element.querySelector('.after')?.textContent?.trim()).toBe(
      'Proposed German or French at B2 or above explicitly required, or listed with no level',
    );
    expect(words(element.querySelector('.kept'))).toBe('3 other fields stay as they are.');
  });

  it('shows a weight with its sign', () => {
    const element = render(HEAVIER_COMMUTE);

    expect(words(element.querySelector('.before del'))).toBe('−1');
    expect(words(element.querySelector('.after ins'))).toBe('−2');
  });

  it('sets the new words off from the old by an arrow in the short lines', () => {
    const fixture = TestBed.createComponent(ProposalChange);
    fixture.componentRef.setInput('change', HEAVIER_COMMUTE);
    fixture.componentRef.setInput('short', true);
    fixture.detectChanges();

    const line: HTMLElement = fixture.nativeElement.querySelector('.pchg span:last-child');
    expect(words(line)).toBe('−1 → −2');
  });

  it('shows a rule to add as its fields', () => {
    const element = render(ADD_WORK_PERMIT);

    expect(parts(element.querySelector('.head'))).toBe('Field New hard rule');
    expect([...element.querySelectorAll('ins')].map((ins) => ins.textContent)).toEqual([
      'Work permit',
      'A Swiss work permit is asked for',
    ]);
  });
});
