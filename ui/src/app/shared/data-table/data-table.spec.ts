import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { I18n } from '../../i18n/i18n';
import { CellTemplate, Column, DataTable, TableRow } from './data-table';

interface Row {
  readonly source: string;
  readonly found: number;
}

@Component({
  imports: [DataTable, CellTemplate],
  template: `
    <app-data-table
      caption="Runs by source"
      [columns]="columns"
      [rows]="rows()"
      [selectable]="selectable()"
      [current]="current()"
      (picked)="selected.push($event)"
    >
      <ng-template appCell="source" let-row
        ><b>{{ row.source }}</b></ng-template
      >
    </app-data-table>
  `,
})
class Host {
  readonly columns: Column[] = [
    { key: 'source', header: 'Source' },
    {
      key: 'found',
      header: 'Found',
      hint: 'Postings the search returned',
      num: true,
      wide: true,
      besidePane: true,
    },
  ];
  readonly rows = signal<TableRow<Row>[]>([
    { key: 'today', group: 'Today' },
    { key: 'a', data: { source: 'jobs.ch', found: 251 } },
    { key: 'b', data: { source: 'LinkedIn', found: 20 } },
  ]);
  readonly selectable = signal(true);
  readonly current = signal<string | null>('b');
  readonly selected: string[] = [];
}

describe('DataTable', () => {
  function render() {
    const fixture = TestBed.createComponent(Host);
    fixture.detectChanges();
    return { fixture, element: fixture.nativeElement as HTMLElement };
  }

  it('is a named region that takes the focus, so the keys scroll a table wider than the screen', () => {
    const { element } = render();

    const wrap = element.querySelector('.dt-wrap')!;
    expect(wrap.getAttribute('role')).toBe('region');
    expect(wrap.getAttribute('aria-label')).toBe('Runs by source');
    expect(wrap.getAttribute('tabindex')).toBe('0');
  });

  it('shows headers, group lines and cells from templates or fields', () => {
    const { element } = render();

    expect([...element.querySelectorAll('thead th')].map((th) => th.textContent?.trim())).toEqual([
      'Source',
      'Found',
    ]);
    expect(element.querySelector('tr.group')?.textContent?.trim()).toBe('Today');
    const first = [...element.querySelectorAll('tbody tr:not(.group)')][0];
    expect(first.querySelector('td b')?.textContent).toBe('jobs.ch');
    expect(first.querySelectorAll('td')[1].textContent?.trim()).toBe('251');
    expect(first.querySelectorAll('td')[1].classList).toContain('num');
  });

  it('puts what a header means into its bubble', () => {
    const { element } = render();

    const tip = element.querySelectorAll('thead th')[1].querySelector('.th-tip');
    expect(tip?.textContent?.trim()).toBe('Found');
    expect(tip?.getAttribute('aria-description')).toBe('Postings the search returned');
    expect(element.querySelectorAll('thead .th-tip')).toHaveLength(1);
  });

  it('marks a column that a phone leaves out, header and cells', () => {
    const { element } = render();

    expect(element.querySelector('thead th.wide')?.textContent?.trim()).toBe('Found');
    expect(element.querySelectorAll('tbody td.wide')).toHaveLength(2);
    expect(element.querySelectorAll('.wide')).toHaveLength(3);
  });

  it('marks a column that a pane beside the table leaves out, header and cells', () => {
    const { element } = render();

    expect(element.querySelector('thead th.beside-pane')?.textContent?.trim()).toBe('Found');
    expect(element.querySelectorAll('.beside-pane')).toHaveLength(3);
  });

  it('marks the current row and selects by click or Enter', () => {
    const { element, fixture } = render();
    const rows = [...element.querySelectorAll<HTMLElement>('tbody tr:not(.group)')];

    expect(rows[1].classList).toContain('is-current');
    expect(rows[1].getAttribute('aria-selected')).toBe('true');
    rows[0].click();
    rows[0].dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter' }));
    expect(fixture.componentInstance.selected).toEqual(['a', 'a']);
  });

  it('ignores clicks on a table without selection', () => {
    const { element, fixture } = render();
    fixture.componentInstance.selectable.set(false);
    fixture.detectChanges();
    const row = element.querySelector<HTMLElement>('tbody tr:not(.group)');

    row?.click();

    expect(fixture.componentInstance.selected).toEqual([]);
    expect(row?.hasAttribute('tabindex')).toBe(false);
  });

  it('writes a number of a field in the format of the language', async () => {
    const { fixture, element } = render();
    fixture.componentInstance.rows.set([{ key: 'a', data: { source: 'jobs.ch', found: 1204 } }]);
    fixture.detectChanges();
    const found = () => element.querySelectorAll('td')[1].textContent?.trim();
    expect(found()).toBe('1 204');

    await TestBed.inject(I18n).use('ru');
    fixture.detectChanges();

    expect(found()).toBe('1\u00a0204');
  });

  it('says when there are no rows', () => {
    const { element, fixture } = render();
    fixture.componentInstance.rows.set([]);
    fixture.detectChanges();

    expect(element.querySelector('td.empty')?.textContent?.trim()).toBe('Nothing here.');
  });
});
