import { Component, signal, TemplateRef, viewChild } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { ReviewRow } from '../../api/review';
import { row } from '../test-data';
import { VacancyList } from './vacancy-list';

@Component({
  imports: [VacancyList],
  template: `
    <app-vacancy-list
      [rows]="rows"
      current="v2"
      [outcomes]="{ v1: { text: 'Shortlisted.', tone: 'ok' } }"
      [expansion]="expand() ? (template() ?? null) : null"
      (picked)="selected.push($event)"
    />
    <ng-template #more let-row
      ><p class="more">More on {{ row.role }}</p></ng-template
    >
  `,
})
class Host {
  readonly rows = [row(), row({ id: 'v2', role: 'Staff Engineer' })];
  readonly expand = signal(false);
  readonly template = viewChild<TemplateRef<{ $implicit: ReviewRow }>>('more');
  readonly selected: string[] = [];
}

describe('VacancyList', () => {
  function render() {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    const fixture = TestBed.createComponent(Host);
    fixture.detectChanges();
    return fixture;
  }

  it('shows the rows with the current and the decided one', () => {
    const fixture = render();
    const rows: HTMLElement[] = [...fixture.nativeElement.querySelectorAll('li')];

    expect(rows.map((li) => li.dataset['id'])).toEqual(['v1', 'v2']);
    expect(rows[0].classList).toContain('is-decided');
    expect(rows[1].classList).toContain('is-current');
  });

  it('passes on the selected row', () => {
    const fixture = render();

    (fixture.nativeElement.querySelectorAll('li .where')[1] as HTMLElement).click();

    expect(fixture.componentInstance.selected).toEqual(['v2']);
  });

  it('expands the current row with the template', () => {
    const fixture = render();
    fixture.componentInstance.expand.set(true);
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('li[data-id=v2] .more')?.textContent).toBe(
      'More on Staff Engineer',
    );
    expect(fixture.nativeElement.querySelectorAll('.more')).toHaveLength(1);
  });
});
