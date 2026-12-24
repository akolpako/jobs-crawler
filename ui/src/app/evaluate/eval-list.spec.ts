import { TestBed } from '@angular/core/testing';
import { EvalList, EvalRow } from './eval-list';

const ROWS: EvalRow[] = ['a', 'b', 'c'].map((key) => ({
  key,
  role: `Engineer ${key}`,
  company: 'Example Systems AG',
  logo: null,
  location: { city: 'Zurich', places: [], remoteSpelling: null, noPlaceSpelling: null },
  date: '2 days ago',
  pills: [],
}));

describe('EvalList', () => {
  function render(current: string) {
    const fixture = TestBed.createComponent(EvalList);
    fixture.componentRef.setInput('rows', ROWS);
    fixture.componentRef.setInput('label', 'Rated vacancies');
    fixture.componentRef.setInput('current', current);
    const picked: string[] = [];
    fixture.componentInstance.picked.subscribe((key) => picked.push(key));
    fixture.detectChanges();
    const rows = [...(fixture.nativeElement as HTMLElement).querySelectorAll('li')];
    return { rows, picked };
  }

  function press(row: HTMLElement, key: string): void {
    row.dispatchEvent(new KeyboardEvent('keydown', { key, bubbles: true }));
  }

  it('is one Tab stop on the current row', () => {
    const { rows } = render('b');

    expect(rows.map((row) => row.getAttribute('tabindex'))).toEqual(['-1', '0', '-1']);
    expect(rows[1].getAttribute('aria-current')).toBe('true');
  });

  it('moves with the arrows, Home and End and stops at the ends', () => {
    const { rows, picked } = render('b');

    press(rows[1], 'ArrowDown');
    press(rows[1], 'ArrowUp');
    press(rows[1], 'Home');
    press(rows[1], 'End');
    press(rows[2], 'ArrowDown');
    expect(picked).toEqual(['c', 'a', 'a', 'c', 'c']);
  });

  it('dims a decided row and says under it what was done', () => {
    const fixture = TestBed.createComponent(EvalList);
    fixture.componentRef.setInput('rows', [{ ...ROWS[0], outcome: 'Applied today.' }, ROWS[1]]);
    fixture.componentRef.setInput('label', 'To apply');
    fixture.detectChanges();
    const rows = [...(fixture.nativeElement as HTMLElement).querySelectorAll('li')];

    expect(rows.map((row) => row.classList.contains('decided'))).toEqual([true, false]);
    expect(rows[0].querySelector('.outcome')?.textContent).toBe('Applied today.');
    expect(rows[1].querySelector('.outcome')).toBeNull();
  });

  it('picks a row by a click', () => {
    const { rows, picked } = render('a');

    rows[2].querySelector<HTMLElement>('.head')?.click();
    expect(picked).toEqual(['c']);
  });
});
