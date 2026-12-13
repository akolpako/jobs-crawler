import { TestBed } from '@angular/core/testing';
import { located, unrecognised, vacancyPlace } from '../../api/place-testing';
import { DuplicateList, DuplicateRow } from './duplicate-list';

const ROW: DuplicateRow = {
  key: 'v1:v2',
  sites: [
    { name: 'jobs.ch', letter: 'J', color: '#e30613' },
    { name: 'LinkedIn', letter: 'in', color: '#0a66c2' },
  ],
  role: 'Senior Software Engineer (Java)',
  otherRole: 'Senior Java Engineer – Tax Platform',
  company: 'Brunnmatt Systems AG',
  location: located('Bern', vacancyPlace('bern', 'Bern', 'Bern')),
  otherLocation: unrecognised('Bern-Mittelland'),
  verdict: 'Possible duplicate',
  tone: 'warn',
  numbers: '74%',
  numbersHint: '74% of its text is in the other posting',
  when: 'you, 13 Nov',
};

describe('DuplicateList', () => {
  function render(rows: DuplicateRow[], current: string | null = null) {
    const fixture = TestBed.createComponent(DuplicateList);
    fixture.componentRef.setInput('rows', rows);
    fixture.componentRef.setInput('current', current);
    fixture.detectChanges();
    const picked: string[] = [];
    fixture.componentInstance.picked.subscribe((key) => picked.push(key));
    return { element: fixture.nativeElement as HTMLElement, picked };
  }

  it('shows both sites, both roles, the places, the verdict and the numbers of a pair', () => {
    const { element } = render([ROW], 'v1:v2');
    const row = element.querySelector('li.is-current')!;

    expect(row.querySelectorAll('app-site-badge')).toHaveLength(2);
    expect(row.querySelector('.first b')?.textContent).toBe('Senior Software Engineer (Java)');
    expect(row.querySelector('.and')?.textContent).toBe('and Senior Java Engineer – Tax Platform');
    expect(row.querySelector('.where')?.textContent?.replace(/\s+/g, ' ').trim()).toBe(
      'Brunnmatt Systems AG · Bern and Bern-Mittelland',
    );
    expect(row.querySelector('app-pill')?.textContent?.trim()).toBe('Possible duplicate');
    expect(row.querySelector('.nums')?.textContent?.replace(/\s+/g, ' ')).toBe('74% · you, 13 Nov');
    expect(row.querySelector('.share')?.getAttribute('aria-description')).toBe(
      '74% of its text is in the other posting',
    );
  });

  it('leaves out the other role and place when they are the same', () => {
    const { element } = render([{ ...ROW, otherRole: null, otherLocation: null }]);

    expect(element.querySelector('.and')).toBeNull();
    expect(element.querySelector('.where')?.textContent).not.toContain(' and ');
  });

  it('picks a row by a click', () => {
    const { element, picked } = render([ROW]);

    element.querySelector<HTMLElement>('.pick')!.click();

    expect(picked).toEqual(['v1:v2']);
  });

  it('is one Tab stop, the current row, and moves with the arrows', () => {
    const { element, picked } = render([ROW, { ...ROW, key: 'v3:v4' }], 'v1:v2');
    const rows = [...element.querySelectorAll<HTMLElement>('li.row')];

    rows[0].dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowDown', bubbles: true }));

    expect(rows.map((row) => row.tabIndex)).toEqual([0, -1]);
    expect(picked).toEqual(['v3:v4']);
  });
});
